package dev.siluet

import dev.siluet.directive.Directive
import dev.siluet.exception.SiluetViewException
import dev.siluet.render.attribute.RenderAttributeKey
import dev.siluet.support.InMemorySiluetAssetLoader
import dev.siluet.theme.SiluetTheme
import dev.siluet.theme.SiluetThemeConfig
import org.junit.jupiter.api.Test
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Render attributes carry per-theme and per-render settings for filters, directives and plugins, e.g. a tenant's
 * default currency, without putting them into the template model. Keys are typed and compared by instance, values
 * are read through `RenderContext.attributes` in the order render → theme → `null`, and templates cannot read them.
 */
class SiluetRenderAttributesTest {

    private object TestAttributes {
        val Greeting = RenderAttributeKey<String>("greeting")
        val Discount = RenderAttributeKey<Int>("discount")
    }

    /** Prints the [TestAttributes.Greeting] attribute, or `-` when it is not set. */
    private val greetingFilter: SiluetConfig.() -> Unit = {
        filter<Any?>("greeting") { apply { _, ctx -> ctx.attributes[TestAttributes.Greeting] ?: "-" } }
    }

    private fun theme(
        layout: String,
        assets: Map<String, String> = emptyMap(),
        strict: Boolean = false,
        configure: SiluetConfig.() -> Unit = greetingFilter,
        themeAttributes: SiluetThemeConfig.() -> Unit = {},
    ): SiluetTheme =
        Siluet {
            defaultLocale = Locale.ENGLISH
            strictMode = strict
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main", "sections": { "hero": { "name": "hero" } } }""",
                    "layouts/main.html" to layout,
                ) + assets
            )
            themeAttributes()
        }

    // --- reading attributes in filters and directives -----------------------------------------

    @Test
    fun `filter reads a render-level attribute`() {
        val theme = theme("{{ null | greeting }}")

        val html = theme.render("home") {
            attributes { this[TestAttributes.Greeting] = "Hello" }
        }

        assertEquals("Hello", html)
    }

    @Test
    fun `custom directive reads a render-level attribute`() {
        val theme = theme(
            "@greet()",
            configure = {
                directive("greet", Directive { _, _, _, ctx, out ->
                    out.append(ctx.attributes[TestAttributes.Greeting] ?: "-")
                })
            },
        )

        val html = theme.render("home") {
            attributes { this[TestAttributes.Greeting] = "Hi" }
        }

        assertEquals("Hi", html)
    }

    @Test
    fun `filter reads a theme-level attribute`() {
        val theme = theme("{{ null | greeting }}", themeAttributes = {
            attributes { this[TestAttributes.Greeting] = "Dzień dobry" }
        })

        assertEquals("Dzień dobry", theme.render("home"))
    }

    @Test
    fun `attribute set nowhere reads as null`() {
        val theme = theme("{{ null | greeting }}")

        assertEquals("-", theme.render("home"))
    }

    @Test
    fun `attribute value keeps its type`() {
        val theme = theme(
            "{{ 100 | discounted }}",
            configure = {
                filter<Any?>("discounted") { apply { value, ctx ->
                    val discount: Int = ctx.attributes[TestAttributes.Discount] ?: 0
                    (value as Int) - discount
                } }
            },
        )

        val html = theme.render("home") {
            attributes { this[TestAttributes.Discount] = 15 }
        }

        assertEquals("85", html)
    }

    // --- contains ----------------------------------------------------------------------------

    @Test
    fun `contains is true for a key set at either level and false for a key set nowhere`() {
        val seen = ConcurrentLinkedQueue<String>()
        val theme = theme(
            "{{ null | probe }}",
            configure = {
                filter<Any?>("probe") { apply { _, ctx ->
                    seen += "greeting=${ctx.attributes.contains(TestAttributes.Greeting)}"
                    seen += "discount=${ctx.attributes.contains(TestAttributes.Discount)}"
                    ""
                } }
            },
            themeAttributes = { attributes { this[TestAttributes.Greeting] = "theme" } },
        )

        theme.render("home")
        assertEquals(listOf("greeting=true", "discount=false"), seen.toList())

        seen.clear()
        theme.render("home") { attributes { this[TestAttributes.Discount] = 5 } }
        assertEquals(listOf("greeting=true", "discount=true"), seen.toList())
    }

    // --- render → theme → null ---------------------------------------------------------------

    @Test
    fun `render-level value overrides the theme value for that render only`() {
        val theme = theme("{{ null | greeting }}", themeAttributes = {
            attributes { this[TestAttributes.Greeting] = "theme" }
        })

        assertEquals("theme", theme.render("home"))
        assertEquals("render", theme.render("home") { attributes { this[TestAttributes.Greeting] = "render" } })
        assertEquals("theme", theme.render("home"))
    }

    @Test
    fun `render-level value does not leak into the next render`() {
        val theme = theme("{{ null | greeting }}")

        assertEquals("first", theme.render("home") { attributes { this[TestAttributes.Greeting] = "first" } })
        assertEquals("-", theme.render("home"))
    }

    @Test
    fun `render-level attributes override only the keys they set`() {
        val theme = theme(
            "{{ null | both }}",
            configure = {
                filter<Any?>("both") { apply { _, ctx ->
                    "${ctx.attributes[TestAttributes.Greeting]}|${ctx.attributes[TestAttributes.Discount]}"
                } }
            },
            themeAttributes = {
                attributes {
                    this[TestAttributes.Greeting] = "theme"
                    this[TestAttributes.Discount] = 10
                }
            },
        )

        val html = theme.render("home") { attributes { this[TestAttributes.Discount] = 20 } }

        assertEquals("theme|20", html)
    }

    @Test
    fun `several attributes blocks accumulate and a later value replaces an earlier one`() {
        val theme = theme(
            "{{ null | both }}",
            configure = {
                filter<Any?>("both") { apply { _, ctx ->
                    "${ctx.attributes[TestAttributes.Greeting]}|${ctx.attributes[TestAttributes.Discount]}"
                } }
            },
        )

        val html = theme.render("home") {
            attributes { this[TestAttributes.Greeting] = "first" }
            attributes { this[TestAttributes.Discount] = 1 }
            attributes { this[TestAttributes.Greeting] = "second" }
        }

        assertEquals("second|1", html)
    }

    @Test
    fun `several theme attributes blocks accumulate and a later value replaces an earlier one`() {
        val theme = theme(
            "{{ null | both }}",
            configure = {
                filter<Any?>("both") { apply { _, ctx ->
                    "${ctx.attributes[TestAttributes.Greeting]}|${ctx.attributes[TestAttributes.Discount]}"
                } }
            },
            themeAttributes = {
                attributes { this[TestAttributes.Greeting] = "first" }
                attributes { this[TestAttributes.Discount] = 2 }
                attributes { this[TestAttributes.Greeting] = "second" }
            },
        )

        assertEquals("second|2", theme.render("home"))
    }

    // --- key identity ------------------------------------------------------------------------

    @Test
    fun `two keys with the same name are independent`() {
        val first = RenderAttributeKey<String>("currency")
        val second = RenderAttributeKey<String>("currency")
        val theme = theme(
            "{{ null | keys }}",
            configure = {
                filter<Any?>("keys") { apply { _, ctx ->
                    "${ctx.attributes[first]}|${ctx.attributes[second]}|${ctx.attributes.contains(second)}"
                } }
            },
        )

        val html = theme.render("home") { attributes { this[first] = "PLN" } }

        assertEquals("PLN|null|false", html)
    }

    @Test
    fun `keys are compared by instance, not by name`() {
        val first = RenderAttributeKey<String>("currency")
        val second = RenderAttributeKey<String>("currency")

        assertNotEquals(first, second)
        assertEquals(first, first)
    }

    @Test
    fun `key exposes its name and shows it in toString`() {
        val key = RenderAttributeKey<String>("defaultCurrency")

        assertEquals("defaultCurrency", key.name)
        assertTrue(key.toString().contains("defaultCurrency"), "toString was: $key")
    }

    // --- visible in the whole render ---------------------------------------------------------

    @Test
    fun `attribute is visible in a section`() {
        val theme = theme(
            "@sections()",
            assets = mapOf("sections/hero.html" to "<section>{{ null | greeting }}</section>"),
        )

        val html = theme.render("home") { attributes { this[TestAttributes.Greeting] = "Hello" } }

        assertEquals("<section>Hello</section>", html.trim())
    }

    @Test
    fun `attribute is visible in an isolated component and in a nested component`() {
        val theme = theme(
            """@component("outer")""",
            assets = mapOf(
                "components/outer.html" to """<outer>{{ null | greeting }}@component("inner")</outer>""",
                "components/inner.html" to "<inner>{{ null | greeting }}</inner>",
            ),
        )

        val html = theme.render("home") { attributes { this[TestAttributes.Greeting] = "Hi" } }

        assertEquals("<outer>Hi<inner>Hi</inner></outer>", html.trim())
    }

    @Test
    fun `theme attribute is visible in a component rendered from a section`() {
        val theme = theme(
            "@sections()",
            assets = mapOf(
                "sections/hero.html" to """<section>@component("badge")</section>""",
                "components/badge.html" to "<b>{{ null | greeting }}</b>",
            ),
            themeAttributes = { attributes { this[TestAttributes.Greeting] = "theme" } },
        )

        assertEquals("<section><b>theme</b></section>", theme.render("home").trim())
    }

    // --- not visible to templates ------------------------------------------------------------

    @Test
    fun `template expression with the key name is an ordinary variable lookup`() {
        val theme = theme("[{{ greeting }}]")

        val html = theme.render("home") { attributes { this[TestAttributes.Greeting] = "secret" } }

        assertEquals("[]", html)
    }

    @Test
    fun `template expression with the key name is undefined in strict mode`() {
        val theme = theme(
            "{{ greeting }}",
            strict = true,
            themeAttributes = { attributes { this[TestAttributes.Greeting] = "theme" } },
        )

        assertFailsWith<SiluetViewException> {
            theme.render("home") { attributes { this[TestAttributes.Greeting] = "render" } }
        }
    }

    @Test
    fun `template expression with the key holder name does not resolve to the attribute`() {
        val theme = theme("{{ TestAttributes.Greeting }}", strict = true)

        assertFailsWith<SiluetViewException> {
            theme.render("home") { attributes { this[TestAttributes.Greeting] = "secret" } }
        }
    }

    @Test
    fun `model variable with the key name is not replaced by the attribute`() {
        val theme = theme("{{ greeting }}|{{ null | greeting }}")

        val html = theme.render("home", mapOf("greeting" to "model")) {
            attributes { this[TestAttributes.Greeting] = "attribute" }
        }

        assertEquals("model|attribute", html)
    }

    @Test
    fun `render without attributes has empty attributes in the render context`() {
        var greeting: String? = "not read"
        val theme = theme(
            "{{ null | probe }}",
            configure = {
                filter<Any?>("probe") { apply { _, ctx ->
                    greeting = ctx.attributes[TestAttributes.Greeting]
                    ""
                } }
            },
        )

        theme.render("home")

        assertNull(greeting)
    }

    // --- isolation and thread safety ---------------------------------------------------------

    @Test
    fun `two themes with different values render concurrently without seeing each other's values`() {
        val engine = Siluet {
            defaultLocale = Locale.ENGLISH
            greetingFilter()
        }
        fun tenant(value: String) = engine.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to """{{ null | greeting }}@component("c")""",
                    "components/c.html" to "/{{ null | greeting }}",
                )
            )
            attributes { this[TestAttributes.Greeting] = value }
        }
        val themes = mapOf("tenantA" to tenant("tenantA"), "tenantB" to tenant("tenantB"))

        val errors = runConcurrently(threads = 16, rendersPerThread = 500) { thread, i ->
            val name = if ((thread + i) % 2 == 0) "tenantA" else "tenantB"
            val html = themes.getValue(name).render("home")
            if (html != "$name/$name") "expected $name/$name, got $html" else null
        }

        assertTrue(errors.isEmpty(), errors.take(5).joinToString("\n"))
    }

    @Test
    fun `concurrent renders of one theme see only their own render-level values`() {
        val theme = Siluet {
            defaultLocale = Locale.ENGLISH
            greetingFilter()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to """{{ null | greeting }}@component("c")""",
                    "components/c.html" to "/{{ null | greeting }}",
                )
            )
            attributes { this[TestAttributes.Greeting] = "theme" }
        }

        val errors = runConcurrently(threads = 16, rendersPerThread = 500) { thread, i ->
            if (i % 3 == 0) {
                val html = theme.render("home")
                if (html != "theme/theme") "expected theme/theme, got $html" else null
            } else {
                val value = "r$thread-$i"
                val html = theme.render("home") { attributes { this[TestAttributes.Greeting] = value } }
                if (html != "$value/$value") "expected $value/$value, got $html" else null
            }
        }

        assertTrue(errors.isEmpty(), errors.take(5).joinToString("\n"))
    }

    private fun runConcurrently(threads: Int, rendersPerThread: Int, render: (thread: Int, i: Int) -> String?): List<String> {
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val errors = ConcurrentLinkedQueue<String>()
        try {
            repeat(threads) { thread ->
                pool.execute {
                    start.await()
                    repeat(rendersPerThread) { i ->
                        try {
                            render(thread, i)?.let(errors::add)
                        } catch (e: Throwable) {
                            errors += e.toString()
                        }
                    }
                }
            }
            start.countDown()
            pool.shutdown()
            if (!pool.awaitTermination(2, TimeUnit.MINUTES)) {
                fail("concurrent renders did not finish in time")
            }
        } finally {
            pool.shutdownNow()
        }
        return errors.toList()
    }
}
