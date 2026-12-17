import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Signing is optional. Values are read from Gradle properties first, then environment variables,
// then an untracked keystore.properties file at the repository root, so a keystore can be supplied
// by CI or a local checkout without committing secrets. When any value is missing, the release
// variant is built unsigned.
val localSigningValues = rootProject.file("keystore.properties")
    .takeIf { it.isFile }
    ?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }
    }

val releaseSigningValues = listOf(
    "KEYSTORE_FILE",
    "KEYSTORE_PASSWORD",
    "KEY_ALIAS",
    "KEY_PASSWORD",
).associateWith { name ->
    providers.gradleProperty(name).orNull
        ?: providers.environmentVariable(name).orNull
        ?: localSigningValues?.getProperty(name)
}

val hasReleaseSigning = releaseSigningValues.values.all { !it.isNullOrBlank() }

/**
 * The version a local build packages: a name outside the release grammar, which the app reads as a
 * development build, paired with the code of that same version so the two never disagree.
 */
val developmentVersionName = "1.2.0-dev"
val developmentVersionCode = 1_020_000

// versionName is the single source of the version. versionCode is derived from it with the same
// formula and slot bounds the app reads in update/AppVersion.kt, so a packaged name and code can
// never disagree, and a release checkout only supplies -PversionName from its tag.
val suppliedVersionName = providers.gradleProperty("versionName").orNull
val packagedVersionName = suppliedVersionName ?: developmentVersionName
val packagedVersionCode = suppliedVersionName?.let(::versionCodeOf) ?: developmentVersionCode

/**
 * The versionCode of [releaseVersionName], packed as the app packs a release tag:
 * `major * 1_000_000 + minor * 10_000 + patch * 100 + (stable ? 99 : beta index)`.
 *
 * [releaseVersionName] has to be the tag without its `v` prefix. A name outside that grammar fails
 * the build: it would package an APK the app cannot parse, so the APK could never be offered as an
 * update, and a name the app cannot parse has no correct versionCode either.
 */
private fun versionCodeOf(releaseVersionName: String): Int {
    val match = Regex("""(\d+)\.(\d+)\.(\d+)(?:-beta(\d+))?""")
        .matchEntire(releaseVersionName)
        ?: throw invalidVersionName(releaseVersionName)
    val (major, minor, patch, beta) = match.destructured
    // Two digits per slot below the major one, and a major whose packed code still fits an Int.
    fun String.slotOrNull(): Int? = toIntOrNull()?.takeIf { it <= 99 }
    val majorCode = major.toIntOrNull()?.takeIf { it <= 2_146 }
    val minorCode = minor.slotOrNull()
    val patchCode = patch.slotOrNull()
    val preReleaseCode = if (beta.isEmpty()) 99 else beta.slotOrNull()
    if (majorCode == null || minorCode == null || patchCode == null || preReleaseCode == null) {
        throw invalidVersionName(releaseVersionName)
    }
    return majorCode * 1_000_000 + minorCode * 10_000 + patchCode * 100 + preReleaseCode
}

private fun invalidVersionName(releaseVersionName: String) = GradleException(
    "Version name '$releaseVersionName' is outside the release version grammar " +
        "MAJOR.MINOR.PATCH[-betaN]: major must be 0..2146, and minor, patch and a beta index " +
        "0..99, so that every version has exactly one versionCode. Pass the release tag without " +
        "'v' prefix, for example -PversionName=1.3.0.",
)

android {
    namespace = "com.dinoe.clockwise"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.dinoe.clockwise"
        minSdk = 26
        targetSdk = 36
        // The release workflow supplies the tag's versionName and nothing else, so the versionCode
        // always follows from this same versionName; a local build keeps the development version.
        versionCode = packagedVersionCode
        versionName = packagedVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseSigningValues.getValue("KEYSTORE_FILE")!!)
                storePassword = releaseSigningValues.getValue("KEYSTORE_PASSWORD")
                keyAlias = releaseSigningValues.getValue("KEY_ALIAS")
                keyPassword = releaseSigningValues.getValue("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Sign debug builds with the same key as release builds when one is configured, so an
            // APK built locally can update a beta APK installed from CI instead of conflicting.
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // R8-only breakage (reflectively created classes losing members) cannot happen in a plain
        // debug build, so this variant reproduces the release shrinking while inheriting the debug
        // signing setup: build it with :app:assembleMinifiedDebug when checking a shrinker bug.
        create("minifiedDebug") {
            initWith(getByName("debug"))
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    lint {
        // Work around a Kotlin analysis API crash in this toolchain (ExperimentalDetector):
        // disable only the two opt-in checks named by the failure. All other lint checks run.
        disable += "UnsafeOptInUsageError"
        disable += "UnsafeOptInUsageWarning"
        abortOnError = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.VERSION_NAME and BuildConfig.DEBUG drive the in-app update check.
        buildConfig = true
    }

    testOptions {
        unitTests {
            // Robolectric-backed unit tests load the merged Android resources and manifest.
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        getByName("debug") {
            // Room's MigrationTestHelper opens exported schemas from assets under Robolectric.
            assets.directories.add("$projectDir/schemas")
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.material.icons.core)
    implementation(libs.glance.appwidget)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.room.runtime)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
