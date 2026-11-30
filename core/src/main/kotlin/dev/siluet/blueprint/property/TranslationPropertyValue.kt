package dev.siluet.blueprint.property

internal class TranslationPropertyValue(
    override val value: String,
    val propertyName: String,
    val sourceName: String,
): PropertyValue<String>