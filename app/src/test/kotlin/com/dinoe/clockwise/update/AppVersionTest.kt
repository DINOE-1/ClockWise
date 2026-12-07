package com.dinoe.clockwise.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun parsesStableTagIntoVersionNameAndVersionCode() {
        val version = AppVersion.parse("v1.0.0")!!

        assertEquals("1.0.0", version.versionName)
        assertEquals(1_000_099, version.versionCode)
        assertFalse(version.isPrerelease)
    }

    @Test
    fun parsesBetaTagIntoVersionNameAndVersionCode() {
        val version = AppVersion.parse("v1.1.0-beta2")!!

        assertEquals("1.1.0-beta2", version.versionName)
        assertEquals(1_010_002, version.versionCode)
        assertTrue(version.isPrerelease)
    }

    @Test
    fun rejectsTagsOutsideTheVersionGrammar() {
        assertNull(AppVersion.parse("1.1.0"))
        assertNull(AppVersion.parse("v1.1"))
        assertNull(AppVersion.parse("v1.1.0.0"))
        assertNull(AppVersion.parse("v1.1.0-beta"))
        assertNull(AppVersion.parse("v1.1.0-rc1"))
        assertNull(AppVersion.parse("release-1.1.0"))
        assertNull(AppVersion.parse(""))
    }

    @Test
    fun rejectsTagsWhoseNumericComponentsDoNotFitAnInt() {
        assertNull(AppVersion.parse("v2147483648.0.0"))
        assertNull(AppVersion.parse("v1.2147483648.0"))
        assertNull(AppVersion.parse("v1.1.0-beta2147483648"))
    }

    @Test
    fun rejectsBetaIndexesThatWouldBorrowThePatchDigits() {
        assertNull(AppVersion.parse("v1.1.0-beta100"))
        assertNull(AppVersion.parse("v1.1.0-beta2026"))
    }

    @Test
    fun rejectsMinorAndPatchValuesThatWouldBorrowTheMajorDigits() {
        assertNull(AppVersion.parse("v1.100.0"))
        assertNull(AppVersion.parse("v1.1.100"))
    }

    @Test
    fun acceptsTheLargestMajorWhoseEveryCombinationStillFitsAVersionCode() {
        assertEquals(2_146_999_999, AppVersion.parse("v2146.99.99")!!.versionCode)
    }

    @Test
    fun rejectsMajorValuesThatWouldOverflowTheVersionCode() {
        assertNull(AppVersion.parse("v2147.0.0"))
        assertNull(AppVersion.parse("v2147.0.0-beta1"))
        assertNull(AppVersion.parse("v2148.0.0"))
    }

    @Test
    fun buildsTheInstalledVersionFromThePackagedVersionCodeAndName() {
        val version = installedAppVersion(versionCode = 1_030_000, versionName = "1.3.0")

        assertEquals("1.3.0", version.versionName)
        assertEquals(1_030_000, version.versionCode)
        assertFalse(version.isPrerelease)
    }

    @Test
    fun readsABetaVersionNameAsAPrerelease() {
        val version = installedAppVersion(versionCode = 1_020_002, versionName = "1.2.0-beta2")

        assertEquals(1_020_002, version.versionCode)
        assertTrue(version.isPrerelease)
    }

    @Test
    fun keepsAnInstalledVersionNameOutsideTheGrammarComparableThroughItsVersionCode() {
        val version = installedAppVersion(versionCode = 1_020_000, versionName = "1.2.0-dev")

        assertEquals("1.2.0-dev", version.versionName)
        assertEquals(1_020_000, version.versionCode)
        assertFalse(version.isPrerelease)
    }

    @Test
    fun ordersStableReleaseAboveItsBetaAndLaterBetaAboveEarlierRelease() {
        val stable = AppVersion.parse("v1.1.0")!!
        val betaOfSameVersion = AppVersion.parse("v1.1.0-beta2")!!
        val betaOfNextPatch = AppVersion.parse("v1.1.1-beta1")!!

        assertEquals(1_010_099, stable.versionCode)
        assertEquals(1_010_002, betaOfSameVersion.versionCode)
        assertEquals(1_010_101, betaOfNextPatch.versionCode)
        assertTrue(stable > betaOfSameVersion)
        assertTrue(betaOfNextPatch > stable)
    }
}
