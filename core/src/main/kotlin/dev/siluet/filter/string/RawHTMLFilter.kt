package dev.siluet.filter.string

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.html.SafeHTML
import dev.siluet.render.RenderContext

internal class RawHTMLFilter : SiluetFilter<Any>(type<Any>()) {
    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any {
        return when (val text = renderContext.printableText(value)) {
            is SafeHTML -> text
            else -> SafeHTML(text.toString())
        }
    }
}
