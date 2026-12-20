package dev.siluet.render

import dev.siluet.exception.internal.RenderBufferOverflowException

internal class RenderBuffer(
    val capacity: Int,
) : Appendable {
    private val buffer = StringBuilder()

    var length: Int = 0
        private set

    val remaining: Int
        get() = capacity - length

    override fun append(csq: CharSequence?): Appendable {
        val value = csq ?: "null"
        checkCapacity(value.length)
        buffer.append(value)
        length += value.length
        return this
    }

    override fun append(csq: CharSequence?, start: Int, end: Int): Appendable {
        val value = csq ?: "null"
        checkCapacity(end - start)
        buffer.append(value, start, end)
        length += end - start
        return this
    }

    override fun append(c: Char): Appendable {
        checkCapacity(1)
        buffer.append(c)
        length++
        return this
    }

    override fun toString(): String {
        return buffer.toString()
    }

    private fun checkCapacity(appended: Int) {
        if(appended > remaining) {
            throw RenderBufferOverflowException(
                capacity = capacity,
                length = length,
                appended = appended
            )
        }
    }
}
