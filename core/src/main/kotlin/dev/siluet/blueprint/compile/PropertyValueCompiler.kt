package dev.siluet.blueprint.compile

import dev.siluet.blueprint.property.ArrayPropertyValue
import dev.siluet.blueprint.property.BooleanPropertyValue
import dev.siluet.blueprint.property.DoublePropertyValue
import dev.siluet.blueprint.property.IntPropertyValue
import dev.siluet.blueprint.property.LongPropertyValue
import dev.siluet.blueprint.property.NullPropertyValue
import dev.siluet.blueprint.property.ObjectPropertyValue
import dev.siluet.blueprint.property.PropertyValue
import dev.siluet.blueprint.property.StringPropertyValue
import dev.siluet.blueprint.property.TranslationPropertyValue
import dev.siluet.exception.internal.SectionsCompilationException
import dev.siluet.json.describe
import dev.siluet.locale.TranslationKeys
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

internal object PropertyValueCompiler {
    private val translationKeys = setOf($$"$t")

    fun compile(value: JsonElement, propName: String, sourceName: String): PropertyValue<*> {
        if(propName.startsWith("$")){
            throw SectionsCompilationException(
                "Property name '$propName' must not start with '\$', which is reserved for built-in keys such as '\$t'"
            )
        }
        return parseElement(value, propName, sourceName)
    }

    private fun parseElement(element: JsonElement, path: String, sourceName: String): PropertyValue<*> {
        return when (element){
            is JsonNull -> NullPropertyValue
            is JsonPrimitive -> parsePrimitive(element)
            is JsonObject -> parseObject(element, path, sourceName)
            is JsonArray -> parseArray(element, path, sourceName)
        }
    }

    private fun parsePrimitive(value: JsonPrimitive): PropertyValue<*> {
        if(value.isString){
            return StringPropertyValue(value = value.content)
        }

        value.intOrNull?.let {
            return IntPropertyValue(value = it)
        }
        value.longOrNull?.let {
            return LongPropertyValue(value = it)
        }
        value.doubleOrNull?.let {
            return DoublePropertyValue(value = it)
        }
        value.booleanOrNull?.let {
            return BooleanPropertyValue(value = it)
        }

        return StringPropertyValue(value = value.content)
    }

    private fun parseObject(value: JsonObject, path: String, sourceName: String): PropertyValue<*> {
        return if(value.containsKey($$"$t")){
            val key = value[$$"$t"]!!

            val unexpected = value.keys - translationKeys
            if(unexpected.isNotEmpty()){
                throw SectionsCompilationException(
                    "Translation object in property '$path' can only contain '\$t', but also has ${unexpected.joinToString { "'$it'" }}"
                )
            }

            if (key !is JsonPrimitive || key is JsonNull || !key.isString) {
                throw SectionsCompilationException(
                    "Translation key in property '$path' must be a string, but was ${key.describe()}"
                )
            }
            if (key.content.isEmpty()) {
                throw SectionsCompilationException("Translation key in property '$path' must not be empty")
            }

            if (TranslationKeys.hasReservedSegment(key.content)) {
                throw SectionsCompilationException(
                    "Translation key '${key.content}' in property '$path' is invalid: segments starting with '\$' are reserved"
                )
            }

            TranslationPropertyValue(
                value = key.content,
                propertyPath = path,
                sourceName = sourceName
            )
        } else {
            val map = value.mapValues{ (key, element) ->
                if(key.startsWith("$")){
                    throw SectionsCompilationException(
                        "Key '$key' in property '$path' must not start with '$', which is reserved for built-in keys such as '\$t'"
                    )
                }

                parseElement(element, "$path.$key", sourceName)
            }

            ObjectPropertyValue(map)
        }
    }

    private fun parseArray(value: JsonArray, path: String, sourceName: String): PropertyValue<*> {
        val list = value.mapIndexed { index, element ->
            parseElement(element, "$path[$index]", sourceName)
        }

        return ArrayPropertyValue(list)
    }
}
