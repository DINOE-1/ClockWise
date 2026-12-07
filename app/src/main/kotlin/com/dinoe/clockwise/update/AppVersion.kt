package com.dinoe.clockwise.update

/**
 * A GitHub release tag parsed into the app version it publishes.
 *
 * Tags follow `vMAJOR.MINOR.PATCH` for stable releases and `vMAJOR.MINOR.PATCH-betaN` for betas.
 * [versionCode] packs the numbers so that a later version always compares greater:
 * `major * 1_000_000 + minor * 10_000 + patch * 100 + (stable ? 99 : betaIndex)`.
 */
data class AppVersion(
    val versionName: String,
    val versionCode: Int,
    val isPrerelease: Boolean,
) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int = versionCode.compareTo(other.versionCode)

    companion object {
        private val TAG_PATTERN = Regex("""v(\d+)\.(\d+)\.(\d+)(?:-beta(\d+))?""")
        private const val STABLE_SUFFIX = 99

        /**
         * Largest value a component can take without spilling into the next decimal slot of
         * [AppVersion.versionCode]: every component below major owns two digits.
         */
        private const val SLOT_MAX = 99

        /**
         * Largest major that still fits an Int even with every lower slot at its maximum: the
         * packed form is `major * 1_000_000 + 999_999`, so `2_146` is the last sum below
         * [Int.MAX_VALUE].
         */
        private const val MAJOR_MAX = 2_146

        /** Returns the version encoded by [tag], or null when the tag is not a version tag. */
        fun parse(tag: String): AppVersion? {
            val match = TAG_PATTERN.matchEntire(tag) ?: return null
            val (major, minor, patch, beta) = match.destructured
            val majorNumber = major.toIntOrNull()?.takeIf { it <= MAJOR_MAX } ?: return null
            val minorNumber = minor.slotNumber() ?: return null
            val patchNumber = patch.slotNumber() ?: return null
            val preReleaseIndex = if (beta.isEmpty()) {
                STABLE_SUFFIX
            } else {
                beta.slotNumber() ?: return null
            }
            val versionCode = majorNumber * 1_000_000 + minorNumber * 10_000 + patchNumber * 100 +
                preReleaseIndex
            return AppVersion(
                versionName = tag.removePrefix(TAG_PREFIX),
                versionCode = versionCode,
                isPrerelease = beta.isNotEmpty(),
            )
        }

        /** This component as a number, or null when it does not fit its decimal slot. */
        private fun String.slotNumber(): Int? = toIntOrNull()?.takeIf { it <= SLOT_MAX }
    }
}

/**
 * Whether the running build is a development build: a debug build, or one whose versionName is
 * outside the tag grammar (a local build keeps e.g. `1.2.0-dev`).
 *
 * Such a build has no place in the release order, so the update page says it is a development build
 * rather than report on a check whose answer it could not compare.
 */
fun isDevelopmentBuild(debuggable: Boolean, versionName: String): Boolean =
    debuggable || AppVersion.parse("$TAG_PREFIX$versionName") == null

/**
 * The running build, for comparing against the published releases.
 *
 * [versionCode] is the build's own packaged versionCode and never comes from [versionName]: the
 * versionName of a build outside the tag grammar (a local `1.2.0-dev`, for instance) cannot be
 * parsed, and the packaged versionCode already orders that build correctly.
 */
fun installedAppVersion(versionCode: Int, versionName: String): AppVersion = AppVersion(
    versionName = versionName,
    versionCode = versionCode,
    isPrerelease = AppVersion.parse("$TAG_PREFIX$versionName")?.isPrerelease == true,
)

/** The prefix every release tag carries; a versionName carries the same value without it. */
private const val TAG_PREFIX = "v"
