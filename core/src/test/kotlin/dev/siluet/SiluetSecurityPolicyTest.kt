package dev.siluet

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.security.annotation.SiluetIgnore
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@SiluetModel
class SecuredOrder(val number: String, val customer: Any?, val lines: List<Any> = emptyList()) {
    @SiluetIgnore
    val internalNote: String = "internal"
}

@SiluetModel
class SecuredLine(val title: String)

class UnsecuredLine(val title: String)

class UnsecuredCustomer(val name: String)

/** Stands for a type from another library that cannot be annotated. */
class LibraryPrice(val cents: Long)

object LibraryPricePlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.security { allow(LibraryPrice::class) }
    }
}

/**
 * The annotation-based security policy end to end: the rules every engine applies, `allow(...)` in the engine
 * configuration and in plugins, and how forbidden reads are reported.
 */
class SiluetSecurityPolicyTest {

    private fun theme(layout: String, configure: SiluetConfig.() -> Unit = {}): SiluetTheme =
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

    // --- default policy --------------------------------------------------------------------------

    @Test
    fun `annotated model is readable by default`() {
        val order = SecuredOrder("A-1", customer = null)

        assertEquals("A-1", theme("{{ order.number }}").render("home", mapOf("order" to order)))
    }

    @Test
    fun `unannotated model is forbidden by default`() {
        val order = SecuredOrder("A-1", customer = UnsecuredCustomer("John"))

        val exception = assertFailsWith<SiluetSecurityException> {
            theme("{{ order.customer.name }}").render("home", mapOf("order" to order))
        }

        assertTrue(exception.message.orEmpty().contains(UnsecuredCustomer::class.java.name), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `unannotated root model is forbidden`() {
        assertFailsWith<SiluetSecurityException> {
            theme("{{ name }}").render("home", UnsecuredCustomer("John"))
        }
    }

    @Test
    fun `render without a model has no variables instead of failing`() {
        assertEquals("[]", theme("[{{ greeting }}]").render("home"))
    }

    @Test
    fun `render without a model in strict mode reports an undefined variable`() {
        val exception = assertFailsWith<SiluetViewException> {
            theme("{{ greeting }}") { strictMode = true }.render("home")
        }

        assertTrue(exception.message.orEmpty().startsWith("Undefined variable 'greeting'"), "Unexpected message: ${exception.message}")
    }

    // --- reporting -------------------------------------------------------------------------------

    @Test
    fun `security exception belongs to the Siluet exception hierarchy`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            theme("{{ customer.name }}").render("home", mapOf("customer" to UnsecuredCustomer("John")))
        }

        assertIs<SiluetException>(exception)
    }

    @Test
    fun `security exception points at the property in the view`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            theme("<main>\n  <p>{{ customer.name }}</p>\n</main>")
                .render("home", mapOf("customer" to UnsecuredCustomer("John")))
        }

        val location = assertNotNull(exception.sourceLocation)
        assertEquals("memory:layouts/main.html", location.filePath)
        assertEquals(2 to 18, location.line to location.column)
        assertTrue(exception.message.orEmpty().endsWith(" at memory:layouts/main.html:2:18"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `security exception on a root variable points at the variable`() {
        val exception = assertFailsWith<SiluetSecurityException> {
            theme("<p>\n {{ name }}</p>").render("home", UnsecuredCustomer("John"))
        }

        val location = assertNotNull(exception.sourceLocation)
        assertEquals(2 to 5, location.line to location.column)
    }

    // --- @SiluetIgnore ---------------------------------------------------------------------------

    @Test
    fun `ignored property renders as missing`() {
        val order = SecuredOrder("A-1", customer = null)

        assertEquals("[]", theme("[{{ order.internalNote }}]").render("home", mapOf("order" to order)))
    }

    @Test
    fun `ignored property is undefined in strict mode`() {
        val order = SecuredOrder("A-1", customer = null)

        val exception = assertFailsWith<SiluetViewException> {
            theme("{{ order.internalNote }}") { strictMode = true }.render("home", mapOf("order" to order))
        }

        assertTrue(exception.message.orEmpty().startsWith("Undefined property 'internalNote'"), "Unexpected message: ${exception.message}")
    }

    // --- loops -----------------------------------------------------------------------------------

    @Test
    fun `loop over annotated elements reads their properties`() {
        val order = SecuredOrder("A-1", customer = null, lines = listOf(SecuredLine("Mug"), SecuredLine("Cup")))

        val rendered = theme("@for(line in order.lines) {[{{ line.title }}]} {{ order.lines.size }}")
            .render("home", mapOf("order" to order))

        assertEquals("[Mug][Cup] 2", rendered)
    }

    @Test
    fun `loop over unannotated elements fails when a property is read`() {
        val order = SecuredOrder("A-1", customer = null, lines = listOf(UnsecuredLine("Mug")))

        assertFailsWith<SiluetSecurityException> {
            theme("@for(line in order.lines) { {{ line.title }} }").render("home", mapOf("order" to order))
        }
    }

    // --- allow(...) ------------------------------------------------------------------------------

    @Test
    fun `type allowed in the engine configuration is readable`() {
        val rendered = theme("{{ price.cents }}") { security { allow(LibraryPrice::class) } }
            .render("home", mapOf("price" to LibraryPrice(500)))

        assertEquals("500", rendered)
    }

    @Test
    fun `type allowed by a plugin is readable`() {
        val rendered = theme("{{ price.cents }}") { install(LibraryPricePlugin) }
            .render("home", mapOf("price" to LibraryPrice(500)))

        assertEquals("500", rendered)
    }

    @Test
    fun `allowing a type twice is fine`() {
        val rendered = theme("{{ price.cents }}") {
            security { allow(LibraryPrice::class) }
            install(LibraryPricePlugin)
        }.render("home", mapOf("price" to LibraryPrice(500)))

        assertEquals("500", rendered)
    }

    @Test
    fun `type is allowed only in the engine that allows it`() {
        theme("{{ price.cents }}") { security { allow(LibraryPrice::class) } }

        assertFailsWith<SiluetSecurityException> {
            theme("{{ price.cents }}").render("home", mapOf("price" to LibraryPrice(500)))
        }
    }

    @Test
    fun `security can be configured several times`() {
        val rendered = theme("{{ price.cents }} {{ customer.name }}") {
            security { allow(LibraryPrice::class) }
            security { allow(UnsecuredCustomer::class) }
        }.render("home", mapOf("price" to LibraryPrice(500), "customer" to UnsecuredCustomer("John")))

        assertEquals("500 John", rendered)
    }

    // --- filters ---------------------------------------------------------------------------------

    @Test
    fun `unannotated value reaches a filter through an adapter while its properties stay forbidden`() {
        val configure: SiluetConfig.() -> Unit = {
            filter<Long>("cents") { apply { value, _ -> "$value cents" } }
            adapter<LibraryPrice, Long> { it.cents }
        }

        assertEquals("500 cents", theme("{{ price | cents }}", configure).render("home", mapOf("price" to LibraryPrice(500))))
        assertFailsWith<SiluetSecurityException> {
            theme("{{ price.cents }}", configure).render("home", mapOf("price" to LibraryPrice(500)))
        }
    }
}
