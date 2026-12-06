package dev.siluet.support

import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import dev.siluet.declaration.Args
import dev.siluet.declaration.type

/** Class-form filter that returns its value unchanged. */
internal class PassThroughFilter : SiluetFilter<Any?>(type<Any?>()) {
    override fun apply(value: Any?, args: Args, context: RenderContext): Any? = value
}
