package dev.siluet.filter.string

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.exception.internal.InvalidTranslationParameterException
import dev.siluet.exception.internal.MissingTranslationException
import dev.siluet.exception.internal.MissingTranslationParameterException
import dev.siluet.filter.SiluetFilter
import dev.siluet.locale.TranslationKeys
import dev.siluet.render.RenderContext

internal class TranslationFilter : SiluetFilter<String>(type<String>()) {
    private val params = namedRest<Any?>("params") {
        description = "Values of the placeholders in the translation, e.g. t(name = user.name, count = cart.size)."
    }

    override fun apply(value: String, args: Args, renderContext: RenderContext): Any {
        val registry = renderContext.localeRegistry
            ?: throw IllegalArgumentException("translations are not available in this context")

        if (TranslationKeys.hasReservedSegment(value)) {
            throw IllegalArgumentException(
                TranslationKeys.reservedSegmentMessage(value).replaceFirstChar { it.lowercase() }
            )
        }

        return try {
            registry.getTranslation(
                locale = renderContext.locale,
                translationId = value,
                params = args[params],
                renderContext = renderContext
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