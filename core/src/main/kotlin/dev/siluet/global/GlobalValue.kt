package dev.siluet.global

import dev.siluet.render.RenderContext

internal sealed interface GlobalValue {
    class Eager(
        val value: Any?
    ) : GlobalValue

    class Lazy(
        val value: (RenderContext) -> Any?
    ) : GlobalValue
}