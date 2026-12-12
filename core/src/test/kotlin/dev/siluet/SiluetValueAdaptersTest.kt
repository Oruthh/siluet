package dev.siluet

import dev.siluet.adapter.ValueAdapter
import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.fail

data class AdaptedPrice(val amount: Int, val currency: String)

@SiluetModel
data class AdaptableOrder(val id: Int, val total: Int)

interface AdaptableAmount {
    val cents: Int
}

class AdaptableCart(override val cents: Int) : AdaptableAmount

open class AdaptableBase(val value: Int)

class AdaptableDerived(value: Int) : AdaptableBase(value)

class ChainStart(val value: Int)

class ChainMiddle(val value: Int)

class ChainEnd(val value: Int)

/**
 * Value adapters convert application types into types that filters and directives understand. They are
 * registered on the engine, shared by all themes, and used only when a filter or directive asks for them with
 * `ctx.adapters.adapt<T>(value)`: printing, property access, truthiness, comparisons and loops always see the
 * original value.
 */
class SiluetValueAdaptersTest {

    /** Prints the adapted [AdaptedPrice] as `<amount> <currency>`, or `unsupported` when nothing adapts the value. */
    private val priceFilter: SiluetConfig.() -> Unit = {
        filter<Any?>("price") { apply { value, ctx ->
            ctx.adapters.adapt<AdaptedPrice>(value)?.let { "${it.amount} ${it.currency}" } ?: "unsupported"
        } }
    }

