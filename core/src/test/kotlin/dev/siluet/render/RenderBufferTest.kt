package dev.siluet.render

import dev.siluet.exception.internal.RenderBufferOverflowException
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RenderBufferTest {

    @Test
    fun `output may be longer than the initial capacity`() {
        val buffer = RenderBuffer(maxCapacity = 100, initialCapacity = 2)

        buffer.append("0123456789")

        assertEquals("0123456789", buffer.toString())
        assertEquals(90, buffer.remaining)
    }

    @Test
    fun `an initial capacity above the limit does not raise the limit`() {
        val buffer = RenderBuffer(maxCapacity = 3, initialCapacity = 1_000)

        buffer.append("abc")

        assertFailsWith<RenderBufferOverflowException> { buffer.append('d') }
        assertEquals("abc", buffer.toString())
    }

    @Test
    fun `the next capacity leaves room for a slightly longer output`() {
        assertEquals(9_000, RenderBuffer.capacityFor(8_000))
        assertEquals(0, RenderBuffer.capacityFor(0))
    }

    @Test
    fun `the next capacity is limited for very long outputs`() {
        val limit = RenderBuffer.capacityFor(Int.MAX_VALUE)

        assertTrue(limit in 1..200_000, "capacity: $limit")
        assertEquals(limit, RenderBuffer.capacityFor(10_000_000))
    }
}
