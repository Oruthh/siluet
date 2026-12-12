package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.html.HTMLEscape
import dev.siluet.html.asSafeHTML
import dev.siluet.render.SiluetPrintable
import dev.siluet.security.annotation.SiluetIgnore
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@SiluetModel
data class PrintingAccount(val login: String, @SiluetIgnore val passwordHash: String)

class PrintingUnannotated(val name: String) {
    override fun toString(): String = "unannotated-secret"
}

@SiluetModel
class PrintingHolder(val value: Any?)

enum class PrintingStatus {
    ACTIVE {
        override fun toString(): String = "overridden toString"
    },
}

class PrintingBadge(private val label: String) : SiluetPrintable {
    override fun toTemplateText(): CharSequence = label

    override fun toString(): String = "PrintingBadge(internal)"
}

class PrintingIcon(private val name: String) : SiluetPrintable {
    override fun toTemplateText(): CharSequence = "<i class=\"$name\"></i>".asSafeHTML()
}

class PrintingNumber(private val value: Int) : Number() {
    override fun toByte(): Byte = value.toByte()
    override fun toDouble(): Double = value.toDouble()
    override fun toFloat(): Float = value.toFloat()
    override fun toInt(): Int = value
    override fun toLong(): Long = value.toLong()
    override fun toShort(): Short = value.toShort()
    override fun toString(): String = "custom-number-secret"
}

/**
 * Only values meant to be printed reach the output: text, numbers, booleans, characters, enums (by name), `java.time`
 * and `kotlin.time` values, [Locale], [UUID], [Currency], [dev.siluet.html.SafeHTML] and [SiluetPrintable]. Anything
 * else fails the render with [SiluetSecurityException] instead of printing its `toString()`, also in translation
 * parameters, `rawHTML`, component and section group names and [dev.siluet.render.RenderContext.printableText].
 */
class SiluetPrintingTest {

    private val locales = mapOf(
        "locales/en.json" to """{ "greeting": "Hello {name}!", "markup": "<b>{name}</b>" }""",
    )

