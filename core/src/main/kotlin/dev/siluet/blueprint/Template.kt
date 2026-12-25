package dev.siluet.blueprint

import dev.siluet.render.RenderBuffer

internal data class Template (
    val layout: String,
    val sections: List<Section>,
    val sourceName: String,
) {
    @Volatile
    var nextBufferCapacity = RenderBuffer.DEFAULT_INITIAL_CAPACITY
}