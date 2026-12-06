package io.github.bbzq.ui

import io.github.bbzq.ModuleSettings
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocaleHelperTest {

    @Test
    fun explicitLanguageOverridesSystemLocales() {
        val system = listOf(Locale.US)
        assertEquals(
            Locale.SIMPLIFIED_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_ZH_CN, system),
        )
        assertEquals(
            Locale.TRADITIONAL_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_ZH_TW, system),
        )
        assertEquals(
            Locale.ENGLISH,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_EN, listOf(Locale.SIMPLIFIED_CHINESE)),
        )
    }

    @Test
    fun autoResolvesSimplifiedChineseEvenWhenEnglishIsSecondaryLocale() {
        val zhHansCn = Locale.Builder().setLanguage("zh").setScript("Hans").setRegion("CN").build()
        assertEquals(
            Locale.SIMPLIFIED_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(zhHansCn, Locale.US)),
        )

        val zhSg = Locale.Builder().setLanguage("zh").setRegion("SG").build()
        assertEquals(
            Locale.SIMPLIFIED_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(zhSg, Locale.US)),
        )
    }

    @Test
    fun autoResolvesTraditionalChineseForTraditionalRegionsAndScripts() {
        val zhTw = Locale.Builder().setLanguage("zh").setRegion("TW").build()
        val zhHk = Locale.Builder().setLanguage("zh").setRegion("HK").build()
        val zhHantCn = Locale.Builder().setLanguage("zh").setScript("Hant").setRegion("CN").build()

        assertEquals(
            Locale.TRADITIONAL_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(zhTw, Locale.US)),
        )
        assertEquals(
            Locale.TRADITIONAL_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(zhHk, Locale.US)),
        )
        assertEquals(
            Locale.TRADITIONAL_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(zhHantCn, Locale.US)),
        )
    }

    @Test
    fun autoResolvesEnglishAndSupportedFallbackLocales() {
        assertEquals(
            Locale.ENGLISH,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(Locale.US, Locale.SIMPLIFIED_CHINESE)),
        )
        assertEquals(
            Locale.SIMPLIFIED_CHINESE,
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(Locale.JAPAN, Locale.SIMPLIFIED_CHINESE)),
        )
        assertNull(
            LocaleHelper.resolveEffectiveLocale(ModuleSettings.LANGUAGE_AUTO, listOf(Locale.JAPAN)),
        )
    }
}