    private fun theme(
        layout: String,
        components: Map<String, String> = emptyMap(),
        configure: SiluetConfig.() -> Unit = {},
    ): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + components + mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
        configure: SiluetConfig.() -> Unit = {},
    ): String = theme(layout, components, configure).render("home", model)

    private fun printError(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        components: Map<String, String> = emptyMap(),
        configure: SiluetConfig.() -> Unit = {},
    ): SiluetSecurityException =
        assertFailsWith<SiluetSecurityException> { render(layout, model, components, configure) }

    private fun print(value: Any?): String = render("[{{ value }}]", mapOf("value" to value))

    // --- printable values ------------------------------------------------------------------------

    @Test
    fun `text is printed`() {
        assertEquals("[Mug]", print("Mug"))
        assertEquals("[built]", print(StringBuilder("built")))
    }

    @Test
    fun `text is escaped`() {
        assertEquals("[&lt;b&gt;]", print("<b>"))
    }

    @Test
    fun `SafeHTML is printed as it is`() {
        assertEquals("[<b>bold</b>]", print("<b>bold</b>".asSafeHTML()))
    }

    @Test
    fun `null prints nothing`() {
        assertEquals("[]", print(null))
    }

    @Test
    fun `numbers are printed`() {
        assertEquals("[42]", print(42))
        assertEquals("[42]", print(42L))
        assertEquals("[4.5]", print(4.5))
        assertEquals("[1.50]", print(BigDecimal("1.50")))
    }

    @Test
    fun `booleans and characters are printed`() {
        assertEquals("[true]", print(true))
        assertEquals("[c]", print('c'))
    }

    @Test
    fun `enum is printed by its name, not its toString`() {
        assertEquals("[ACTIVE]", print(PrintingStatus.ACTIVE))
    }

    @Test
    fun `java time values are printed`() {
        assertEquals("[2026-12-09]", print(LocalDate.of(2026, 12, 9)))
        assertEquals("[PT1M30S]", print(java.time.Duration.ofSeconds(90)))
    }

    @Test
    fun `kotlin time values are printed`() {
        assertEquals("[5s]", print(5.seconds))
    }

    @Test
    fun `Locale UUID and Currency are printed`() {
        assertEquals("[pl_PL]", print(Locale.of("pl", "PL")))
        assertEquals("[00000000-0000-0000-0000-000000000007]", print(UUID(0L, 7L)))
        assertEquals("[PLN]", print(Currency.getInstance("PLN")))
    }

    @Test
    fun `printable values returned by getters are printed`() {
        val account = PrintingAccount("john", "secret-hash")

        assertEquals("[john]", render("[{{ account.login }}]", mapOf("account" to account)))
    }

    // --- SiluetPrintable -------------------------------------------------------------------------

    @Test
    fun `SiluetPrintable prints its template text, not its toString`() {
        assertEquals("[New]", print(PrintingBadge("New")))
    }

    @Test
    fun `template text of SiluetPrintable is escaped`() {
        assertEquals("[&lt;new&gt;]", print(PrintingBadge("<new>")))
    }

    @Test
    fun `SiluetPrintable returning SafeHTML is printed as it is`() {
        assertEquals("""[<i class="star"></i>]""", print(PrintingIcon("star")))
    }

    @Test
    fun `filters still receive the SiluetPrintable object itself`() {
        val rendered = render("[{{ value | describe }}]", mapOf("value" to PrintingBadge("New"))) {
            filter<Any>("describe") { apply { value, _ -> value::class.simpleName!! } }
        }

        assertEquals("[PrintingBadge]", rendered)
    }

    // --- values that are not printed -------------------------------------------------------------

    @Test
    fun `template model is not printed`() {
        val exception = printError("{{ account }}", mapOf("account" to PrintingAccount("john", "secret-hash")))

        val message = exception.message.orEmpty()
        assertFalse(message.contains("secret-hash"), "The message must not contain the value: $message")
        assertTrue(message.contains(PrintingAccount::class.java.name), "Message should name the class: $message")
        assertTrue(message.contains("SiluetPrintable"), "Message should mention SiluetPrintable: $message")
        assertFalse(message.contains("filter"), "No filter accepts the value, so none should be suggested: $message")
    }

    @Test
    fun `unannotated object is not printed`() {
        val exception = printError("{{ value }}", mapOf("value" to PrintingUnannotated("John")))

        assertFalse(exception.message.orEmpty().contains("unannotated-secret"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `object returned by a getter is not printed`() {
        printError("{{ holder.value }}", mapOf("holder" to PrintingHolder(PrintingUnannotated("John"))))
    }

    @Test
    fun `lists sets arrays and maps are not printed`() {
        printError("{{ value }}", mapOf("value" to listOf("a", "b")))
        printError("{{ value }}", mapOf("value" to setOf("a")))
        printError("{{ value }}", mapOf("value" to arrayOf("a")))
        printError("{{ value }}", mapOf("value" to intArrayOf(1)))
        printError("{{ value }}", mapOf("value" to mapOf("a" to 1)))
    }

    @Test
    fun `Unit is not printed`() {
        printError("{{ value }}", mapOf("value" to Unit))
    }

    @Test
    fun `custom numbers are not printed`() {
        val exception = printError("{{ value }}", mapOf("value" to PrintingNumber(5)))

        assertFalse(exception.message.orEmpty().contains("custom-number-secret"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `atomic numbers are not printed`() {
        printError("{{ value }}", mapOf("value" to AtomicInteger(5)))
    }

    // --- suggested filters -----------------------------------------------------------------------

    @Test
    fun `filter that accepts the value is suggested`() {
        val exception = printError("{{ account }}", mapOf("account" to PrintingAccount("john", "secret-hash"))) {
            filter<PrintingAccount>("accountLabel") { apply { value, _ -> value.login } }
        }

        val message = exception.message.orEmpty()
        assertTrue(message.contains("'accountLabel'"), "Message should suggest the filter: $message")
        assertTrue(message.contains("SiluetPrintable"), "Message should still mention SiluetPrintable: $message")
    }

    @Test
    fun `several matching filters are suggested in alphabetical order`() {
        val exception = printError("{{ account }}", mapOf("account" to PrintingAccount("john", "secret-hash"))) {
            filter<PrintingAccount>("zLabel") { apply { value, _ -> value.login } }
            filter<PrintingAccount>("aLabel") { apply { value, _ -> value.login } }
        }

        val message = exception.message.orEmpty()
        assertTrue(message.contains("'aLabel', 'zLabel'"), "Message should list the filters alphabetically: $message")
    }

    @Test
    fun `filter reachable through a value adapter is suggested`() {
        val exception = printError("{{ value }}", mapOf("value" to PrintingUnannotated("John"))) {
            filter<PrintingAccount>("accountLabel") { apply { value, _ -> value.login } }
            adapter<PrintingUnannotated, PrintingAccount> { PrintingAccount(it.name, "") }
        }

        assertTrue(exception.message.orEmpty().contains("'accountLabel'"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `adapters are not called to find the suggested filters`() {
        var calls = 0
        printError("{{ value }}", mapOf("value" to PrintingUnannotated("John"))) {
            filter<PrintingAccount>("accountLabel") { apply { value, _ -> value.login } }
            adapter<PrintingUnannotated, PrintingAccount> { calls++; PrintingAccount(it.name, "") }
        }

        assertEquals(0, calls)
    }

    @Test
    fun `filters that accept any value are not suggested`() {
        val exception = printError("{{ value }}", mapOf("value" to PrintingUnannotated("John"))) {
            filter<Any>("describe") { apply { value, _ -> value::class.simpleName!! } }
        }

        val message = exception.message.orEmpty()
        assertFalse(message.contains("describe"), "Unexpected message: $message")
        assertFalse(message.contains("rawHTML"), "Unexpected message: $message")
        assertFalse(message.contains("default"), "Unexpected message: $message")
    }

    @Test
    fun `built-in filters that accept the value are suggested`() {
        val exception = printError("{{ value }}", mapOf("value" to AtomicInteger(5)))

        val message = exception.message.orEmpty()
        assertTrue(message.contains("'number'"), "Unexpected message: $message")
        assertTrue(message.contains("'percent'"), "Unexpected message: $message")
    }

    @Test
    fun `object is not printed without strict mode either`() {
        printError("{{ value }}", mapOf("value" to PrintingUnannotated("John"))) { strictMode = false }
    }

    @Test
    fun `object given as a default value is not printed`() {
        printError("{{ missing | default(value) }}", mapOf("value" to PrintingUnannotated("John")))
    }

    @Test
    fun `object returned by a filter is not printed`() {
        printError("{{ value | wrap }}", mapOf("value" to "x")) {
            filter<String>("wrap") { apply { value, _ -> PrintingHolder(value) } }
        }
    }

    @Test
    fun `error points at the printed expression`() {
        val exception = printError("<p>\n  {{ value }}</p>", mapOf("value" to PrintingUnannotated("John")))

        val location = assertNotNull(exception.sourceLocation)
        assertEquals("memory:layouts/main.html", location.filePath)
        assertEquals(2 to 6, location.line to location.column)
    }

    // --- values that are used but not printed ----------------------------------------------------

    @Test
    fun `objects can still be tested, iterated and counted`() {
        val model = mapOf("value" to PrintingUnannotated("John"), "list" to listOf("a", "b"))

        assertEquals("yes[a][b] 2", render("@if(value) {yes} @for(item in list) {[{{ item }}]} {{ list.size }}", model))
    }

    @Test
    fun `objects can still be passed to components`() {
        val rendered = render(
            """@component("card", account = account)""",
            mapOf("account" to PrintingAccount("john", "secret-hash")),
            components = mapOf("components/card.html" to "<b>{{ account.login }}</b>"),
        )

        assertEquals("<b>john</b>", rendered)
    }

    // --- translation parameters ------------------------------------------------------------------

    @Test
    fun `object is not printed as a translation parameter`() {
        val exception = printError(
            """{{ "greeting" | t(name = value) }}""",
            mapOf("value" to PrintingAccount("john", "secret-hash")),
        )

        assertFalse(exception.message.orEmpty().contains("secret-hash"), "Unexpected message: ${exception.message}")
        assertNotNull(exception.sourceLocation)
    }

    @Test
    fun `enum translation parameter is printed by its name`() {
        assertEquals("Hello ACTIVE!", render("""{{ "greeting" | t(name = value) }}""", mapOf("value" to PrintingStatus.ACTIVE)))
    }

    @Test
    fun `SiluetPrintable translation parameter prints its template text`() {
        assertEquals("Hello New!", render("""{{ "greeting" | t(name = value) }}""", mapOf("value" to PrintingBadge("New"))))
    }

    @Test
    fun `list is not printed as a translation parameter`() {
        printError("""{{ "greeting" | t(name = value) }}""", mapOf("value" to listOf("a")))
    }

    // --- rawHTML ---------------------------------------------------------------------------------

    @Test
    fun `rawHTML prints text and numbers`() {
        assertEquals("<b>x</b> 42", render("{{ html | rawHTML }} {{ number | rawHTML }}", mapOf("html" to "<b>x</b>", "number" to 42)))
    }

    @Test
    fun `rawHTML does not print an object`() {
        val exception = printError("{{ value | rawHTML }}", mapOf("value" to PrintingUnannotated("John")))

        assertFalse(exception.message.orEmpty().contains("unannotated-secret"), "Unexpected message: ${exception.message}")
    }

    // --- component and section group names -------------------------------------------------------

    @Test
    fun `component name must be printable`() {
        printError(
            "@component(value)",
            mapOf("value" to PrintingUnannotated("John")),
            components = mapOf("components/unannotated-secret.html" to "leaked"),
        )
    }

    @Test
    fun `sections group name must be printable`() {
        printError("@sections(value)", mapOf("value" to PrintingUnannotated("John")))
    }

    // --- custom directives -----------------------------------------------------------------------

    @Test
    fun `object escaped by a custom directive is not printed`() {
        val exception = printError("@badge(value)", mapOf("value" to PrintingUnannotated("John"))) {
            directive("badge") {
                val label = positional<Any?>("label")
                apply { _, ctx, out -> out.append(HTMLEscape.escape(ctx.printableText(args[label]))) }
            }
        }

        assertFalse(exception.message.orEmpty().contains("unannotated-secret"), "Unexpected message: ${exception.message}")
    }
}
