package dev.siluet

import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Section and block properties in JSON blueprints can be text, numbers, booleans, `null`, arrays and objects,
 * nested at any depth. A translated value is an object with a single `$t` key; keys starting with `$` are
 * reserved for built-in keys, so `t` and every other key are plain data. Translations are resolved for the render
 * locale when a property is read, so templates, components and filters only see plain values.
 */
class SiluetPropertyValuesTest {

    private val locales = mapOf(
        "locales/en.json" to """
            {
              "store": { "title": "Why us" },
              "footer": { "shipping": "Shipping", "returns": "Returns", "contact": "Contact" },
              "hero": { "alt": "Hero image" },
              "greeting": "Hello {name}!",
              "price": "Price: \\{net\\}"
            }
        """.trimIndent(),
        "locales/pl.json" to """
            {
              "store": { "title": "Dlaczego my" },
              "footer": { "shipping": "Wysyłka", "returns": "Zwroty" },
              "hero": { "alt": "Baner" }
            }
        """.trimIndent(),
    )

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
                locales + mapOf(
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

    // --- translations -------------------------------------------------------------------------

    @Test
    fun `string starting with t colon is plain text`() {
        val theme = theme("""{ "code": "t:100", "note": "t:store.title" }""", "{{ section.properties.code }}|{{ section.properties.note }}")

        assertEquals("t:100|t:store.title", theme.renderIn("pl"))
    }

    @Test
    fun `translation object is translated for the render locale`() {
        val theme = theme("""{ "title": { "${'$'}t": "store.title" } }""", "{{ section.properties.title }}")

        assertEquals("Dlaczego my", theme.renderIn("pl"))
        assertEquals("Why us", theme.renderIn("en"))
    }

    @Test
    fun `translation falls back along the chain`() {
        val theme = theme("""{ "title": { "${'$'}t": "footer.contact" } }""", "{{ section.properties.title }}")

        assertEquals("Contact", theme.renderIn("pl"))
    }

    @Test
    fun `block property can be translated`() {
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + mapOf(
                    "templates/home.json" to """
                        {
                          "layout": "main",
                          "sections": {
                            "hero": {
                              "name": "hero",
                              "blocks": { "first": { "name": "item", "properties": { "label": { "${'$'}t": "footer.shipping" } } } }
                            }
                          }
                        }
                    """.trimIndent(),
                    "layouts/main.html" to "@sections()",
                    "sections/hero.html" to "@for(block in section.blocks) { {{ block.properties.label }} }",
                )
            )
        }

