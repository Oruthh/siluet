package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.security.annotation.SiluetIgnore
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import dev.siluet.theme.SiluetThemeConfig
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@SiluetModel
class GlobalsAppInfo(val version: String)

@SiluetModel
class GlobalsShop(val name: String, @SiluetIgnore val apiKey: String = "secret")

@SiluetModel
class GlobalsUser(val firstName: String)

class GlobalsForeignSettings(val cdnUrl: String)

class GlobalsUnreadable(val token: String)

private object GlobalsCurrencyPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.global("currency", "PLN")
    }
}

/**
 * Global objects registered by the application are read like built-in ones, as `$name`, in layouts, sections and
 * components (also isolated ones), without being passed and without colliding with model keys. They are registered on
 * three levels: the engine (`Siluet { global(...) }`, also from plugins), the theme (`siluet.theme { global(...) }`)
 * and the render (`theme.render(...) { global(...) }`). The render level overrides the theme level, which overrides the
 * engine level.
 *
 * A value can be given directly or computed lazily from the render context: a lazy value is computed at most once per
 * render and only when a template reads it. `null` is a valid value: it prints nothing and is falsy. Values are read
 * with the same security policy as the model.
 */
class SiluetGlobalObjectsTest {

    private val defaultAssets = mapOf(
        "templates/home.json" to """{ "layout": "main" }""",
        "templates/sectioned.json" to """{ "layout": "sections", "sections": { "hero": { "name": "hero" } } }""",
        "layouts/sections.html" to "@sections()",
    )

    private fun theme(
        layout: String,
        components: Map<String, String> = emptyMap(),
        sections: Map<String, String> = emptyMap(),
        strict: Boolean = false,
        themeConfig: SiluetThemeConfig.() -> Unit = {},
        engine: SiluetConfig.() -> Unit = {},
    ): SiluetTheme = Siluet {
        defaultLocale = Locale.ENGLISH
        strictMode = strict
        engine()
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(
            defaultAssets + mapOf("layouts/main.html" to layout) +
                components.mapKeys { "components/${it.key}.html" } +
                sections.mapKeys { "sections/${it.key}.html" }
        )
        themeConfig()
    }

    // --- levels ----------------------------------------------------------------------------------

    @Test
    fun `engine global object is readable in a layout`() {
        val theme = theme("<p>{{ \$app.version }}</p>", engine = { global("app", GlobalsAppInfo("1.4.0")) })

        assertEquals("<p>1.4.0</p>", theme.render("home"))
    }

    @Test
    fun `theme global object is readable in a layout`() {
        val theme = theme("<p>{{ \$shop.name }}</p>", themeConfig = { global("shop", GlobalsShop("Moto")) })

        assertEquals("<p>Moto</p>", theme.render("home"))
    }

    @Test
    fun `render global object is readable in a layout`() {
        val theme = theme("<p>{{ \$user.firstName }}</p>")

        assertEquals("<p>Ann</p>", theme.render("home") { global("user", GlobalsUser("Ann")) })
    }

    @Test
    fun `global objects of all levels are readable together`() {
        val theme = theme(
            "{{ \$app.version }}|{{ \$shop.name }}|{{ \$user.firstName }}",
            themeConfig = { global("shop", GlobalsShop("Moto")) },
            engine = { global("app", GlobalsAppInfo("1.4.0")) },
        )

        assertEquals("1.4.0|Moto|Ann", theme.render("home") { global("user", GlobalsUser("Ann")) })
    }

    @Test
    fun `global object registered by a plugin is readable`() {
        val theme = theme("{{ \$currency }}", engine = { install(GlobalsCurrencyPlugin) })

        assertEquals("PLN", theme.render("home"))
    }

    // --- where they are visible ------------------------------------------------------------------

    @Test
    fun `global object is readable in an isolated component without being passed`() {
        val theme = theme(
            """@component("header")""",
            components = mapOf("header" to "<header>{{ \$shop.name }}</header>"),
            themeConfig = { global("shop", GlobalsShop("Moto")) },
        )

        assertEquals("<header>Moto</header>", theme.render("home"))
    }

    @Test
    fun `global object is readable in a nested component`() {
        val theme = theme(
            """@component("outer")""",
            components = mapOf(
                "outer" to """<div>@component("inner")</div>""",
                "inner" to "<i>{{ \$user.firstName }}</i>",
            ),
        )

        assertEquals("<div><i>Ann</i></div>", theme.render("home") { global("user", GlobalsUser("Ann")) })
    }

