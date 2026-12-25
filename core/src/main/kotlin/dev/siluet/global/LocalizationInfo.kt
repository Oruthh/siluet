package dev.siluet.global

import dev.siluet.security.annotation.SiluetModel
import java.util.Locale

@SiluetModel
internal class LocalizationInfo(
    locale: Locale,
    defaultLocale: Locale,
    availableLocales: () -> Set<Locale>
) {
    val locale: LocaleInfo by lazy {
        locale.toLocaleInfo()
    }
    val defaultLocale: LocaleInfo by lazy {
        defaultLocale.toLocaleInfo()
    }

    val availableLocales: List<LocaleInfo> by lazy {
        availableLocales().sortedBy {
            it.toLanguageTag()
        }.map {
            it.toLocaleInfo()
        }
    }
}
