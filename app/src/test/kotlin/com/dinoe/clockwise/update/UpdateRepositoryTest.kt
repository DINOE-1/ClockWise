package com.dinoe.clockwise.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class UpdateRepositoryTest {
    private lateinit var server: MockWebServer
    private lateinit var store: InMemoryUpdateStateStore
    private lateinit var repository: UpdateRepository

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        store = InMemoryUpdateStateStore()
        repository = UpdateRepository(
            client = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            store = store,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun offersNewerStableReleaseAndIdentifiesItselfToGithub() = runTest {
        server.enqueue(githubResponse(releasesJson(releaseJson("v1.1.0"))))

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        val release = (result as UpdateCheck.Available).release
        assertEquals("1.1.0", release.version.versionName)
        assertEquals(1_010_099, release.version.versionCode)
        assertFalse(release.isPrerelease)
        assertEquals("Clockwise-v1.1.0.apk", release.asset.name)
        assertEquals("https://download.example/Clockwise-v1.1.0.apk", release.asset.downloadUrl)
        assertEquals(ASSET_SIZE, release.asset.size)

        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/repos/DINOE-1/ClockWise/releases?per_page=20", request.path)
        assertEquals("application/vnd.github+json", request.getHeader("Accept"))
        assertNotNull(request.getHeader("User-Agent"))
    }

    @Test
    fun filtersPrereleaseBuildsUnlessBetaIsIncluded() = runTest {
        val payload = releasesJson(
            releaseJson("v1.2.0-beta1", prerelease = true),
            releaseJson("v1.1.0"),
        )
        server.enqueue(githubResponse(payload))
        server.enqueue(githubResponse(payload))

        val stableOnly = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )
        val withBeta = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = true,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("1.1.0", (stableOnly as UpdateCheck.Available).release.version.versionName)
        assertEquals("1.2.0-beta1", (withBeta as UpdateCheck.Available).release.version.versionName)
    }

    @Test
    fun offersTheHighestVersionAmongNewerReleases() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(
                    releaseJson("v1.1.0"),
                    releaseJson("v1.2.0"),
                    releaseJson("v1.1.1"),
                ),
            ),
        )

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("1.2.0", (result as UpdateCheck.Available).release.version.versionName)
    }

    @Test
    fun reportsUpToDateWhenNoRemoteVersionIsNewer() = runTest {
        server.enqueue(
            githubResponse(releasesJson(releaseJson("v1.1.0"), releaseJson("v1.0.0"))),
        )

        val result = repository.check(
            installed = installed("v1.1.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.UpToDate, result)
    }

    @Test
    fun reportsUpToDateWhenTheBetaChannelOnlyOffersAnOlderBeta() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(releaseJson("v1.2.0-beta1", prerelease = true)),
            ),
        )

        val result = repository.check(
            installed = installed("v1.2.0-beta2"),
            includeBeta = true,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.UpToDate, result)
    }

    @Test
    fun treatsNotModifiedAsUpToDateAndRecordsTheCheckTime() = runTest {
        server.enqueue(MockResponse().setResponseCode(304))

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.UpToDate, result)
        assertEquals(NOW, store.storedLastCheckMillis)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun reportsFailureForRejectedRequestsWithoutClearingStoredState() = runTest {
        store.storedLastCheckMillis = PREVIOUS_CHECK
        store.storedEtag = PREVIOUS_ETAG
        server.enqueue(MockResponse().setResponseCode(403))
        server.enqueue(MockResponse().setResponseCode(429))

        val forbidden = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )
        val rateLimited = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.Failed, forbidden)
        assertEquals(UpdateCheck.Failed, rateLimited)
        assertEquals(PREVIOUS_ETAG, store.storedEtag)
        assertEquals(PREVIOUS_CHECK, store.storedLastCheckMillis)
    }

    @Test
    fun revalidatesTheNextCheckWithTheStoredEtag() = runTest {
        server.enqueue(
            githubResponse(releasesJson(releaseJson("v1.1.0"))).setHeader("ETag", CURRENT_ETAG),
        )

        repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )
        assertNull(server.takeRequest().getHeader("If-None-Match"))
        assertEquals(CURRENT_ETAG, store.storedEtag)

        server.enqueue(MockResponse().setResponseCode(304))
        repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW + ONE_HOUR,
        )
        assertEquals(CURRENT_ETAG, server.takeRequest().getHeader("If-None-Match"))
    }

    @Test
    fun throttlesAutomaticChecksForADayAndChecksAgainAfterIt() = runTest {
        server.enqueue(githubResponse(releasesJson(releaseJson("v1.1.0"))))

        repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = true,
            nowMillis = NOW,
        )
        assertEquals(1, server.requestCount)

        val throttled = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = true,
            nowMillis = NOW + ONE_DAY - 1,
        )

        assertEquals(UpdateCheck.Throttled, throttled)
        assertEquals(1, server.requestCount)

        server.enqueue(githubResponse(releasesJson(releaseJson("v1.1.0"))))
        val rechecked = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = true,
            nowMillis = NOW + ONE_DAY,
        )

        assertTrue(rechecked is UpdateCheck.Available)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun manualCheckIgnoresTheThrottleWindow() = runTest {
        store.storedLastCheckMillis = NOW
        server.enqueue(githubResponse(releasesJson(releaseJson("v1.1.0"))))

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW + ONE_HOUR,
        )

        assertTrue(result is UpdateCheck.Available)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun prefersTheApkAssetNamedAfterTheTag() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(
                    releaseJson(
                        tag = "v1.1.0",
                        assets = listOf("update.apk", "Clockwise-v1.1.0.apk", "checksums.txt"),
                    ),
                ),
            ),
        )

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("Clockwise-v1.1.0.apk", (result as UpdateCheck.Available).release.asset.name)
    }

    @Test
    fun fallsBackToTheFirstApkAsset() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(
                    releaseJson(
                        tag = "v1.1.0",
                        assets = listOf("checksums.txt", "first.apk", "second.apk"),
                    ),
                ),
            ),
        )

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("first.apk", (result as UpdateCheck.Available).release.asset.name)
    }

    @Test
    fun skipsReleasesWithoutAnApkAsset() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(
                    releaseJson("v1.2.0", assets = listOf("notes.zip", "checksums.txt")),
                    releaseJson("v1.1.0"),
                ),
            ),
        )

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("1.1.0", (result as UpdateCheck.Available).release.version.versionName)
    }

    @Test
    fun ignoresDraftReleases() = runTest {
        server.enqueue(
            githubResponse(
                releasesJson(releaseJson("v1.2.0", draft = true), releaseJson("v1.1.0")),
            ),
        )

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals("1.1.0", (result as UpdateCheck.Available).release.version.versionName)
    }

    @Test
    fun reportsFailureForMalformedPayloadWithoutClearingStoredState() = runTest {
        store.storedLastCheckMillis = PREVIOUS_CHECK
        store.storedEtag = PREVIOUS_ETAG
        server.enqueue(githubResponse("{\"message\": \"API rate limit exceeded\"}"))

        val result = repository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.Failed, result)
        assertEquals(PREVIOUS_ETAG, store.storedEtag)
        assertEquals(PREVIOUS_CHECK, store.storedLastCheckMillis)
    }

    @Test
    fun reportsFailureWhenTheClientThrowsOutsideIOException() = runTest {
        val closedClient = OkHttpClient.Builder()
            .addInterceptor { throw IllegalStateException("client is shut down") }
            .build()
        val closedRepository = UpdateRepository(
            client = closedClient,
            baseUrl = server.url("/").toString(),
            store = store,
        )

        val result = closedRepository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.Failed, result)
    }

    @Test
    fun reportsFailureWhenTheStateStoreCannotRecordTheCheck() = runTest {
        server.enqueue(
            githubResponse(releasesJson(releaseJson("v1.1.0"))).setHeader("ETag", CURRENT_ETAG),
        )
        val unwritableRepository = UpdateRepository(
            client = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            store = UnwritableUpdateStateStore(),
        )

        val result = unwritableRepository.check(
            installed = installed("v1.0.0"),
            includeBeta = false,
            throttle = false,
            nowMillis = NOW,
        )

        assertEquals(UpdateCheck.Failed, result)
    }

    @Test
    fun rethrowsCancellationInsteadOfReportingAFailure() {
        server.enqueue(githubResponse(releasesJson(releaseJson("v1.1.0"))))
        val cancelledRepository = UpdateRepository(
            client = OkHttpClient(),
            baseUrl = server.url("/").toString(),
            store = CancellingUpdateStateStore(),
        )

        assertThrows(CancellationException::class.java) {
            runBlocking {
                cancelledRepository.check(
                    installed = installed("v1.0.0"),
                    includeBeta = false,
                    throttle = false,
                    nowMillis = NOW,
                )
            }
        }
    }

    private fun installed(tag: String): AppVersion = AppVersion.parse(tag)!!

    private fun githubResponse(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun releasesJson(vararg releases: String): String =
        releases.joinToString(separator = ",", prefix = "[", postfix = "]")

    private fun releaseJson(
        tag: String,
        prerelease: Boolean = false,
        draft: Boolean = false,
        assets: List<String> = listOf("Clockwise-$tag.apk"),
    ): String {
        val assetsJson = assets.mapIndexed { index, name ->
            """{"name":"$name","browser_download_url":"https://download.example/$name",""" +
                """"size":${ASSET_SIZE + index}}"""
        }.joinToString(separator = ",", prefix = "[", postfix = "]")
        return """{"tag_name":"$tag","prerelease":$prerelease,""" +
            """"draft":$draft,"assets":$assetsJson}"""
    }

    private class InMemoryUpdateStateStore(
        var storedLastCheckMillis: Long? = null,
        var storedEtag: String? = null,
    ) : UpdateStateStore {
        override suspend fun lastCheckMillis(): Long? = storedLastCheckMillis

        override suspend fun setLastCheckMillis(millis: Long) {
            storedLastCheckMillis = millis
        }

        override suspend fun etag(): String? = storedEtag

        override suspend fun setEtag(etag: String?) {
            storedEtag = etag
        }
    }

    /** A store that cannot write: a full disk or a corrupt file, not a cancelled check. */
    private class UnwritableUpdateStateStore : UpdateStateStore {
        override suspend fun lastCheckMillis(): Long? = null

        override suspend fun setLastCheckMillis(millis: Long) {
            throw IOException("the update state file is not writable")
        }

        override suspend fun etag(): String? = null

        override suspend fun setEtag(etag: String?) {
            throw IOException("the update state file is not writable")
        }
    }

    /** A store that reports the check as cancelled, as a destroyed scope does. */
    private class CancellingUpdateStateStore : UpdateStateStore {
        override suspend fun lastCheckMillis(): Long? = null

        override suspend fun setLastCheckMillis(millis: Long) {
            throw CancellationException("the caller went away")
        }

        override suspend fun etag(): String? = null

        override suspend fun setEtag(etag: String?) = Unit
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val ONE_HOUR = 60L * 60 * 1000
        const val ONE_DAY = 24 * ONE_HOUR
        const val ASSET_SIZE = 12_345L
        const val PREVIOUS_CHECK = NOW - 3 * 24 * ONE_HOUR
        const val PREVIOUS_ETAG = "\"etag-previous\""
        const val CURRENT_ETAG = "\"etag-current\""
    }
}
