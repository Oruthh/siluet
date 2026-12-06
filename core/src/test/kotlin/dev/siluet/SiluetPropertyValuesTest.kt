package dev.siluet

import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Section and block properties in JSON blueprints can be text, numbers, booleans, `null`, arrays and objects,
 * nested at any depth. Keys starting with `$` are reserved for built-in keys, so `t` and every other key are plain
 * data. Property values are not translated: text that depends on the locale belongs in the section view, through
 * the `t` filter. Templates, components and filters see plain values.
 */
class SiluetPropertyValuesTest {

    private fun theme(
        properties: String,
        section: String,
        assets: Map<String, String> = emptyMap(),
        strict: Boolean = false,
        configure: SiluetConfig.() -> Unit = {},
    ): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to
                        """{ "layout": "main", "sections": { "hero": { "name": "hero", "properties": $properties } } }""",
                    "layouts/main.html" to "@sections()",
                    "sections/hero.html" to section,
                ) + assets
            )
        }

    private fun SiluetTheme.renderIn(tag: String): String = render("home") { locale = Locale.forLanguageTag(tag) }.trim()

    private fun blueprintError(properties: String): SiluetBlueprintException =
        assertFailsWith<SiluetBlueprintException> { theme(properties, "<p></p>").renderIn("pl") }

    // --- plain values ------------------------------------------------------------------------

    @Test
    fun `string starting with t colon is plain text`() {
        val theme = theme("""{ "code": "t:100", "note": "t:store.title" }""", "{{ section.properties.code }}|{{ section.properties.note }}")

        assertEquals("t:100|t:store.title", theme.renderIn("pl"))
    }

    // --- arrays and objects -------------------------------------------------------------------

    @Test
    fun `array of primitives can be iterated`() {
        val theme = theme("""{ "sizes": ["S", "M", "L"] }""", "@for(size in section.properties.sizes) {[{{ size }}]}")

        assertEquals("[S][M][L]", theme.renderIn("pl"))
    }

    @Test
    fun `object fields are read with a dot`() {
        val theme = theme(
            """{ "image": { "src": "/img/hero.webp", "width": 1200 } }""",
            "{{ section.properties.image.src }}|{{ section.properties.image.width }}",
        )

        assertEquals("/img/hero.webp|1200", theme.renderIn("pl"))
    }

    @Test
    fun `arrays and objects can be nested at any depth`() {
        val theme = theme(
            """{ "menu": { "groups": [ { "items": [ { "label": "A" }, { "label": "B" } ] }, { "items": [ { "label": "C" } ] } ] } }""",
            "@for(group in section.properties.menu.groups) {(@for(item in group.items) {[{{ item.label }}]})}",
        )

        assertEquals("([A][B])([C])", theme.renderIn("pl").replace(" ", ""))
    }

    @Test
    fun `values inside arrays keep their types`() {
        val theme = theme(
            """{ "values": [1, 2.5, 10000000000, true, "text"] }""",
            "@for(value in section.properties.values) {[{{ value }}]}",
        )

        assertEquals("[1][2.5][10000000000][true][text]", theme.renderIn("pl"))
    }

    @Test
    fun `JSON strings that look like numbers or booleans stay text`() {
        val theme = theme(
            """{ "code": "007", "sku": "1e3", "zero": "0", "flag": "false", "codes": ["007", "1e3"] }""",
            "{{ section.properties.code }}|{{ section.properties.sku }}|" +
                "@if(section.properties.zero) {Y} @else {N}|@if(section.properties.flag) {Y} @else {N}|" +
                "@for(code in section.properties.codes) {[{{ code }}]}",
        )

        assertEquals("007|1e3|Y|Y|[007][1e3]", theme.renderIn("pl").replace(" ", ""))
    }

    @Test
    fun `key t is plain data in an ordinary object`() {
        val theme = theme(
            """{ "legend": { "t": "Temperature", "unit": "°C" } }""",
            "{{ section.properties.legend.t }} {{ section.properties.legend.unit }}",
        )

        assertEquals("Temperature °C", theme.renderIn("pl"))
    }

    @Test
    fun `list of objects can be passed to a component`() {
        val theme = theme(
            """{ "links": [ { "url": "/shipping", "label": "Shipping" }, { "url": "/returns", "label": "Returns" } ] }""",
            """@component("menu", links = section.properties.links)""",
            mapOf("components/menu.html" to "@for(link in links) {[{{ link.label }}]}"),
            strict = true,
        )

        assertEquals("[Shipping][Returns]", theme.renderIn("pl"))
    }

    @Test
    fun `filters receive plain values`() {
        val theme = theme(
            """{ "labels": [ "Shipping", "Returns" ] }""",
            "{{ section.properties.labels | describe }}",
        ) {
            filter<Any?>("describe") { apply { value, _ ->
                (value as List<*>).joinToString(",") { "${it!!::class.simpleName}:$it" }
            } }
        }

        assertEquals("String:Shipping,String:Returns", theme.renderIn("pl"))
    }

    // --- empty values and null ----------------------------------------------------------------

    @Test
    fun `empty arrays and objects are falsy`() {
        val theme = theme(
            """{ "items": [], "meta": {}, "tags": ["a"], "info": { "a": 1 } }""",
            "@if(section.properties.items) {Y} @else {N}|@if(section.properties.meta) {Y} @else {N}|" +
                "@if(section.properties.tags) {Y} @else {N}|@if(section.properties.info) {Y} @else {N}",
        )

        assertEquals("N|N|Y|Y", theme.renderIn("pl").replace(" ", ""))
    }

    @Test
    fun `null prints nothing and is falsy`() {
        val theme = theme(
            """{ "subtitle": null }""",
            "[{{ section.properties.subtitle }}]@if(section.properties.subtitle) {Y} @else {N}",
        )

        assertEquals("[]N", theme.renderIn("pl").replace(" ", ""))
    }

    // --- reserved keys -----------------------------------------------------------------------

    @Test
    fun `translation objects are not supported`() {
        assertEquals(
            "Key '\$t' in property 'title' must not start with '\$', which is reserved for built-in keys " +
                "in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}t": "store.title" } }""").message,
        )
        assertEquals(
            "Key '\$t' in property 'links[1].label' must not start with '\$', which is reserved for built-in keys " +
                "in memory:templates/home.json",
            blueprintError("""{ "links": [ { "label": "A" }, { "label": { "${'$'}t": "footer.returns" } } ] }""").message,
        )
    }

    @Test
    fun `keys starting with a dollar sign are reserved`() {
        assertEquals(
            "Key '\$label' in property 'links[0]' must not start with '\$', which is reserved for built-in keys " +
                    "in memory:templates/home.json",
            blueprintError("""{ "links": [ { "${'$'}label": "x" } ] }""").message,
        )
        assertEquals(
            "Key '\$T' in property 'title' must not start with '\$', which is reserved for built-in keys " +
                    "in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}T": "store.title" } }""").message,
        )
    }

    @Test
    fun `property names starting with a dollar sign are reserved`() {
        assertEquals(
            "Property name '\$title' must not start with '\$', which is reserved for built-in keys " +
                    "in memory:templates/home.json",
            blueprintError("""{ "${'$'}title": "x" }""").message,
        )
    }

    @Test
    fun `reserved key in a block property and a section group property names their files`() {
        val blockError = assertFailsWith<SiluetBlueprintException> {
            Siluet { defaultLocale = Locale.ENGLISH }.theme {
                assetLoader = InMemorySiluetAssetLoader(
                    mapOf(
                        "templates/home.json" to """
                            { "layout": "main", "sections": { "hero": { "name": "hero",
                              "blocks": { "first": { "name": "item", "properties": { "label": { "${'$'}t": "x" } } } } } } }
                        """.trimIndent(),
                        "layouts/main.html" to "@sections()",
                        "sections/hero.html" to "",
                    )
                )
            }.renderIn("pl")
        }
        assertEquals(
            "Key '\$t' in property 'label' must not start with '\$', which is reserved for built-in keys in memory:templates/home.json",
            blockError.message,
        )

        val groupError = assertFailsWith<SiluetBlueprintException> {
            Siluet { defaultLocale = Locale.ENGLISH }.theme {
                assetLoader = InMemorySiluetAssetLoader(
                    mapOf(
                        "templates/home.json" to """{ "layout": "main" }""",
                        "layouts/main.html" to """@sections("footer")""",
                        "sections/groups/footer.json" to
                            """{ "sections": { "links": { "name": "links", "properties": { "title": { "${'$'}t": "x" } } } } }""",
                        "sections/links.html" to "",
                    )
                )
            }.renderIn("pl")
        }
        assertEquals("memory:sections/groups/footer.json", groupError.sourceName)
    }
}
