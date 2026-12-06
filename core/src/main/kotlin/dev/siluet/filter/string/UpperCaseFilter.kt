package dev.siluet.filter.string

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext

internal class UpperCaseFilter : SiluetFilter<String>(type<String>()) {
    override fun apply(value: String, args: Args, renderContext: RenderContext): Any {
        return value.uppercase(renderContext.locale)
    }
}