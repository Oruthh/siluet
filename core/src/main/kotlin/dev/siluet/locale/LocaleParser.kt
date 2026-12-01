package dev.siluet.locale

import dev.siluet.exception.SiluetLocaleException
import dev.siluet.exception.internal.TranslationMessageSyntaxException
import dev.siluet.json.describe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal object LocaleParser {
    private const val ESCAPABLE = "{}\\"

    fun parse(content: String, sourceName: String, json: Json = Json): Map<String, TranslationMessage> {
        val rootElement = json.parseToJsonElement(content)

        if(rootElement !is JsonObject) {
            throw SiluetLocaleException(
                "Locale file must contain a JSON object, but was ${rootElement.describe()}",
                sourceName = sourceName,
                key = null,
            )
        }

        val result = mutableMapOf<String, TranslationMessage>()
        buildMessagesMap(sourceName, rootElement, "", result)
        return result
    }

    private fun buildMessagesMap(
        sourceName: String,
        element: JsonElement,
        currentKey: String,
        target: MutableMap<String, TranslationMessage>
    ) {
        when (element) {
            is JsonObject -> {
                for ((key, child) in element) {
                    val newKey = if (currentKey.isEmpty()) key else "$currentKey.$key"
                    if (TranslationKeys.hasReservedSegment(key)) {
                        throw SiluetLocaleException(
                            TranslationKeys.reservedSegmentMessage(newKey),
                            sourceName = sourceName,
                            key = newKey,
                        )
                    }

                    buildMessagesMap(sourceName, child, newKey, target)
                }
            }
            is JsonArray, is JsonNull -> {
                throw SiluetLocaleException(
                    "Translation '${currentKey}' must be text or a nested object, but was ${element.describe()}",
                    sourceName = sourceName,
                    key = currentKey,
                )
            }
            is JsonPrimitive -> {
                if(target.containsKey(currentKey)){
                    throw SiluetLocaleException(
                        "Duplicate translation key '${currentKey}'",
                        sourceName = sourceName,
                        key = currentKey
                    )
                }

                target[currentKey] = try {
                    parsePattern(element.content)
                } catch (e: TranslationMessageSyntaxException) {
                    throw SiluetLocaleException(
                        "Translation '$currentKey' has invalid syntax: ${e.message}",
                        sourceName = sourceName,
                        key = currentKey,
                    )
                }
            }
        }
    }

    private fun parsePattern(text: String): TranslationMessage.Pattern {
        val parts = mutableListOf<TranslationMessagePart>()
        val buffer = StringBuilder()
        var i = 0

        while(i < text.length) {
            val c = text[i]
            when {
                c == '\\' && i + 1 < text.length && text[i + 1] in ESCAPABLE -> {
                    buffer.append(text[i + 1])
                    i += 2
                }
                c == '}' -> throw TranslationMessageSyntaxException("unexpected '}' at position ${i + 1}")
                c == '{' -> {
                    val end = text.indexOf('}', i + 1)
                    if(end == -1) {
                        throw TranslationMessageSyntaxException("unclosed '{' at position ${i + 1}")
                    }
                    val name = text.substring(i + 1, end).trim()
                    validateName(name, position = i + 1)

                    if(buffer.isNotEmpty()) {
                        parts += TranslationMessagePart.Text(buffer.toString())
                        buffer.clear()
                    }
                    parts += TranslationMessagePart.Placeholder(name)
                    i = end + 1
                }
                else -> {
                    buffer.append(c)
                    i++
                }
            }
        }

        if(buffer.isNotEmpty()) {
            parts += TranslationMessagePart.Text(buffer.toString())
        }
        return TranslationMessage.Pattern(parts)
    }

    private fun validateName(name: String, position: Int) {
        if (name.isEmpty()) {
            throw TranslationMessageSyntaxException("empty parameter at position $position")
        }
        if (!name.first().isLetter() || !name.all { it.isLetterOrDigit() || it == '_' }) {
            throw TranslationMessageSyntaxException("invalid parameter name '$name' at position $position")
        }
    }
}