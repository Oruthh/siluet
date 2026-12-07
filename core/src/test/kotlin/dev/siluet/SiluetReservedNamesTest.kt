package dev.siluet

import dev.siluet.plugin.SiluetPlugin
import dev.siluet.directive.SiluetDirective
import dev.siluet.support.directive
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.support.PassThroughFilter
import dev.siluet.theme.SiluetTheme
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Names of built-in filters and directives are reserved. Registering a filter or a directive
 * under such a name fails when the engine is built, instead of being silently ignored.
 */
class SiluetReservedNamesTest {

    private val builtInFilters = listOf("rawHTML", "default", "lowercase", "uppercase", "capitalize", "truncate", "t", "date", "number", "percent")
    private val builtInDirectives = listOf("if", "else", "for", "component", "sections", "paginate", "schema")

    private val noop: SiluetDirective = directive { apply { _, _, _ -> } }

    private fun build(configure: SiluetConfig.() -> Unit): SiluetTheme = Siluet {
        defaultLocale = Locale.ENGLISH
        configure()
    }.theme {
        assetLoader = InMemorySiluetAssetLoader(emptyMap())
    }

    // --- filters ----------------------------------------------------------------------------------

    @Test
    fun `every built-in filter name is rejected`() {
        builtInFilters.forEach { name ->
            val exception = assertFailsWith<IllegalArgumentException>("No error for filter '$name'") {
                build { filter<Any?>(name) { apply { value, _ -> value } } }
            }

            assertEquals("Filter '$name' is built in and cannot be replaced.", exception.message)
        }
    }

    @Test
    fun `built-in filter name is rejected when the filter is registered as an instance`() {
        val exception = assertFailsWith<IllegalArgumentException> {
            build { filter("date", PassThroughFilter()) }
        }

        assertEquals("Filter 'date' is built in and cannot be replaced.", exception.message)
    }

    // --- directives -------------------------------------------------------------------------------

    @Test
    fun `every built-in directive name is rejected`() {
        builtInDirectives.forEach { name ->
            val exception = assertFailsWith<IllegalArgumentException>("No error for directive '$name'") {
                build { directive(name, noop) }
            }

            assertEquals("Directive '$name' is built in and cannot be replaced.", exception.message)
        }
    }

    // --- plugins ----------------------------------------------------------------------------------

    @Test
    fun `plugin registering a built-in filter name is rejected`() {
        val plugin = object : SiluetPlugin<Unit> {
            override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
                builder.filter<Any?>("truncate") { apply { value, _ -> value } }
            }
        }

        val exception = assertFailsWith<IllegalArgumentException> {
            build { install(plugin) }
        }

        assertEquals("Filter 'truncate' is built in and cannot be replaced.", exception.message)
    }

    @Test
    fun `plugin registering a built-in directive name is rejected`() {
        val plugin = object : SiluetPlugin<Unit> {
            override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
                builder.directive("component", noop)
            }
        }

        val exception = assertFailsWith<IllegalArgumentException> {
            build { install(plugin) }
        }

        assertEquals("Directive 'component' is built in and cannot be replaced.", exception.message)
    }

    // --- guards -----------------------------------------------------------------------------------

    @Test
    fun `guard - custom filter and directive names are accepted`() {
        build {
            filter<Any?>("money") { apply { value, _ -> value } }
            directive("alert", noop)
        }
    }

    @Test
    fun `guard - names are case-sensitive`() {
        build {
            filter<Any?>("Date") { apply { value, _ -> value } }
            filter<Any?>("UPPERCASE") { apply { value, _ -> value } }
            directive("If", noop)
        }
    }

    @Test
    fun `guard - a filter and a directive may share a custom name`() {
        build {
            filter<Any?>("alert") { apply { value, _ -> value } }
            directive("alert", noop)
        }
    }
}
