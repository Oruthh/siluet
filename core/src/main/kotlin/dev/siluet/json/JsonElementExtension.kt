package dev.siluet.json

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

internal fun JsonElement.describe(): String = when (this) {
    JsonNull -> "null"
    is JsonArray -> "an array"
    is JsonObject -> "an object"
    is JsonPrimitive -> when {
        this.isString -> "a string"
        this.booleanOrNull != null -> "a boolean"
        else -> "a number"
    }
}