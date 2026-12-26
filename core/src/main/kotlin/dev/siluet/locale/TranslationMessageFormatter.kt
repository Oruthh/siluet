package dev.siluet.locale

import dev.siluet.exception.internal.InvalidTranslationParameterException
import dev.siluet.exception.internal.MissingTranslationParameterException
import dev.siluet.exception.internal.RenderCancelledException
import dev.siluet.filter.number.NumberOptions
import dev.siluet.html.HTMLEscape
import dev.siluet.html.SafeHTML
import dev.siluet.html.asSafeHTML
import dev.siluet.locale.plural.PluralRules
import dev.siluet.render.PrintableText
import dev.siluet.render.RenderContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Locale

internal class TranslationMessageFormatter(
    private val tags: Map<String, SiluetTranslationTag>,
    private val strictMode: Boolean,
) {
    private class Call(
        val key: String,
        val messageLocale: Locale,
        val renderLocale: Locale,
        val params: Map<String, Any?>,
        val renderContext: RenderContext,
    )

    fun format(
        key: String,
        message: TranslationMessage,
        messageLocale: Locale,
        renderLocale: Locale,
        params: Map<String, Any?>,
        renderContext: RenderContext,
    ): Any {
        return format(message, Call(key, messageLocale, renderLocale, params, renderContext))
    }

    private fun format(
        message: TranslationMessage,
        call: Call
    ): Any {
        return when (message) {
            is TranslationMessage.Pattern -> {
                val html = message.parts.any { it is TranslationMessagePart.Tag } || message.parts.any {
                    it is TranslationMessagePart.Placeholder && call.params[it.name] is SafeHTML
                }

                val result = formatParts(message.parts, html, call)

                if(html) {
                    result.asSafeHTML()
                } else {
                    result
                }
            }
            is TranslationMessage.Plural -> {
                val branch = selectPluralBranch(message, call)
                format(branch, call)
            }
            is TranslationMessage.Select -> {
                val branch = selectSelectBranch(message, call)
                format(branch, call)
            }
        }
    }

    private fun selectPluralBranch(
        message: TranslationMessage.Plural,
        call: Call
    ): TranslationMessage {
        if(message.parameter !in call.params){
            if (strictMode) {
                throw MissingTranslationParameterException(call.key, message.parameter, call.messageLocale)
            }
            return message.other
        }

        val value = call.params[message.parameter]
            ?: return message.other

        if(value !is Number) {
            throw InvalidTranslationParameterException(
                "Parameter '${message.parameter}' of translation '${call.key}' must be a number, " +
                        "but was ${value::class.simpleName}"
            )
        }

        val printed = printedNumber(value)
        if(printed.scale() <= 0) {
            message.exact[printed.toBigIntegerExact()]?.let {
                return it
            }
        }
        return message.categories[PluralRules.category(call.messageLocale, printed)]
            ?: message.other
    }

    private fun selectSelectBranch(
        message: TranslationMessage.Select,
        call: Call
    ): TranslationMessage {
        if(message.parameter !in call.params){
            if (strictMode) {
                throw MissingTranslationParameterException(call.key, message.parameter, call.messageLocale)
            }
            return message.other
        }

        val value = call.params[message.parameter]
            ?: return message.other

        val branchName = when (value) {
            is String -> value
            is Enum<*> -> value.name
            is Boolean -> value.toString()
            else -> throw InvalidTranslationParameterException(
                "Parameter '${message.parameter}' of translation '${call.key}' must be text, an enum or a boolean, " +
                        "but was ${value::class.simpleName}"
            )
        }

        return message.branches[branchName] ?: message.other
    }

    private fun formatParts(parts: List<TranslationMessagePart>, html: Boolean, call: Call): String {
        return parts.joinToString("") { part ->
            when(part) {
                is TranslationMessagePart.Text -> {
                    if(html) {
                        HTMLEscape.escape(part.text)
                    } else {
                        part.text
                    }
                }
                is TranslationMessagePart.Placeholder -> {
                    if(!call.params.containsKey(part.name)) {
                        if(strictMode) {
                            throw MissingTranslationParameterException(call.key, part.name, call.messageLocale)
                        }
                        return@joinToString "{${part.name}}"
                    }
                    val param = call.params[part.name]
                        ?: return@joinToString ""

                    when {
                        param is SafeHTML -> param.toString()
                        html -> HTMLEscape.escape(formatValue(param, call.renderLocale))
                        else -> formatValue(param, call.renderLocale)
                    }
                }
                is TranslationMessagePart.Tag -> {
                    val parameter = part.parameter
                    val value = if(parameter == null) {
                        null
                    } else if (!call.params.containsKey(parameter)) {
                        if(strictMode) {
                            throw MissingTranslationParameterException(call.key, parameter, call.messageLocale)
                        }
                        null
                    } else {
                        call.params[parameter]
                    }

                    val content = formatParts(part.parts, true, call).asSafeHTML()

                    val tag = tags[part.tagName]
                        ?: throw IllegalArgumentException("Translation tag '${part.tagName}' is not registered")

                    val result = try {
                        tag.apply(content, value, call.renderContext)
                    } catch (e: RenderCancelledException) {
                        throw e
                    } catch (e: RuntimeException) {
                        throw IllegalArgumentException("Translation tag '${part.tagName}' failed: ${e.message}", e)
                    }

                    if(result is SafeHTML) {
                        result.toString()
                    } else {
                        HTMLEscape.escape(result)
                    }
                }
            }
        }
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
                .also { NumberOptions.apply(it, null, null, RoundingMode.HALF_UP) }
                .format(value)
            else -> PrintableText.of(value).toString()
        }
    }
}
