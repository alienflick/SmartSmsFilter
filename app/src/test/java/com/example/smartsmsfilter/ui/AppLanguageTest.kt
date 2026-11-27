package com.example.smartsmsfilter.ui

import com.example.smartsmsfilter.data.AppLanguage
import com.example.smartsmsfilter.data.resolveEffectiveLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguageTest {

    @Test
    fun resolvesSystemLanguagesAndFallbackCorrectly() {
        assertEquals(AppLanguage.FARSI, resolveEffectiveLanguage(AppLanguage.SYSTEM, "fa"))
        assertEquals(AppLanguage.FARSI, resolveEffectiveLanguage(AppLanguage.SYSTEM, "fa-IR"))
        assertEquals(AppLanguage.ARABIC, resolveEffectiveLanguage(AppLanguage.SYSTEM, "ar-SA"))
        assertEquals(AppLanguage.TURKISH, resolveEffectiveLanguage(AppLanguage.SYSTEM, "tr-TR"))
        assertEquals(AppLanguage.SPANISH, resolveEffectiveLanguage(AppLanguage.SYSTEM, "es"))
        assertEquals(AppLanguage.FRENCH, resolveEffectiveLanguage(AppLanguage.SYSTEM, "fr-FR"))
        assertEquals(AppLanguage.GERMAN, resolveEffectiveLanguage(AppLanguage.SYSTEM, "de"))
        assertEquals(AppLanguage.RUSSIAN, resolveEffectiveLanguage(AppLanguage.SYSTEM, "ru"))
        assertEquals(AppLanguage.ENGLISH, resolveEffectiveLanguage(AppLanguage.SYSTEM, "ja"))

        // Explicit user selection overrides system language
        assertEquals(AppLanguage.TURKISH, resolveEffectiveLanguage(AppLanguage.TURKISH, "fa"))
        assertEquals(AppLanguage.FARSI, resolveEffectiveLanguage(AppLanguage.FARSI, "en"))
    }

    @Test
    fun rtlFlagAndStringsAreCompleteForAllLanguages() {
        assertTrue(isRtlLanguage(AppLanguage.FARSI))
        assertTrue(isRtlLanguage(AppLanguage.ARABIC))
        assertFalse(isRtlLanguage(AppLanguage.ENGLISH))
        assertFalse(isRtlLanguage(AppLanguage.TURKISH))
        assertFalse(isRtlLanguage(AppLanguage.SPANISH))
        assertFalse(isRtlLanguage(AppLanguage.FRENCH))
        assertFalse(isRtlLanguage(AppLanguage.GERMAN))
        assertFalse(isRtlLanguage(AppLanguage.RUSSIAN))

        for (lang in AppLanguage.entries.filter { it != AppLanguage.SYSTEM }) {
            val s = stringsFor(lang)
            assertTrue("appName blank for $lang", s.appName.isNotBlank())
            assertTrue("settings blank for $lang", s.settings.isNotBlank())
            assertTrue("promotions blank for $lang", s.promotions.isNotBlank())
            assertTrue("vouchers blank for $lang", s.vouchers.isNotBlank())
            assertTrue("languageTitle blank for $lang", s.languageTitle.isNotBlank())
        }
    }
}
