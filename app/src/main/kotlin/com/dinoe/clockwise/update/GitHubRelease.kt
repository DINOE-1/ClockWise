package com.dinoe.clockwise.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** One downloadable file of a release. The updater only ever installs an APK. */
data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
)

/**
 * The parts of a GitHub release the updater reads.
 *
 * [isPrerelease] is the release's own `prerelease` flag and is the source of truth for the beta
 * channel; a tag may disagree with it, so the flag is kept beside the tag-derived [version].
 */
data class GitHubRelease(
    val tag: String,
    val version: AppVersion,
    val isPrerelease: Boolean,
    val asset: ReleaseAsset,
) {
    /** Canonical GitHub page of this release, used when the downloaded APK cannot be installed. */
    val pageUrl: String
        get() = "$RELEASE_PAGE_PREFIX$tag"

    private companion object {
        const val RELEASE_PAGE_PREFIX = "https://github.com/DINOE-1/ClockWise/releases/tag/"
    }
}

/**
 * Reads the payload of GitHub's `GET /releases` into the releases that can be offered.
 *
 * Only the fields the updater needs are read, so the many other fields of the payload are ignored.
 * Releases that cannot be installed from are dropped: drafts, tags outside the grammar of
 * [AppVersion], and releases without an APK asset.
 */
fun parseReleases(body: String): List<GitHubRelease> {
    val root = Json.parseToJsonElement(body) as? JsonArray
        ?: throw IllegalArgumentException("Releases payload is not a JSON array")
    return root.mapNotNull(::parseRelease)
}

private fun parseRelease(element: JsonElement): GitHubRelease? {
    val release = element as? JsonObject ?: return null
    if (release.boolean("draft") == true) return null
    val tag = release.string("tag_name") ?: return null
    val version = AppVersion.parse(tag) ?: return null
    val asset = selectAsset(release["assets"], tag) ?: return null
    return GitHubRelease(
        tag = tag,
        version = version,
        isPrerelease = release.boolean("prerelease") == true,
        asset = asset,
    )
}

private fun selectAsset(element: JsonElement?, tag: String): ReleaseAsset? {
    val assets = (element as? JsonArray).orEmpty()
        .mapNotNull { it as? JsonObject }
        .mapNotNull(::toAsset)
    // The release workflow names its asset after the tag, so that is the preferred download; any
    // other APK on the release is an acceptable fallback.
    return assets.firstOrNull { it.name == "Clockwise-$tag.apk" }
        ?: assets.firstOrNull { it.name.endsWith(".apk") }
}

private fun toAsset(asset: JsonObject): ReleaseAsset? {
    val name = asset.string("name") ?: return null
    val downloadUrl = asset.string("browser_download_url") ?: return null
    return ReleaseAsset(name = name, downloadUrl = downloadUrl, size = asset.long("size") ?: 0L)
}

/**
 * The release to offer to an installation at [installedVersionCode], or null when none is newer.
 *
 * Prerelease builds only qualify with [includeBeta], and an installation is never offered a
 * downgrade, so a remote version must be strictly greater than the installed one.
 */
fun selectUpdate(
    releases: List<GitHubRelease>,
    installedVersionCode: Int,
    includeBeta: Boolean,
): GitHubRelease? = releases
    .filter { release -> includeBeta || !release.isPrerelease }
    .filter { release -> release.version.versionCode > installedVersionCode }
    .maxByOrNull { release -> release.version.versionCode }

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.boolean(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
