package dev.siluet.filter.string

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import java.text.BreakIterator

internal class TruncateFilter : SiluetFilter<String>(type<String>()) {
    private val length = positional<Int>("length")

    override fun apply(value: String, args: Args, renderContext: RenderContext): Any {
        val length = args[length]
        if (length < 0) {
            throw IllegalArgumentException("length must not be negative, got '$length'")
        }

        val breakIterator = BreakIterator.getCharacterInstance(renderContext.locale)
        breakIterator.setText(value)

        var n = 0
        repeat(length) {
            val next = breakIterator.next()
            if (next == BreakIterator.DONE) {
                return value
            }
            n = next
        }

        return value.substring(0, n)
    }
}