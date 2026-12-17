package com.dinoe.clockwise.update

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateDownloaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private val downloader = UpdateDownloader(client = OkHttpClient())

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun writesTheBodyByteExactToTheDestination() = runTest {
        val payload = apkPayload()
        server.enqueue(apkResponse(payload))
        val destDir = temporaryFolder.newFolder("updates")

        val downloaded = downloader.download(asset(APK_NAME), destDir).getOrThrow()

        assertEquals(APK_NAME, downloaded.name)
        assertEquals(destDir, downloaded.parentFile)
        assertArrayEquals(payload, downloaded.readBytes())
    }

    @Test
    fun reportsMonotonicProgressThatReachesComplete() = runTest {
        server.enqueue(apkResponse(apkPayload()))
        val reported = mutableListOf<Int>()

        downloader.download(asset(APK_NAME), temporaryFolder.newFolder("updates")) { percent ->
            reported.add(percent)
        }.getOrThrow()

        assertTrue("progress was never reported", reported.isNotEmpty())
        assertTrue(
            "progress went backwards: $reported",
            reported.zipWithNext().all { (previous, next) -> next >= previous },
        )
        assertEquals(100, reported.last())
    }

    @Test
    fun failsOnHttpErrorAndLeavesNoFileBehind() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val destDir = temporaryFolder.newFolder("updates")

        val result = downloader.download(asset(APK_NAME), destDir)

        assertTrue("a failed download must not be reported as success", result.isFailure)
        assertEquals(emptyList<String>(), filesIn(destDir))
    }

    @Test
    fun failsWhenAssetSizeDoesNotMatchReceivedBytesAndLeavesNoFileBehind() = runTest {
        val payload = apkPayload()
        server.enqueue(apkResponse(payload))
        val destDir = temporaryFolder.newFolder("updates")

        // The release metadata declares a larger asset than the bytes actually served.
        val result = downloader.download(
            asset(name = APK_NAME, size = payload.size.toLong() + 17),
            destDir,
        )

        assertTrue("a size mismatch must fail the download", result.isFailure)
        assertEquals(emptyList<String>(), filesIn(destDir))
    }

    @Test
    fun failsWhenContentLengthDoesNotMatchReceivedBytesAndLeavesNoFileBehind() = runTest {
        val payload = apkPayload()
        // The server declares a longer body than it sends; Content-Length must win.
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/vnd.android.package-archive")
                .setBody(Buffer().write(payload))
                .setHeader("Content-Length", (payload.size + 11).toString()),
        )
        val destDir = temporaryFolder.newFolder("updates")

        val result = downloader.download(
            asset(name = APK_NAME, size = payload.size.toLong()),
            destDir,
        )

        assertTrue("a Content-Length mismatch must fail the download", result.isFailure)
        assertEquals(emptyList<String>(), filesIn(destDir))
    }

    @Test
    fun removesAnOlderApkFromTheDirectoryBeforeTheNewDownload() = runTest {
        val destDir = temporaryFolder.newFolder("updates")
        val stale = File(destDir, "Clockwise-v1.0.0.apk").apply { writeBytes(ByteArray(32)) }
        // The download itself fails, so anything removed must have been removed before it ran.
        server.enqueue(MockResponse().setResponseCode(500))

        downloader.download(asset(APK_NAME), destDir)

        assertFalse("the stale APK survived the next download", stale.exists())
        assertEquals(emptyList<String>(), filesIn(destDir))
    }

    private fun asset(name: String, size: Long = APK_SIZE.toLong()): ReleaseAsset = ReleaseAsset(
        name = name,
        downloadUrl = server.url("/download/$name").toString(),
        size = size,
    )

    private fun apkResponse(payload: ByteArray): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/vnd.android.package-archive")
        .setBody(Buffer().write(payload))

    /** Deterministic bytes that are not valid UTF-8, so a text round trip would corrupt them. */
    private fun apkPayload(): ByteArray = ByteArray(APK_SIZE) { index -> (index * 31 % 256).toByte() }

    private fun filesIn(dir: File): List<String> = dir.listFiles().orEmpty().map { it.name }

    private companion object {
        const val APK_NAME = "Clockwise-v1.1.0.apk"
        const val APK_SIZE = 64 * 1024
    }
}
