package io.github.bbzq.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import io.github.bbzq.ModuleSettings
import io.github.bbzq.R
import java.util.Locale

object LocaleHelper {
    private val TRADITIONAL_CHINESE_REGIONS = setOf("TW", "HK", "MO")

    fun getLocale(languageCode: String): Locale? = when (languageCode) {
        ModuleSettings.LANGUAGE_ZH_CN -> Locale.SIMPLIFIED_CHINESE
        ModuleSettings.LANGUAGE_ZH_TW -> Locale.TRADITIONAL_CHINESE
        ModuleSettings.LANGUAGE_EN -> Locale.ENGLISH
        else -> null
    }

    /**
     * Resolves an explicit single locale matching BBZQ's resource qualifiers (`values`,
     * `values-zh-rTW`, `values-en`) so multi-locale lists like `[zh-Hans-CN, en-US]`
     * do not fall past untagged `values/` into `values-en/`.
     */
    fun resolveEffectiveLocale(languageCode: String, systemLocales: List<Locale>): Locale? {
        getLocale(languageCode)?.let { return it }
        for (locale in systemLocales) {
            when {
                locale.language.equals("zh", ignoreCase = true) -> {
                    val isTraditional = locale.script.equals("Hant", ignoreCase = true) ||
                        locale.country.uppercase(Locale.ROOT) in TRADITIONAL_CHINESE_REGIONS
                    return if (isTraditional) Locale.TRADITIONAL_CHINESE else Locale.SIMPLIFIED_CHINESE
                }
                locale.language.equals("en", ignoreCase = true) -> return Locale.ENGLISH
            }
        }
        return null
    }

    private fun extractLocales(context: Context): List<Locale> {
        val list = context.resources.configuration.locales
        return List(list.size()) { index -> list[index] }
    }

    fun wrapContext(
        context: Context,
        languageCode: String,
        updateProcessDefault: Boolean = true,
    ): Context {
        val explicitLocale = getLocale(languageCode)
        val effectiveLocale = explicitLocale
            ?: resolveEffectiveLocale(languageCode, extractLocales(context))
            ?: return context
        val localeList = LocaleList(effectiveLocale)
        if (updateProcessDefault && explicitLocale != null) {
            Locale.setDefault(effectiveLocale)
            LocaleList.setDefault(localeList)
        }
        val config = Configuration(context.resources.configuration)
        config.setLocales(localeList)
        return context.createConfigurationContext(config)
    }

    fun getLanguageDisplayName(context: Context, languageCode: String): String = when (languageCode) {
        ModuleSettings.LANGUAGE_ZH_CN -> context.getString(R.string.settings_language_zh_cn)
        ModuleSettings.LANGUAGE_ZH_TW -> context.getString(R.string.settings_language_zh_tw)
        ModuleSettings.LANGUAGE_EN -> context.getString(R.string.settings_language_en)
        else -> context.getString(R.string.settings_language_auto)
    }
}
