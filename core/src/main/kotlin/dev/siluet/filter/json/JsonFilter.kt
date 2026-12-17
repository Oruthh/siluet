package dev.siluet.filter.json

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.html.JavaScriptLiteral
import dev.siluet.html.asSafeHTML
import dev.siluet.render.RenderContext

class JsonFilter : SiluetFilter<Any?>(
    type<Any?>()
) {
    override fun apply(
        value: Any?,
        args: Args,
        renderContext: RenderContext
    ): Any {
        return JavaScriptLiteral.of(value) {
            renderContext.printableText(it)
        }.asSafeHTML()
    }
}
