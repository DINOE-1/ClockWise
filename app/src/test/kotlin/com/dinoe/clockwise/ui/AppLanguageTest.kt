package com.dinoe.clockwise.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {
    @Test
    fun fromTagMapsKnownTags() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromTag("zh-TW"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
    }

    @Test
    fun fromTagIsCaseInsensitive() {
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromTag("zh-tw"))
        assertEquals(AppLanguage.TRADITIONAL_CHINESE, AppLanguage.fromTag("ZH-TW"))
        assertEquals(AppLanguage.SIMPLIFIED_CHINESE, AppLanguage.fromTag("zh-cn"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN"))
    }

    @Test
    fun unknownOrEmptyTagsFallBackToSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("fr-FR"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("zh"))
    }

    @Test
    fun enumTagsAreTheExpectedLocaleTags() {
        assertNull(AppLanguage.SYSTEM.tag)
        assertEquals("zh-TW", AppLanguage.TRADITIONAL_CHINESE.tag)
        assertEquals("zh-CN", AppLanguage.SIMPLIFIED_CHINESE.tag)
        assertEquals("en", AppLanguage.ENGLISH.tag)
    }

    @Test
    fun everyExplicitLanguageRoundTripsThroughItsTag() {
        AppLanguage.entries.filter { it != AppLanguage.SYSTEM }.forEach { language ->
            assertEquals(language, AppLanguage.fromTag(language.tag))
        }
    }
}
