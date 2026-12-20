package dev.siluet.blueprint

internal data class Template (
    val layout: String,
    val sections: List<Section>,
    val sourceName: String
)