package dev.siluet.filter.url

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.html.UrlEncoder
import dev.siluet.render.RenderContext

internal class UrlFilter: SiluetFilter<Any>(
    type<Any>(),
) {
    override fun apply(
        value: Any,
        args: Args,
        renderContext: RenderContext
    ): Any {
        return when (val result = UrlEncoder.start(renderContext.printableText(value), renderContext.allowedUrlSchemes)) {
            is UrlEncoder.Start.Allowed -> result.url
            is UrlEncoder.Start.Rejected -> {
                require(!renderContext.strictMode) {
                    "URL scheme '${result.scheme}' is not allowed."
                }
                UrlEncoder.INVALID_URL
            }
        }
    }
}
