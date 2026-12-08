package dev.siluet.blueprint

import dev.siluet.blueprint.property.PropertyValue
import dev.siluet.security.annotation.SiluetModel

@SiluetModel
internal data class Block(
    val name: String,
    val properties: Map<String, PropertyValue<*>>
)