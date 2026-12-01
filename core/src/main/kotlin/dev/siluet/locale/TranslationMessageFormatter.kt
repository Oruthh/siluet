package dev.siluet.locale

import dev.siluet.exception.internal.MissingTranslationParameterException
import dev.siluet.filter.number.NumberOptions
import dev.siluet.html.HTMLEscape
import dev.siluet.html.SafeHTML
import dev.siluet.html.asSafeHTML
import java.text.NumberFormat
import java.util.Locale

internal object TranslationMessageFormatter {
    fun format(
        key: String,
        message: TranslationMessage,
        messageLocale: Locale,
        renderLocale: Locale,
        params: Map<String, Any?>,
        strictMode: Boolean,
        origin: String? = null,
    ): Any {
        return when (message) {
            is TranslationMessage.Pattern -> {
                val html = message.parts.any {
                    it is TranslationMessagePart.Placeholder && params[it.name] is SafeHTML
                }

                val result = message.parts.joinToString("") { part ->
                    when(part) {
                        is TranslationMessagePart.Text -> {
                            if(html) {
                                HTMLEscape.escape(part.text)
                            } else {
                                part.text
                            }
                        }
                        is TranslationMessagePart.Placeholder -> {
                            if(!params.containsKey(part.name)) {
                                if(strictMode) {
                                    throw MissingTranslationParameterException(key, part.name, messageLocale, origin)
                                }
                                return@joinToString "{${part.name}}"
                            }
                            val param = params[part.name]
                                ?: return@joinToString ""

                            when {
                                param is SafeHTML -> param.toString()
                                html -> HTMLEscape.escape(formatValue(param, renderLocale))
                                else -> formatValue(param, renderLocale)
                            }
                        }
                    }
                }

                if(html) {
                    result.asSafeHTML()
                } else {
                    result
                }
            }
        }
    }

    private fun formatValue(value: Any, locale: Locale): String {
        return when(value) {
            is Number -> NumberFormat.getNumberInstance(locale)
                .also { NumberOptions.apply(it, emptyMap()) }
                .format(value)
            else -> value.toString()
        }
    }
}