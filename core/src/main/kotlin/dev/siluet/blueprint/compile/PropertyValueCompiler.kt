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
import dev.siluet.exception.internal.SectionsCompilationException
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
    fun compile(value: JsonElement, propName: String): PropertyValue<*> {
        if(propName.startsWith("$")){
            throw SectionsCompilationException(
                "Property name '$propName' must not start with '\$', which is reserved for built-in keys"
            )
        }
        return parseElement(value, propName)
    }

    private fun parseElement(element: JsonElement, path: String): PropertyValue<*> {
        return when (element){
            is JsonNull -> NullPropertyValue
            is JsonPrimitive -> parsePrimitive(element)
            is JsonObject -> parseObject(element, path)
            is JsonArray -> parseArray(element, path)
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

    private fun parseObject(value: JsonObject, path: String): PropertyValue<*> {
        val map = value.mapValues{ (key, element) ->
            if(key.startsWith("$")){
                throw SectionsCompilationException(
                    "Key '$key' in property '$path' must not start with '$', which is reserved for built-in keys"
                )
            }

            parseElement(element, "$path.$key")
        }

        return ObjectPropertyValue(map)
    }

    private fun parseArray(value: JsonArray, path: String): PropertyValue<*> {
        val list = value.mapIndexed { index, element ->
            parseElement(element, "$path[$index]")
        }

        return ArrayPropertyValue(list)
    }
}
