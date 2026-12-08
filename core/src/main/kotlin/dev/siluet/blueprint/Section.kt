package dev.siluet.blueprint

import dev.siluet.blueprint.property.PropertyValue
import dev.siluet.security.annotation.SiluetModel

@SiluetModel
internal data class Section (
    val name: String,
    val properties: Map<String, PropertyValue<*>>,
    val blocks: List<Block>
)