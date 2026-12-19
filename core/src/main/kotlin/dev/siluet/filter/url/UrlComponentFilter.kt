package dev.siluet.filter.url

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.html.EncodedUrl
import dev.siluet.html.UrlEncoder
import dev.siluet.render.RenderContext

internal class UrlComponentFilter: SiluetFilter<Any>(
    type<Any>()
) {
    override fun apply(
        value: Any,
        args: Args,
        renderContext: RenderContext
    ): Any {
        return EncodedUrl(UrlEncoder.component(renderContext.printableText(value)))
    }
}
