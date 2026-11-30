package dev.siluet.global

import java.util.Locale

internal class LocalizationInfo(
    val locale: LocaleInfo,
    val defaultLocale: LocaleInfo,
    availableLocales: () -> Set<Locale>
) {
    val availableLocales: List<LocaleInfo> by lazy {
        availableLocales().sortedBy {
            it.toLanguageTag()
        }.map {
            it.toLocaleInfo()
        }
    }

    override fun toString(): String {
        return ""
    }
}
