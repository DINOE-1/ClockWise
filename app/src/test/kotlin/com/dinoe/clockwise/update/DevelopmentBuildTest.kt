package com.dinoe.clockwise.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevelopmentBuildTest {
    @Test
    fun aDebugBuildIsADevelopmentBuild() {
        assertTrue(isDevelopmentBuild(debuggable = true, versionName = "1.3.0"))
    }

    @Test
    fun aReleaseBuildOnAReleasedVersionNameIsNotADevelopmentBuild() {
        assertFalse(isDevelopmentBuild(debuggable = false, versionName = "1.3.0"))
        assertFalse(isDevelopmentBuild(debuggable = false, versionName = "1.3.0-beta2"))
    }

    @Test
    fun aVersionNameOutsideTheGrammarIsADevelopmentBuild() {
        assertTrue(isDevelopmentBuild(debuggable = false, versionName = "1.2.0-dev"))
    }
}
