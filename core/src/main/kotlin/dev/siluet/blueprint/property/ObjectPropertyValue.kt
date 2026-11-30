package dev.siluet.blueprint.property

internal class ObjectPropertyValue(
    override val value: Map<String, PropertyValue<*>>,
) : PropertyValue<Map<String, PropertyValue<*>>>