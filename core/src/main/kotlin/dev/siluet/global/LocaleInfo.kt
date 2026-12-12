package dev.siluet.global

import dev.siluet.render.SiluetPrintable
import dev.siluet.security.annotation.SiluetModel
import java.util.Locale

@SiluetModel
internal class LocaleInfo(
    val tag: String,
    val language: String,
    val name: String,
    val direction: String,
) : SiluetPrintable {
    override fun toTemplateText(): CharSequence {
        return tag
    }

    companion object {
        private val rtlScripts = setOf("Arab", "Hebr", "Thaa", "Syrc", "Nkoo", "Adlm", "Rohg", "Mand", "Samr")
        private val rtlLanguages = setOf("ar", "he", "fa", "ur", "ps", "ckb", "yi", "dv", "ug", "sd")

        fun of(locale: Locale): LocaleInfo {
            return LocaleInfo(
                tag = locale.toLanguageTag(),
                language = locale.language,
                name = locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) },
                direction = direction(locale)
            )
        }

        private fun direction(locale: Locale): String {
            val rtl = if(locale.script.isNotEmpty()) {
                locale.script in rtlScripts
            } else {
                locale.language in rtlLanguages
            }

            return if (rtl) {
                "rtl"
            } else {
                "ltr"
            }
        }
    }
}

internal fun Locale.toLocaleInfo(): LocaleInfo {
    return LocaleInfo.of(this)
}
