package dev.siluet.locale

import dev.siluet.exception.SiluetLocaleException
import dev.siluet.json.describe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal object LocaleParser {
    fun parse(content: String, sourceName: String, json: Json = Json): Map<String, String> {
        val rootElement = json.parseToJsonElement(content)

        if(rootElement !is JsonObject) {
            throw SiluetLocaleException(
                "Locale file must contain a JSON object, but was ${rootElement.describe()}",
                sourceName = sourceName,
                key = null,
            )
        }

        val result = mutableMapOf<String, String>()
        buildFlatMap(sourceName, rootElement, "", result)
        return result
    }

    private fun buildFlatMap(
        sourceName: String,
        element: JsonElement,
        currentKey: String,
        target: MutableMap<String, String>
    ) {
        when (element) {
            is JsonObject -> {
                for ((key, child) in element) {
                    val newPrefix = if (currentKey.isEmpty()) key else "$currentKey.$key"
                    buildFlatMap(sourceName, child, newPrefix, target)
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
                target[currentKey] = element.content
            }
        }
    }
}