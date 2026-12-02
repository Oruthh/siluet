package dev.siluet.locale

import dev.siluet.exception.internal.InvalidTranslationParameterException
import dev.siluet.exception.internal.MissingTranslationParameterException
import dev.siluet.filter.number.NumberOptions
import dev.siluet.html.HTMLEscape
import dev.siluet.html.SafeHTML
import dev.siluet.html.asSafeHTML
import dev.siluet.locale.plural.PluralRules
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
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
            is TranslationMessage.Plural -> {
                val branch = selectPluralBranch(key, message, messageLocale, params, strictMode, origin)
                format(key, branch, messageLocale, renderLocale, params, strictMode, origin)
            }
            is TranslationMessage.Select -> {
                val branch = selectSelectBranch(key, message, messageLocale, params, strictMode, origin)
                format(key, branch, messageLocale, renderLocale, params, strictMode, origin)
            }
        }
    }

    private fun selectPluralBranch(
        key: String,
        message: TranslationMessage.Plural,
        messageLocale: Locale,
        params: Map<String, Any?>,
        strictMode: Boolean,
        origin: String?,
    ): TranslationMessage {
        if(message.parameter !in params){
            if (strictMode) {
                throw MissingTranslationParameterException(key, message.parameter, messageLocale, origin)
            }
            return message.other
        }

        val value = params[message.parameter]
            ?: return message.other

        if(value !is Number) {
            throw InvalidTranslationParameterException(
                "Parameter '${message.parameter}' of translation '$key' must be a number, " +
                        "but was ${value::class.simpleName}" + (origin?.let { " $it" } ?: "")
            )
        }

        val printed = printedNumber(value)
        if(printed.scale() <= 0) {
            message.exact[printed.toBigIntegerExact()]?.let {
                return it
            }
        }
        return message.categories[PluralRules.category(messageLocale, printed)]
            ?: message.other
    }

    private fun selectSelectBranch(
        key: String,
        message: TranslationMessage.Select,
        messageLocale: Locale,
        params: Map<String, Any?>,
        strictMode: Boolean,
        origin: String?,
    ): TranslationMessage {
        if(message.parameter !in params){
            if (strictMode) {
                throw MissingTranslationParameterException(key, message.parameter, messageLocale, origin)
            }
            return message.other
        }

        val value = params[message.parameter]
            ?: return message.other

        val branchName = when (value) {
            is String -> value
            is Enum<*> -> value.name
            is Boolean -> value.toString()
            else -> throw InvalidTranslationParameterException(
                "Parameter '${message.parameter}' of translation '$key' must be text, an enum or a boolean, " +
                        "but was ${value::class.simpleName}" + (origin?.let { " $it" } ?: "")
            )
        }

        return message.branches[branchName] ?: message.other
    }

    private fun printedNumber(value: Number): BigDecimal {
        val format = DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT)).apply {
            roundingMode = RoundingMode.HALF_UP
        }
        return BigDecimal(format.format(value))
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