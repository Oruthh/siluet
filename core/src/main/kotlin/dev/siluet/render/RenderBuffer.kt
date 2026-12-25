package dev.siluet.render

import dev.siluet.exception.internal.RenderBufferOverflowException

internal class RenderBuffer(
    val maxCapacity: Int,
    initialCapacity: Int
) : Appendable {
    private val buffer = StringBuilder(minOf(initialCapacity, maxCapacity))

    var length: Int = 0
        private set

    val remaining: Int
        get() = maxCapacity - length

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
                capacity = maxCapacity,
                length = length,
                appended = appended
            )
        }
    }

    companion object {
        const val DEFAULT_INITIAL_CAPACITY = 4_096
        private const val MAX_REMEMBERED_LENGTH = 128 * 1_024

        fun capacityFor(outputLength: Int): Int {
            return minOf(outputLength, MAX_REMEMBERED_LENGTH) * 9 / 8
        }
    }
}
