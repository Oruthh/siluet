package dev.siluet.blueprint.property

internal object NullPropertyValue : PropertyValue<Nothing?> {
    override val value: Nothing?
        get() = null
}