    private fun theme(layout: String, configure: SiluetConfig.() -> Unit): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }

    // --- reading adapted values --------------------------------------------------------------

    @Test
    fun `filter reads an adapted value`() {
        val theme = theme("{{ order | price }}") {
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "PLN") }
        }

        assertEquals("100 PLN", theme.render("home", mapOf("order" to AdaptableOrder(1, 100))))
    }

    @Test
    fun `custom directive reads an adapted value`() {
        val theme = theme("@price(order)") {
            directive("price") {
                val order = positional<Any?>("order")
                apply { _, ctx, out ->
                    val price = ctx.adapters.adapt<AdaptedPrice>(args[order])
                    out.append(price?.let { "${it.amount} ${it.currency}" } ?: "unsupported")
                }
            }
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "EUR") }
        }

        assertEquals("250 EUR", theme.render("home", mapOf("order" to AdaptableOrder(1, 250))))
    }

    @Test
    fun `value without a matching adapter adapts to null`() {
        val theme = theme("{{ order | price }}") {
            priceFilter()
            adapter<AdaptableCart, AdaptedPrice> { AdaptedPrice(it.cents, "PLN") }
        }

        assertEquals("unsupported", theme.render("home", mapOf("order" to AdaptableOrder(1, 100))))
    }

    @Test
    fun `engine without adapters adapts to null`() {
        val theme = theme("{{ order | price }}") { priceFilter() }

        assertEquals("unsupported", theme.render("home", mapOf("order" to AdaptableOrder(1, 100))))
    }

    @Test
    fun `null adapts to null without calling an adapter`() {
        val calls = AtomicInteger()
        val theme = theme("{{ missing | price }}") {
            priceFilter()
            adapter<Any, AdaptedPrice> { calls.incrementAndGet(); AdaptedPrice(0, "PLN") }
        }

        assertEquals("unsupported", theme.render("home", mapOf("missing" to null)))
        assertEquals(0, calls.get())
    }

    @Test
    fun `value that already has the target type is returned unchanged without calling an adapter`() {
        val calls = AtomicInteger()
        val original = AdaptedPrice(42, "USD")
        var seen: AdaptedPrice? = null
        val theme = theme("{{ price | probe }}") {
            filter<Any?>("probe") { apply { value, ctx ->
                seen = ctx.adapters.adapt<AdaptedPrice>(value)
                ""
            } }
            adapter<AdaptedPrice, AdaptedPrice> { calls.incrementAndGet(); AdaptedPrice(0, "XXX") }
        }

        theme.render("home", mapOf("price" to original))

        assertSame(original, seen)
        assertEquals(0, calls.get())
    }

    // --- lookup rules ------------------------------------------------------------------------

    @Test
    fun `registration order decides between two matching adapters`() {
        val theme = theme("{{ amount | price }}") {
            priceFilter()
            adapter<Number, AdaptedPrice> { AdaptedPrice(it.toInt(), "NUMBER") }
            adapter<Int, AdaptedPrice> { AdaptedPrice(it, "INT") }
        }

        assertEquals("7 NUMBER", theme.render("home", mapOf("amount" to 7)))
    }

    @Test
    fun `adapter registered later is used when the earlier one does not match`() {
        val theme = theme("{{ amount | price }}") {
            priceFilter()
            adapter<Int, AdaptedPrice> { AdaptedPrice(it, "INT") }
            adapter<Number, AdaptedPrice> { AdaptedPrice(it.toInt(), "NUMBER") }
        }

        assertEquals("7 INT", theme.render("home", mapOf("amount" to 7)))
        assertEquals("3 NUMBER", theme.render("home", mapOf("amount" to 3L)))
    }

    @Test
    fun `adapter returning null falls through to the next adapter`() {
        val theme = theme("{{ amount | price }}") {
            priceFilter()
            adapter<Int, AdaptedPrice> { if (it < 0) AdaptedPrice(it, "NEGATIVE") else null }
            adapter<Number, AdaptedPrice> { AdaptedPrice(it.toInt(), "ANY") }
        }

        assertEquals("-5 NEGATIVE", theme.render("home", mapOf("amount" to -5)))
        assertEquals("5 ANY", theme.render("home", mapOf("amount" to 5)))
    }

    @Test
    fun `all adapters returning null adapt to null`() {
        val theme = theme("{{ amount | price }}") {
            priceFilter()
            adapter<Int, AdaptedPrice> { null }
            adapter<Number, AdaptedPrice> { null }
        }

        assertEquals("unsupported", theme.render("home", mapOf("amount" to 5)))
    }

    @Test
    fun `adapter for a supertype matches a subclass`() {
        val theme = theme("{{ value | price }}") {
            priceFilter()
            adapter<AdaptableBase, AdaptedPrice> { AdaptedPrice(it.value, "BASE") }
        }

        assertEquals("9 BASE", theme.render("home", mapOf("value" to AdaptableDerived(9))))
    }

    @Test
    fun `adapter for an interface matches its implementation`() {
        val theme = theme("{{ value | price }}") {
            priceFilter()
            adapter<AdaptableAmount, AdaptedPrice> { AdaptedPrice(it.cents, "CENTS") }
        }

        assertEquals("1999 CENTS", theme.render("home", mapOf("value" to AdaptableCart(1999))))
    }

    @Test
    fun `adapters are not chained`() {
        var seen: Any? = "not read"
        val theme = theme("{{ value | probe }}") {
            filter<Any?>("probe") { apply { value, ctx ->
                seen = ctx.adapters.adapt<ChainEnd>(value)
                ""
            } }
            adapter<ChainStart, ChainMiddle> { ChainMiddle(it.value) }
            adapter<ChainMiddle, ChainEnd> { ChainEnd(it.value) }
        }

        theme.render("home", mapOf("value" to ChainStart(1)))

        assertNull(seen)
    }

    @Test
    fun `adapters only for other targets are not used`() {
        val theme = theme("{{ order | price }}") {
            priceFilter()
            adapter<AdaptableOrder, String> { "adapted" }
            adapter<AdaptableOrder, Int> { it.total }
        }

        assertEquals("unsupported", theme.render("home", mapOf("order" to AdaptableOrder(1, 100))))
    }

    @Test
    fun `matching ignores generic type arguments`() {
        val theme = theme("{{ value | price }}") {
            priceFilter()
            adapter<List<*>, AdaptedPrice> { AdaptedPrice(it.size, "ITEMS") }
        }

        assertEquals("2 ITEMS", theme.render("home", mapOf("value" to listOf("a", "b"))))
        assertEquals("3 ITEMS", theme.render("home", mapOf("value" to listOf(1, 2, 3))))
    }

    // --- registration and lookup by KClass ---------------------------------------------------

    @Test
    fun `adapter registered with KClass arguments is used`() {
        val theme = theme("{{ order | price }}") {
            priceFilter()
            adapter(AdaptableOrder::class, AdaptedPrice::class, ValueAdapter { AdaptedPrice(it.total, "KCLASS") })
        }

        assertEquals("5 KCLASS", theme.render("home", mapOf("order" to AdaptableOrder(1, 5))))
    }

    @Test
    fun `value can be adapted with a KClass target`() {
        val theme = theme("{{ order | probe }}") {
            filter<Any?>("probe") { apply { value, ctx ->
                ctx.adapters.adapt(value, AdaptedPrice::class)?.currency ?: "unsupported"
            } }
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "GBP") }
        }

        assertEquals("GBP", theme.render("home", mapOf("order" to AdaptableOrder(1, 5))))
    }

    @Test
    fun `adapters are shared by all themes of the engine`() {
        val engine = Siluet {
            defaultLocale = Locale.ENGLISH
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "PLN") }
        }
        fun theme() = engine.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to "{{ order | price }}",
                )
            )
        }

        val model = mapOf("order" to AdaptableOrder(1, 10))
        assertEquals("10 PLN", theme().render("home", model))
        assertEquals("10 PLN", theme().render("home", model))
    }

    @Test
    fun `adapted value is available in a component`() {
        val theme = Siluet {
            defaultLocale = Locale.ENGLISH
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "PLN") }
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to """@component("badge", order = order)""",
                    "components/badge.html" to "<b>{{ order | price }}</b>",
                )
            )
        }

        assertEquals("<b>10 PLN</b>", theme.render("home", mapOf("order" to AdaptableOrder(1, 10))).trim())
    }

    // --- adapters are used only when asked for -----------------------------------------------

    private val adapterCalls = AtomicInteger()

    /** Registers adapters from [AdaptableOrder] and lists to every type a template could use, counting their calls. */
    private val countingAdapters: SiluetConfig.() -> Unit = {
        adapter<AdaptableOrder, String> { adapterCalls.incrementAndGet(); "ADAPTED" }
        adapter<AdaptableOrder, Boolean> { adapterCalls.incrementAndGet(); false }
        adapter<AdaptableOrder, Int> { adapterCalls.incrementAndGet(); 7 }
        adapter<AdaptableOrder, Map<*, *>> { adapterCalls.incrementAndGet(); mapOf("total" to -1) }
        adapter<AdaptableOrder, Iterable<*>> { adapterCalls.incrementAndGet(); emptyList<Any>() }
        adapter<List<*>, Iterable<*>> { adapterCalls.incrementAndGet(); emptyList<Any>() }
    }

    private val order = AdaptableOrder(1, 100)

    private fun renderIgnoringAdapters(layout: String): String =
        theme(layout, countingAdapters).render("home", mapOf("order" to order, "orders" to listOf(order, AdaptableOrder(2, 5)))).trim()

    @Test
    fun `printing ignores adapters`() {
        assertFailsWith<SiluetSecurityException> { renderIgnoringAdapters("{{ order }}") }
        assertEquals(0, adapterCalls.get())
    }

    @Test
    fun `property access ignores adapters`() {
        assertEquals("100", renderIgnoringAdapters("{{ order.total }}"))
        assertEquals(0, adapterCalls.get())
    }

    @Test
    fun `truthiness ignores adapters`() {
        assertEquals("T", renderIgnoringAdapters("@if(order) {T} @else {F}"))
        assertEquals(0, adapterCalls.get())
    }

    @Test
    fun `comparisons ignore adapters`() {
        assertEquals("F", renderIgnoringAdapters("@if(order == 7) {T} @else {F}"))
        assertEquals(0, adapterCalls.get())
    }

    @Test
    fun `loops ignore adapters`() {
        assertEquals("[1][2]", renderIgnoringAdapters("@for(item in orders) {[{{ item.id }}]}"))
        assertEquals(0, adapterCalls.get())
    }

    @Test
    fun `built-in text filters use adapters to String`() {
        val calls = AtomicInteger()
        val theme = theme("{{ order | uppercase }}") {
            adapter<AdaptableOrder, String> { calls.incrementAndGet(); "adapted" }
        }

        assertEquals("ADAPTED", theme.render("home", mapOf("order" to AdaptableOrder(1, 100))))
        assertEquals(1, calls.get())
    }

    // --- errors ------------------------------------------------------------------------------

    @Test
    fun `adapter exception inside a filter is reported as a filter error at the print location`() {
        val theme = theme("<p>{{ order | price }}</p>") {
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { throw IllegalStateException("adapter broke") }
        }

        val exception = assertFailsWith<SiluetViewException> {
            theme.render("home", mapOf("order" to AdaptableOrder(1, 100)))
        }

        assertEquals("Filter 'price' failed: adapter broke at memory:layouts/main.html:1:15", exception.message)
        assertEquals(1 to 15, exception.sourceLocation.line to exception.sourceLocation.column)
    }

    @Test
    fun `adapter exception without a message is reported with the exception type`() {
        val theme = theme("<p>{{ order | price }}</p>") {
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { throw UnsupportedOperationException() }
        }

        val exception = assertFailsWith<SiluetViewException> {
            theme.render("home", mapOf("order" to AdaptableOrder(1, 100)))
        }

        assertEquals("Filter 'price' failed: UnsupportedOperationException at memory:layouts/main.html:1:15", exception.message)
    }

    @Test
    fun `adapter exception inside a directive is reported as a directive error`() {
        val theme = theme("@show(order)") {
            directive("show") {
                val order = positional<Any?>("order")
                apply { _, ctx, out ->
                    out.append(ctx.adapters.adapt<AdaptedPrice>(args[order]).toString())
                }
            }
            adapter<AdaptableOrder, AdaptedPrice> { throw IllegalStateException("adapter broke") }
        }

        val exception = assertFailsWith<SiluetViewException> {
            theme.render("home", mapOf("order" to AdaptableOrder(1, 100)))
        }

        assertTrue(
            exception.message!!.startsWith("Directive 'show' failed: adapter broke at memory:layouts/main.html:1:"),
            "message was: ${exception.message}"
        )
    }

    // --- thread safety -----------------------------------------------------------------------

    @Test
    fun `concurrent renders adapt values through the shared registry`() {
        val theme = theme("{{ order | price }}|{{ amount | price }}") {
            priceFilter()
            adapter<AdaptableOrder, AdaptedPrice> { AdaptedPrice(it.total, "ORDER") }
            adapter<Int, AdaptedPrice> { if (it % 2 == 0) AdaptedPrice(it, "EVEN") else null }
            adapter<Number, AdaptedPrice> { AdaptedPrice(it.toInt(), "NUMBER") }
        }

        val threads = 16
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val errors = ConcurrentLinkedQueue<String>()
        try {
            repeat(threads) { thread ->
                pool.execute {
                    start.await()
                    repeat(500) { i ->
                        val amount = thread * 1_000 + i
                        val expected = "$i ORDER|$amount ${if (amount % 2 == 0) "EVEN" else "NUMBER"}"
                        try {
                            val html = theme.render("home", mapOf("order" to AdaptableOrder(thread, i), "amount" to amount))
                            if (html != expected) errors += "expected $expected, got $html"
                        } catch (e: Throwable) {
                            errors += e.toString()
                        }
                    }
                }
            }
            start.countDown()
            pool.shutdown()
            if (!pool.awaitTermination(2, TimeUnit.MINUTES)) fail("concurrent renders did not finish in time")
        } finally {
            pool.shutdownNow()
        }

        assertTrue(errors.isEmpty(), errors.take(5).joinToString("\n"))
    }
}