    @Test
    fun `global object is readable in a section`() {
        val theme = theme(
            "",
            sections = mapOf("hero" to "<h1>{{ \$shop.name }}</h1>"),
            themeConfig = { global("shop", GlobalsShop("Moto")) },
        )

        assertEquals("<h1>Moto</h1>", theme.render("sectioned").trim())
    }

    @Test
    fun `global object does not collide with a model key of the same name`() {
        val theme = theme("{{ shop }}|{{ \$shop.name }}", themeConfig = { global("shop", GlobalsShop("Moto")) })

        assertEquals("model|Moto", theme.render("home", mapOf("shop" to "model")))
    }

    @Test
    fun `built-in global objects stay readable next to registered ones`() {
        val theme = theme("{{ \$localization.locale.tag }}|{{ \$shop.name }}", themeConfig = { global("shop", GlobalsShop("Moto")) })

        assertEquals("en|Moto", theme.render("home"))
    }

    @Test
    fun `global object can be used in expressions, loops and filters`() {
        val theme = theme(
            """@if(${'$'}flags.sale) {SALE }@for(c in ${'$'}categories) {<i>{{ c }}</i>}{{ ${'$'}shop.name | uppercase }}""",
            themeConfig = {
                global("shop", GlobalsShop("Moto"))
                global("categories", listOf("bikes", "parts"))
                global("flags", mapOf("sale" to true))
            },
        )

        assertEquals("SALE <i>bikes</i><i>parts</i>MOTO", theme.render("home"))
    }

    @Test
    fun `global object with a name in another script is readable`() {
        val theme = theme("{{ \$sklep }}{{ \$zażółć }}", themeConfig = {
            global("sklep", "Moto")
            global("zażółć", "!")
        })

        assertEquals("Moto!", theme.render("home"))
    }

    // --- precedence ------------------------------------------------------------------------------

    @Test
    fun `theme level overrides the engine level`() {
        val theme = theme(
            "{{ \$banner }}",
            themeConfig = { global("banner", "theme") },
            engine = { global("banner", "engine") },
        )

        assertEquals("theme", theme.render("home"))
    }

    @Test
    fun `render level overrides the theme and engine levels`() {
        val theme = theme(
            "{{ \$banner }}",
            themeConfig = { global("banner", "theme") },
            engine = { global("banner", "engine") },
        )

        assertEquals("render", theme.render("home") { global("banner", "render") })
    }

    @Test
    fun `render level overrides a global object registered by a plugin`() {
        val theme = theme("{{ \$currency }}", engine = { install(GlobalsCurrencyPlugin) })

        assertEquals("EUR", theme.render("home") { global("currency", "EUR") })
    }

    @Test
    fun `render level null overrides a value of the theme level`() {
        val theme = theme("@if(\$user) {in} @else {out}", themeConfig = { global("user", GlobalsUser("Ann")) })

        assertEquals("out", theme.render("home") { global("user", null) }.trim())
    }

    @Test
    fun `render level of one render does not leak into the next one`() {
        val theme = theme("{{ \$banner }}", themeConfig = { global("banner", "theme") })

        assertEquals("render", theme.render("home") { global("banner", "render") })
        assertEquals("theme", theme.render("home"))
    }

