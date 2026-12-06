package dev.siluet.filter.declaration

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.filter.SiluetFilter
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import dev.siluet.declaration.Args
import dev.siluet.declaration.Signature
import dev.siluet.declaration.shortName
import dev.siluet.declaration.type
import org.junit.jupiter.api.Test
import java.util.Currency
import kotlin.reflect.typeOf
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private enum class Mode { SHORT, LONG_FORM }

private class Amount(val value: Long)

/** Class form with a description and two accepted types. */
private class SymbolFilter : SiluetFilter<Any>(type<Currency>(), type<Amount>()) {
    override val description = "Prints the symbol of a currency."

    override fun apply(value: Any, args: Args, context: RenderContext): Any? = value
}

private object LabelPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.filter<String>("label") { apply { value, _ -> value } }
    }
}

/**
 * The signatures of registered filters are readable from the engine and from the configuration, with types as
 * [kotlin.reflect.KType], for docs and editor tooling.
 */
class FilterSignatureViewTest {

    private val siluet = Siluet {
        filter<String>("excerpt") {
            description = "Shortens a text."
            positional<Int>("length") { description = "Maximum number of characters." }
            positional("suffix", default = "…")
            named("mode", default = Mode.LONG_FORM) { description = "How to cut." }
            named("strict", default = false)
            named<Currency>("currency")
            named<Currency?>("fallback", default = null)
            named("ratio", default = 0.5)
            named("money", default = Currency.getInstance("PLN"))
            apply { value, _ -> value }
        }
        filter<String?>("orEmpty") { apply { value, _ -> value ?: "" } }
        filter("symbol", SymbolFilter())
        install(LabelPlugin)
    }

    private val excerpt = siluet.filters.getValue("excerpt")

    @Test
    fun `engine lists registered filters by name`() {
        assertTrue(siluet.filters.keys.containsAll(setOf("excerpt", "orEmpty", "symbol", "label")))
        assertEquals("excerpt", excerpt.name)
    }

    @Test
    fun `configuration lists the same signatures`() {
        val config = SiluetConfig().apply { filter("symbol", SymbolFilter()) }

        assertEquals(Siluet { filter("symbol", SymbolFilter()) }.filters.getValue("symbol"), config.filters.getValue("symbol"))
    }

    @Test
    fun `filter signature is a signature`() {
        assertIs<Signature>(excerpt)
    }

    @Test
    fun `accepted types are KTypes in declaration order`() {
        assertEquals(listOf(typeOf<String>()), excerpt.accepts)
        assertEquals(listOf(typeOf<String?>()), siluet.filters.getValue("orEmpty").accepts)
        assertEquals(listOf(typeOf<Currency>(), typeOf<Amount>()), siluet.filters.getValue("symbol").accepts)
    }

    @Test
    fun `descriptions of the filter`() {
        assertEquals("Shortens a text.", excerpt.description)
        assertEquals("Prints the symbol of a currency.", siluet.filters.getValue("symbol").description)
        assertNull(siluet.filters.getValue("orEmpty").description)
    }

    @Test
    fun `owner is the plugin or null for the application`() {
        assertNull(excerpt.owner)
        assertEquals("LabelPlugin", siluet.filters.getValue("label").owner)
    }

    @Test
    fun `positional and named parameters in declaration order`() {
        assertEquals(listOf("length", "suffix"), excerpt.positional.map { it.name })
        assertEquals(listOf("mode", "strict", "currency", "fallback", "ratio", "money"), excerpt.named.map { it.name })
    }

    @Test
    fun `required parameter`() {
        val length = excerpt.positional[0]

        assertEquals(typeOf<Int>(), length.type)
        assertTrue(length.required)
        assertNull(length.default)
        assertNull(length.defaultText)
        assertEquals("Maximum number of characters.", length.description)
        assertNull(length.allowedValues)
    }

    @Test
    fun `optional parameter with a default`() {
        val suffix = excerpt.positional[1]

        assertEquals(typeOf<String>(), suffix.type)
        assertEquals(false, suffix.required)
        assertEquals("…", suffix.default)
        assertNull(suffix.description)
    }

    @Test
    fun `enum parameter lists its template values`() {
        val mode = excerpt.named.first { it.name == "mode" }

        assertEquals(typeOf<Mode>(), mode.type)
        assertEquals(Mode.LONG_FORM, mode.default)
        assertEquals(listOf("short", "longForm"), mode.allowedValues)
        assertEquals("How to cut.", mode.description)
    }

    @Test
    fun `nullable parameter type`() {
        val fallback = excerpt.named.first { it.name == "fallback" }

        assertEquals(typeOf<Currency?>(), fallback.type)
        assertEquals(false, fallback.required)
        assertNull(fallback.default)
    }

    @Test
    fun `default text is written like a template literal`() {
        fun text(name: String) = (excerpt.positional + excerpt.named).first { it.name == name }.defaultText

        assertEquals("\"…\"", text("suffix"))
        assertEquals("\"longForm\"", text("mode"))
        assertEquals("false", text("strict"))
        assertEquals("0.5", text("ratio"))
        assertEquals("null", text("fallback"))
        assertNull(text("money"), "a default that has no template literal has no text")
        assertNull(text("currency"), "a required parameter has no default")
    }

    @Test
    fun `short names of types`() {
        assertEquals("Currency", typeOf<Currency>().shortName())
        assertEquals("String?", typeOf<String?>().shortName())
        assertEquals("List<*>", typeOf<List<*>>().shortName())
        assertEquals("Map<*, *>?", typeOf<Map<*, *>?>().shortName())
    }
}
