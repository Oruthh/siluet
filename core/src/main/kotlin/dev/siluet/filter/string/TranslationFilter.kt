package dev.siluet.filter.string

import dev.siluet.exception.internal.InvalidTranslationParameterException
import dev.siluet.exception.internal.MissingTranslationException
import dev.siluet.exception.internal.MissingTranslationParameterException
import dev.siluet.filter.Filter
import dev.siluet.locale.LocaleRegistry
import dev.siluet.locale.TranslationKeys
import dev.siluet.render.RenderContext

internal class TranslationFilter: Filter {
    override fun apply(
        value: Any?,
        args: List<Any?>,
        namedArgs: Map<String, Any?>,
        renderContext: RenderContext
    ): Any {
        if(args.isNotEmpty()) {
            throw IllegalArgumentException(
                "takes named parameters only, e.g. t(name = user.name)"
            )
        }

        val registry = renderContext.localeRegistry
            ?: throw IllegalArgumentException("translations are not available in this context")

        if (value !is String) {
            throw IllegalArgumentException(
                "expects a String translation key, but received ${value?.let { it::class.simpleName } ?: "null"}"
            )
        }

        if (TranslationKeys.hasReservedSegment(value)) {
            throw IllegalArgumentException(
                TranslationKeys.reservedSegmentMessage(value).replaceFirstChar { it.lowercase() }
            )
        }

        return try{
            registry.getTranslation(
                locale = renderContext.locale,
                translationId = value,
                params = namedArgs
            )
        } catch (e: RuntimeException) {
            if (e !is MissingTranslationException &&
                e !is MissingTranslationParameterException &&
                e !is InvalidTranslationParameterException) {
                throw e
            }
            throw IllegalArgumentException(e.message!!.replaceFirstChar { it.lowercase() })
        }
    }
}