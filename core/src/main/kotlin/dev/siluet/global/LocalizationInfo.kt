package dev.siluet.global

import dev.siluet.security.annotation.SiluetModel
import java.util.Locale

@SiluetModel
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
