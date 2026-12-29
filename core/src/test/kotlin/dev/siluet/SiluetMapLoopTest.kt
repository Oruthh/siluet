package dev.siluet

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.exception.SiluetViewException
import dev.siluet.security.annotation.SiluetModel
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Collections
import java.util.Locale
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * `@for` iterates a map over its entries, so templates can read `key` and `value` of an entry without any
 * configuration, whatever map the application passes. The key and the value themselves stay under the security policy.
 */
class SiluetMapLoopTest {

    @SiluetModel
    data class Brand(val name: String)

    class Supplier(val name: String)

    private fun render(view: String, vararg model: Pair<String, Any?>, strict: Boolean = false): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to view)
            )
        }.render("home", mapOf(*model))

    @Test
    fun `key and value of an entry are readable for every kind of map`() {
        listOf(
            linkedMapOf("size" to "L"),
            hashMapOf("size" to "L"),
            TreeMap(mapOf("size" to "L")),
            ConcurrentHashMap(mapOf("size" to "L")),
            mapOf("size" to "L"),
            java.util.Map.of("size", "L"),
            Collections.unmodifiableMap(linkedMapOf("size" to "L")),
        ).forEach { map ->
            assertEquals(
                "size=L;",
                render("@for(entry in attributes) { {{ entry.key }}={{ entry.value }}; }", "attributes" to map).trim(),
                "Map: ${map.javaClass.name}",
            )
        }
    }

    @Test
    fun `entries keep the order of the map`() {
        assertEquals(
            "[b=1][a=2]",
            render("@for(e in m) { [{{ e.key }}={{ e.value }}] }", "m" to linkedMapOf("b" to 1, "a" to 2)).replace(" ", ""),
        )
    }

    @Test
    fun `value of an entry stays under the security policy`() {
        assertEquals("Lumo", render("@for(e in m) { {{ e.value.name }} }", "m" to mapOf("x" to Brand("Lumo"))).trim())

        val exception = assertFailsWith<SiluetSecurityException> {
            render("@for(e in m) { {{ e.value.name }} }", "m" to mapOf("x" to Supplier("Secret")))
        }
        assertTrue(exception.message.orEmpty().contains("Supplier"), "Unexpected message: ${exception.message}")
    }

    @Test
    fun `entry itself is not printable`() {
        assertFailsWith<SiluetSecurityException> { render("@for(e in m) { {{ e }} }", "m" to mapOf("a" to 1)) }
    }

    @Test
    fun `unknown property of an entry is missing`() {
        assertEquals("[]", render("@for(e in m) { [{{ e.vlaue }}] }", "m" to mapOf("a" to 1)).trim())

        val exception = assertFailsWith<SiluetViewException> {
            render("@for(e in m) { [{{ e.vlaue }}] }", "m" to mapOf("a" to 1), strict = true)
        }
        assertTrue(exception.message.orEmpty().contains("Undefined property 'vlaue'"), "Unexpected message: ${exception.message}")
    }
}
