package dev.siluet.html

import dev.siluet.SourceLocation
import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.internal.RenderException
import dev.siluet.render.PrintableText

internal object TagAttributes {
    private val NAME = Regex("[A-Za-z_:][-A-Za-z0-9_:.]*")

    fun render(value: Any?, strict: Boolean, afterWhitespace: Boolean, location: SourceLocation): String {
        val attributes = when(value) {
            null -> return ""
            is SafeHTML -> return value.toString()
            is String -> names(value, strict, location)
            is Map<*, *> -> pairs(value, strict, location)
            else -> throw RenderException(
                "Only attribute names, a map of attributes or SafeHTML can be printed inside a tag, got ${value::class.simpleName}.",
                sourceLocation = location
            )
        }

        if(attributes.isEmpty()) {
            return ""
        }
        val joined = attributes.joinToString(" ")
        return if(afterWhitespace) {
            joined
        } else {
            " $joined"
        }
    }

    private fun names(text: String, strict: Boolean, location: SourceLocation): List<String> {
        return text.split(Regex("\\s+")).filter {
            it.isNotEmpty() && isValidName(it, strict, location)
        }
    }

    private fun pairs(map: Map<*, *>, strict: Boolean, location: SourceLocation): List<String> {
        val result = mutableListOf<String>()

        for((key, value) in map) {
            if(key !is String) {
                if(strict) {
                    throw RenderException(
                        "Invalid attribute name: map keys must be text, got ${key?.let { it::class.simpleName } ?: "null"}.",
                        sourceLocation = location)
                }
                continue
            }
            if(!isValidName(key, strict, location)) {
                continue
            }
            if(AttributeRules.hasOwnRules(key)){
                throw SiluetSecurityException(
                    "Attribute '$key' cannot be printed from a map of attributes.",
                    sourceLocation = location
                )
            }
            when(value) {
                null, false -> {}
                true -> result.add(key)
                else -> result.add("$key=\"${escapeValue(value, location)}\"")
            }
        }

        return result
    }

    private fun escapeValue(value: Any, location: SourceLocation): String {
        val text = try {
            PrintableText.of(value)
        } catch (e: SiluetSecurityException) {
            throw SiluetSecurityException(
                e.rawMessage,
                sourceLocation = location
            )
        }
        return if(text is SafeHTML) {
            text.toString().replace("\"", "&quot;")
        } else {
            HTMLEscape.escape(text)
        }
    }

    private fun isValidName(name: String, strict: Boolean, location: SourceLocation): Boolean {
        if(NAME.matches(name)) {
            return true
        }
        if(strict) {
            throw RenderException(
                "Invalid attribute name '$name'.",
                sourceLocation = location
            )
        }
        return false
    }
}
