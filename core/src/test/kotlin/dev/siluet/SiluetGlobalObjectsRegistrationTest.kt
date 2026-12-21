package dev.siluet

import dev.siluet.plugin.SiluetPlugin
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private object GlobalsShopPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.global("currency", "PLN")
    }
}

private object GlobalsOtherCurrencyPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.global("currency", "EUR")
    }
}

/**
 * Registering global objects fails with an [IllegalArgumentException] for a name that is not an identifier (a letter,
 * then letters, digits or `_`), a built-in name, the same name twice on one level (plugin clashes name the plugin), and
 * a value whose class can't be read in templates: neither a plain value, a collection, a map or an array, nor a class
 * annotated with `@SiluetModel` or allowed with `allow(...)`. Engine values are checked when the engine is built, theme
 * values when the theme is created and render values when the render starts.
 */
class SiluetGlobalObjectsRegistrationTest {

    private val assets = mapOf(
        "templates/home.json" to """{ "layout": "main" }""",
        "layouts/main.html" to "<p>ok</p>",
    )

    private fun engine(configure: SiluetConfig.() -> Unit) = Siluet {
        defaultLocale = Locale.ENGLISH
        configure()
    }

    private fun failure(block: () -> Unit): String =
        assertFailsWith<IllegalArgumentException> { block() }.message!!

    private fun assertUnreadable(message: String, name: String) {
        listOf("Global object '$name'", GlobalsUnreadable::class.java.name, "is not readable in templates", "@SiluetModel", "allow(")
            .forEach { assertTrue(message.contains(it), "'$it' is missing in: $message") }
    }

    // --- names -------------------------------------------------------------------------------------

    @Test
    fun `invalid names fail when they are registered`() {
        listOf("", "1shop", "my-shop", "\$shop", "shop.name", "_shop", "my shop").forEach { name ->
            assertEquals(
                "Invalid global object name '$name': use a letter followed by letters, digits or '_'.",
                failure { engine { global(name, "x") } },
                "Name: '$name'"
            )
        }
    }

    @Test
    fun `invalid name fails on the theme and render levels too`() {
        val siluet = engine {}

        assertEquals(
            "Invalid global object name '1shop': use a letter followed by letters, digits or '_'.",
            failure { siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets); global("1shop", "x") } }
        )

        val theme = siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets) }
        assertEquals(
            "Invalid global object name 'my-user': use a letter followed by letters, digits or '_'.",
            failure { theme.render("home") { global("my-user", "x") } }
        )
    }

    @Test
    fun `invalid name of a lazy global object fails too`() {
        assertEquals(
            "Invalid global object name '1shop': use a letter followed by letters, digits or '_'.",
            failure { engine { global("1shop") { "x" } } }
        )
    }

    // --- built-in names ----------------------------------------------------------------------------

    @Test
    fun `built-in name is reserved on every level`() {
        val message = "Global object 'localization' is built in and cannot be replaced."
        val siluet = engine {}
        val theme = siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets) }

        assertEquals(message, failure { engine { global("localization", "x") } })
        assertEquals(message, failure { engine { global("localization") { "x" } } })
        assertEquals(message, failure { siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets); global("localization", "x") } })
        assertEquals(message, failure { theme.render("home") { global("localization", "x") } })
    }

    @Test
    fun `built-in name is reserved for plugins`() {
        val plugin = object : SiluetPlugin<Unit> {
            override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
                builder.global("localization", "x")
            }
        }

        assertEquals("Global object 'localization' is built in and cannot be replaced.", failure { engine { install(plugin) } })
    }

    // --- duplicates --------------------------------------------------------------------------------

    @Test
    fun `same name twice on the engine level fails`() {
        assertEquals(
            "Global object 'shop' is already registered by the application.",
            failure { engine { global("shop", "a"); global("shop") { "b" } } }
        )
    }

    @Test
    fun `application name clashing with a plugin names the plugin`() {
        assertEquals(
            "Global object 'currency' is already registered by GlobalsShopPlugin.",
            failure { engine { install(GlobalsShopPlugin); global("currency", "EUR") } }
        )
    }

    @Test
    fun `two plugins with the same name name the first plugin`() {
        assertEquals(
            "Global object 'currency' is already registered by GlobalsShopPlugin.",
            failure { engine { install(GlobalsShopPlugin); install(GlobalsOtherCurrencyPlugin) } }
        )
    }

    @Test
    fun `plugin clashing with the application names the application`() {
        assertEquals(
            "Global object 'currency' is already registered by the application.",
            failure { engine { global("currency", "EUR"); install(GlobalsShopPlugin) } }
        )
    }

    @Test
    fun `same name twice on the theme level fails`() {
        val siluet = engine {}

        assertEquals(
            "Global object 'shop' is already registered in this theme.",
            failure {
                siluet.theme {
                    assetLoader = InMemorySiluetAssetLoader(assets)
                    global("shop", "a")
                    global("shop", "b")
                }
            }
        )
    }

    @Test
    fun `same name twice on the render level fails`() {
        val theme = engine {}.theme { assetLoader = InMemorySiluetAssetLoader(assets) }

        assertEquals(
            "Global object 'user' is already registered in this render.",
            failure { theme.render("home") { global("user", null); global("user") { "b" } } }
        )
    }

    // --- readable values ---------------------------------------------------------------------------

    @Test
    fun `unreadable engine value fails when the engine is built`() {
        assertUnreadable(failure { engine { global("secret", GlobalsUnreadable("t0k3n")) } }, "secret")
    }

    @Test
    fun `unreadable theme value fails when the theme is created`() {
        val siluet = engine {}

        assertUnreadable(
            failure { siluet.theme { assetLoader = InMemorySiluetAssetLoader(assets); global("secret", GlobalsUnreadable("t0k3n")) } },
            "secret"
        )
    }

    @Test
    fun `unreadable render value fails before anything is rendered`() {
        val theme = engine {}.theme { assetLoader = InMemorySiluetAssetLoader(assets) }

        assertUnreadable(failure { theme.render("home") { global("secret", GlobalsUnreadable("t0k3n")) } }, "secret")
    }

    @Test
    fun `unreadable value fails even when no template reads it`() {
        assertUnreadable(failure { engine { global("unused", GlobalsUnreadable("t0k3n")) } }, "unused")
    }

    @Test
    fun `value allowed after the global object was registered is readable`() {
        engine {
            global("settings", GlobalsForeignSettings("https://cdn.example.com"))
            security { allow(GlobalsForeignSettings::class) }
        }
    }

    @Test
    fun `annotated, plain, collection, map, array and null values are accepted`() {
        engine {
            global("shop", GlobalsShop("Moto"))
            global("name", "Moto")
            global("limit", 10)
            global("open", true)
            global("tags", listOf("a"))
            global("ids", setOf(1))
            global("links", mapOf("home" to "/"))
            global("sizes", arrayOf("S", "M"))
            global("user", null)
        }
    }

    @Test
    fun `lazy value is not checked when it is registered`() {
        engine { global("secret") { GlobalsUnreadable("t0k3n") } }
    }
}