        assertEquals("Wysyłka", theme.renderIn("pl"))
    }

    @Test
    fun `property of a section group can be translated`() {
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                locales + mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to """@sections("footer")""",
                    "sections/groups/footer.json" to
                        """{ "sections": { "links": { "name": "links", "properties": { "title": { "${'$'}t": "footer.returns" } } } } }""",
                    "sections/links.html" to "{{ section.properties.title }}",
                )
            )
        }

        assertEquals("Zwroty", theme.renderIn("pl"))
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

    // --- translations inside arrays and objects -----------------------------------------------

    private val links = """
        { "links": [
          { "url": "/shipping", "label": { "${'$'}t": "footer.shipping" } },
          { "url": "/returns", "label": { "${'$'}t": "footer.returns" } }
        ] }
    """.trimIndent()

    @Test
    fun `list of objects with a translated field`() {
        val theme = theme(links, """@for(link in section.properties.links) {<a href="{{ link.url }}">{{ link.label }}</a>}""")

        assertEquals("""<a href="/shipping">Wysyłka</a><a href="/returns">Zwroty</a>""", theme.renderIn("pl"))
        assertEquals("""<a href="/shipping">Shipping</a><a href="/returns">Returns</a>""", theme.renderIn("en"))
    }

    @Test
    fun `list of translated strings as a loop variable`() {
        val theme = theme(
            """{ "labels": [ { "${'$'}t": "footer.shipping" }, { "${'$'}t": "footer.returns" } ] }""",
            "@for(label in section.properties.labels) {[{{ label }}]}",
        )

        assertEquals("[Wysyłka][Zwroty]", theme.renderIn("pl"))
    }

    @Test
    fun `translated field of an object`() {
        val theme = theme(
            """{ "image": { "src": "/img/hero.webp", "alt": { "${'$'}t": "hero.alt" } } }""",
            """<img src="{{ section.properties.image.src }}" alt="{{ section.properties.image.alt }}">""",
        )

        assertEquals("""<img src="/img/hero.webp" alt="Baner">""", theme.renderIn("pl"))
    }

    @Test
    fun `list with translated fields can be passed to a component`() {
        val theme = theme(
            links,
            """@component("menu", links = section.properties.links)""",
            mapOf("components/menu.html" to "@for(link in links) {[{{ link.label }}]}"),
            strict = true,
        )

        assertEquals("[Wysyłka][Zwroty]", theme.renderIn("pl"))
    }

    @Test
    fun `filters receive plain translated strings`() {
        val theme = theme(
            """{ "labels": [ { "${'$'}t": "footer.shipping" }, { "${'$'}t": "footer.returns" } ] }""",
            "{{ section.properties.labels | describe }}",
        ) {
            filter("describe") { value, _, _, _ ->
                (value as List<*>).joinToString(",") { "${it!!::class.simpleName}:$it" }
            }
        }

        assertEquals("String:Wysyłka,String:Zwroty", theme.renderIn("pl"))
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

    // --- invalid translation objects and reserved keys ----------------------------------------

    @Test
    fun `translation object with another key fails`() {
        val exception = blueprintError("""{ "title": { "${'$'}t": "store.title", "label": "x" } }""")

        assertEquals(
            "Translation object in property 'title' can only contain '\$t', but also has 'label' in memory:templates/home.json",
            exception.message,
        )
        assertEquals("memory:templates/home.json", exception.sourceName)
    }

    @Test
    fun `translation parameters are not supported yet`() {
        val exception = blueprintError("""{ "title": { "${'$'}t": "store.title", "params": { "count": 1 } } }""")

        assertEquals(
            "Translation object in property 'title' can only contain '\$t', but also has 'params' in memory:templates/home.json",
            exception.message,
        )
    }

    @Test
    fun `translation key with a segment starting with a dollar sign fails`() {
        assertEquals(
            "Translation key 'store.\$title' in property 'links[0]' is invalid: segments starting with '\$' are reserved " +
                "in memory:templates/home.json",
            blueprintError("""{ "links": [ { "${'$'}t": "store.${'$'}title" } ] }""").message,
        )
    }

    @Test
    fun `translation key that is not a string fails`() {
        assertEquals(
            "Translation key in property 'title' must be a string, but was a number in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}t": 5 } }""").message,
        )
        assertEquals(
            "Translation key in property 'title' must be a string, but was an object in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}t": { "key": "store.title" } } }""").message,
        )
        assertEquals(
            "Translation key in property 'title' must be a string, but was null in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}t": null } }""").message,
        )
    }

    @Test
    fun `empty translation key fails`() {
        assertEquals(
            "Translation key in property 'title' must not be empty in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}t": "" } }""").message,
        )
    }

    @Test
    fun `error inside arrays and objects names the path`() {
        assertEquals(
            "Translation object in property 'links[1].label' can only contain '\$t', but also has 'y' in memory:templates/home.json",
            blueprintError("""{ "links": [ { "url": "/a" }, { "label": { "${'$'}t": "footer.shipping", "y": 1 } } ] }""").message,
        )
        assertEquals(
            "Translation key in property 'menu.items[0]' must be a string, but was a boolean in memory:templates/home.json",
            blueprintError("""{ "menu": { "items": [ { "${'$'}t": true } ] } }""").message,
        )
    }

    @Test
    fun `keys starting with a dollar sign are reserved`() {
        assertEquals(
            "Key '\$label' in property 'links[0]' must not start with '\$', which is reserved for built-in keys such as '\$t' " +
                    "in memory:templates/home.json",
            blueprintError("""{ "links": [ { "${'$'}label": "x" } ] }""").message,
        )
        assertEquals(
            "Key '\$T' in property 'title' must not start with '\$', which is reserved for built-in keys such as '\$t' " +
                    "in memory:templates/home.json",
            blueprintError("""{ "title": { "${'$'}T": "store.title" } }""").message,
        )
    }

    @Test
    fun `property names starting with a dollar sign are reserved`() {
        assertEquals(
            "Property name '\$title' must not start with '\$', which is reserved for built-in keys such as '\$t' " +
                    "in memory:templates/home.json",
            blueprintError("""{ "${'$'}title": "x" }""").message,
        )
    }

    @Test
    fun `invalid block property and section group property name their files`() {
        val blockError = assertFailsWith<SiluetBlueprintException> {
            Siluet { defaultLocale = Locale.ENGLISH }.theme {
                assetLoader = InMemorySiluetAssetLoader(
                    locales + mapOf(
                        "templates/home.json" to """
                            { "layout": "main", "sections": { "hero": { "name": "hero",
                              "blocks": { "first": { "name": "item", "properties": { "label": { "${'$'}t": "" } } } } } } }
                        """.trimIndent(),
                        "layouts/main.html" to "@sections()",
                        "sections/hero.html" to "",
                    )
                )
            }.renderIn("pl")
        }
        assertEquals("Translation key in property 'label' must not be empty in memory:templates/home.json", blockError.message)

        val groupError = assertFailsWith<SiluetBlueprintException> {
            Siluet { defaultLocale = Locale.ENGLISH }.theme {
                assetLoader = InMemorySiluetAssetLoader(
                    locales + mapOf(
                        "templates/home.json" to """{ "layout": "main" }""",
                        "layouts/main.html" to """@sections("footer")""",
                        "sections/groups/footer.json" to
                            """{ "sections": { "links": { "name": "links", "properties": { "title": { "${'$'}t": "" } } } } }""",
                        "sections/links.html" to "",
                    )
                )
            }.renderIn("pl")
        }
        assertEquals("memory:sections/groups/footer.json", groupError.sourceName)
    }

    // --- missing translations inside arrays and objects ---------------------------------------

    private val linksWithTypo = """
        { "links": [
          { "url": "/shipping", "label": { "${'$'}t": "footer.shipping" } },
          { "url": "/returns", "label": { "${'$'}t": "footer.retruns" } }
        ] }
    """.trimIndent()

    @Test
    fun `missing nested translation names the path in strict mode`() {
        val theme = theme(linksWithTypo, "@for(link in section.properties.links) {[{{ link.label }}]}", strict = true)

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pl") }

        assertEquals(
            "Missing translation 'footer.retruns' for locale 'pl' (searched: pl, en) " +
                "in property 'links[1].label' of memory:templates/home.json at memory:sections/hero.html:1:33",
            exception.message,
        )
    }

    @Test
    fun `missing nested translation prints the key without strict mode`() {
        val theme = theme(linksWithTypo, "@for(link in section.properties.links) {[{{ link.label }}]}")

        assertEquals("[Wysyłka][footer.retruns]", theme.renderIn("pl"))
    }

    // --- translations with parameters ---------------------------------------------------------

    @Test
    fun `translation with escaped braces prints literal braces`() {
        val theme = theme("""{ "title": { "${'$'}t": "price" } }""", "{{ section.properties.title }}")

        assertEquals("Price: {net}", theme.renderIn("pl"))
    }

    @Test
    fun `translation with a parameter fails in strict mode with the property path`() {
        val theme = theme(
            """{ "links": [ { "label": { "${'$'}t": "greeting" } } ] }""",
            "@for(link in section.properties.links) {[{{ link.label }}]}",
            strict = true,
        )

        val exception = assertFailsWith<SiluetViewException> { theme.renderIn("pl") }

        assertEquals(
            "Missing parameter 'name' for translation 'greeting' in locale 'en' " +
                "in property 'links[0].label' of memory:templates/home.json at memory:sections/hero.html:1:33",
            exception.message,
        )
    }

    @Test
    fun `translation with a parameter prints the placeholder without strict mode`() {
        val theme = theme("""{ "title": { "${'$'}t": "greeting" } }""", "{{ section.properties.title }}")

        assertEquals("Hello {name}!", theme.renderIn("pl"))
    }
}
