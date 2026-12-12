package dev.siluet.adapter

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [ValueAdapters.canAdapt] answers whether a value can be adapted to a type, using the same lookup rules as
 * [ValueAdapters.adapt] but without running any adapter.
 */
class ValueAdaptersCanAdaptTest {

    private class Price(val cents: Long)

    private open class Source

    private class SubSource : Source()

    private var calls = 0

    @Suppress("UNCHECKED_CAST")
    private fun adapters(vararg entries: Pair<AdapterKey, ValueAdapter<*, *>>): ValueAdapters =
        ValueAdapters(entries.associate { (key, adapter) -> key to adapter as ValueAdapter<Any, Any> })

    private val counting = adapters(
        AdapterKey(Price::class, Long::class) to ValueAdapter<Price, Long> { calls++; it.cents },
        AdapterKey(Source::class, String::class) to ValueAdapter<Source, String> { calls++; "source" },
    )

    @Test
    fun `value that already is the target type can be adapted`() {
        assertTrue(ValueAdapters.EMPTY.canAdapt(42, Int::class))
        assertTrue(ValueAdapters.EMPTY.canAdapt<CharSequence>("text"))
    }

    @Test
    fun `value with a registered adapter can be adapted without running the adapter`() {
        assertTrue(counting.canAdapt(Price(500), Long::class))
        assertTrue(counting.canAdapt<Long>(Price(500)))

        assertEquals(0, calls)
    }

    @Test
    fun `adapter registered for a supertype of the value counts`() {
        assertTrue(counting.canAdapt<String>(SubSource()))
    }

    @Test
    fun `value without an adapter cannot be adapted`() {
        assertFalse(counting.canAdapt<Long>("text"))
        assertFalse(counting.canAdapt<Int>(Price(500)))
    }

    @Test
    fun `null cannot be adapted`() {
        assertFalse(counting.canAdapt<Long>(null))
        assertFalse(ValueAdapters.EMPTY.canAdapt(null, Any::class))
    }
}