    @Test
    fun `theme global objects are not visible in another theme of the same engine`() {
        val siluet = Siluet { defaultLocale = Locale.ENGLISH }
        val assets = defaultAssets + mapOf("layouts/main.html" to "[{{ \$shop.name }}]")
        val first = siluet.theme {
            assetLoader = InMemorySiluetAssetLoader(assets)
            global("shop", GlobalsShop("First"))
        }
        val second = siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets) }

        assertEquals("[First]", first.render("home"))
        assertEquals("[]", second.render("home"))
    }

    // --- null --------------------------------------------------------------------------------------

    @Test
    fun `null global object prints nothing and is falsy`() {
        val theme = theme("[{{ \$user }}]@if(\$user) {in} @else {out}")

        assertEquals("[]out", theme.render("home") { global("user", null) }.replace(" ", ""))
    }

    @Test
    fun `null global object is not an undefined global object in strict mode`() {
        val theme = theme("@if(\$user) {in} @else {out}", strict = true)

        assertEquals("out", theme.render("home") { global("user", null) }.trim())
    }

    @Test
    fun `unregistered global object fails in strict mode`() {
        val theme = theme("{{ \$user }}", strict = true)

        val exception = assertFailsWith<SiluetViewException> { theme.render("home") }
        assertTrue(exception.message.orEmpty().startsWith("Undefined global object '\$user'"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `unregistered global object prints nothing outside strict mode`() {
        assertEquals("[]", theme("[{{ \$user }}]").render("home"))
    }

    // --- lazy values -------------------------------------------------------------------------------

    @Test
    fun `lazy global object receives the render context`() {
        val theme = theme("{{ \$language }}", engine = { global("language") { context -> context.locale.language } })

        assertEquals("pl", theme.render("home") { locale = Locale.of("pl") })
    }

    @Test
    fun `lazy global object is not computed when no template reads it`() {
        val calls = AtomicInteger()
        val theme = theme("<p>static</p>", engine = { global("expensive") { calls.incrementAndGet() } })

        theme.render("home")

        assertEquals(0, calls.get())
    }

    @Test
    fun `lazy global object is computed once per render however often it is read`() {
        val calls = AtomicInteger()
        val theme = theme(
            """{{ ${'$'}counter }}{{ ${'$'}counter }}@component("again")""",
            components = mapOf("again" to "{{ \$counter }}"),
            engine = { global("counter") { calls.incrementAndGet() } },
        )

        assertEquals("111", theme.render("home"))
        assertEquals(1, calls.get())
    }

    @Test
    fun `lazy global object is computed again in the next render`() {
        val calls = AtomicInteger()
        val theme = theme("{{ \$counter }}", engine = { global("counter") { calls.incrementAndGet() } })

        assertEquals("1", theme.render("home"))
        assertEquals("2", theme.render("home"))
    }

    @Test
    fun `lazy global object can be registered on the theme and render levels`() {
        val theme = theme("{{ \$a }}|{{ \$b }}", themeConfig = { global("a") { context -> context.locale.language } })

        assertEquals("de|DE", theme.render("home") {
            locale = Locale.GERMAN
            global("b") { context -> context.locale.language.uppercase() }
        })
    }

    @Test
    fun `lazy global object overridden on a higher level is never computed`() {
        val calls = AtomicInteger()
        val theme = theme("{{ \$banner }}", engine = { global("banner") { calls.incrementAndGet(); "engine" } })

        assertEquals("render", theme.render("home") { global("banner", "render") })
        assertEquals(0, calls.get())
    }

    @Test
    fun `lazy global object may be null`() {
        val theme = theme("@if(\$user) {in} @else {out}", engine = { global("user") { null } })

        assertEquals("out", theme.render("home").trim())
    }

    @Test
    fun `failing lazy global object fails the render where it is read`() {
        val layout = "<p>\n  {{ \$rates.eur }}</p>"
        val theme = theme(layout, engine = { global("rates") { error("rates service down") } })

        val exception = assertFailsWith<SiluetViewException> { theme.render("home") }

        assertEquals("Global object '\$rates' failed: rates service down at memory:layouts/main.html:2:6", exception.message)
    }

    @Test
    fun `failing lazy global object without a message names the exception`() {
        val theme = theme("{{ \$rates }}", engine = { global("rates") { throw IllegalStateException() } })

        val exception = assertFailsWith<SiluetViewException> { theme.render("home") }

        assertEquals("Global object '\$rates' failed: IllegalStateException at memory:layouts/main.html:1:4", exception.message)
    }

    // --- security ----------------------------------------------------------------------------------

    @Test
    fun `ignored property of a global object is not readable`() {
        val theme = theme("[{{ \$shop.apiKey }}]", themeConfig = { global("shop", GlobalsShop("Moto")) })

        assertEquals("[]", theme.render("home"))
    }

    @Test
    fun `foreign class allowed in the security config can be a global object`() {
        val theme = theme(
            "{{ \$settings.cdnUrl }}",
            engine = {
                global("settings", GlobalsForeignSettings("https://cdn.example.com"))
                security { allow(GlobalsForeignSettings::class) }
            },
        )

        assertEquals("https://cdn.example.com", theme.render("home"))
    }

    @Test
    fun `plain values, lists and maps can be global objects`() {
        val theme = theme(
            "{{ \$cdn }}|{{ \$limit }}|{{ \$tags.size }}|{{ \$links.home }}",
            engine = {
                global("cdn", "https://cdn.example.com")
                global("limit", 10)
                global("tags", listOf("a", "b"))
                global("links", mapOf("home" to "/"))
            },
        )

        assertEquals("https://cdn.example.com|10|2|/", theme.render("home"))
    }

    @Test
    fun `property of an unreadable lazy global object fails the render`() {
        val theme = theme("{{ \$secret.token }}", engine = { global("secret") { GlobalsUnreadable("t0k3n") } })

        assertFailsWith<SiluetSecurityException> { theme.render("home") }
    }
}
