package dev.siluet

import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetLocaleException
import dev.siluet.exception.SiluetViewException
import dev.siluet.html.HTMLEscape
import dev.siluet.html.SafeHTML
import dev.siluet.html.asSafeHTML
import dev.siluet.locale.SiluetTranslationTag
import dev.siluet.plugin.SiluetPlugin
import dev.siluet.render.RenderContext
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private object LinkTagPlugin : SiluetPlugin<Unit> {
    override fun install(builder: SiluetConfig, configure: Unit.() -> Unit) {
        builder.translationTag("link") { apply { content, _, _ -> content } }
    }
}

private class StrongTag : SiluetTranslationTag() {
    override val description: String = "Bold text."

    override fun apply(content: SafeHTML, value: Any?, renderContext: RenderContext): CharSequence {
        return "<strong>$content</strong>".asSafeHTML()
    }
}

/**
 * Translation tags: the application registers tags with `translationTag(name)`, and a translation marks a part of its
 * text with `{#name}…{/name}` or `{#name param}…{/name}`. The tag receives the part as `SafeHTML` (its text escaped,
 * placeholders filled), the value of the `t` parameter named in the tag (`null` without one) and the render context.
 * A `SafeHTML` result is printed as it is; any other text is escaped.
 *
 * A translation with tags escapes its own text and parameters and is printed without escaping it again. Translations
 * without tags stay text. No tags are registered by default.
 *
 * Unknown, unclosed and wrongly nested tags fail when the locale file is loaded. A parameter named in a tag and not
 * passed to `t` fails in strict mode only.
 *
 * `rawHTML` after `t` with parameters fails when the view loads, because the parameters would not be escaped.
 *
 * `RenderContext.safeUrl` checks and normalizes an address like a value printed at the start of a URL attribute.
 */
class SiluetTranslationTagTest {

    private companion object {
        const val D = '$'
    }

    private val defaultLocales = mapOf(
        "en" to """
            {
              "consent": "I accept the {#link terms}terms{/link} and the {#link privacy}privacy policy{/link} of {shop}",
              "back": "Back to the {#home}home page{/home}",
              "named": "Read the {#link terms}terms of {shop}{/link}",
              "nested": "Read the {#link terms}{#strong}terms{/strong}{/link}",
              "plain": "Say \"hi\" & <wave>",
              "kind": "{#kind n}value{/kind}",
              "upper": "{#shout}hey{/shout}",
              "failing": "{#boom}x{/boom}",
              "safe": "{#strong}{name}{/strong}: {link}",
              "items": { "${D}plural": "count", "${D}one": "{count} {#link cart}item{/link}", "${D}other": "{count} {#link cart}items{/link}" },
              "welcome": { "${D}select": "plan", "${D}PREMIUM": "Welcome to {#strong}Premium{/strong}", "${D}other": "Welcome" }
            }
        """.trimIndent(),
    )

    private fun SiluetConfig.registerTags() {
        translationTag("link") {
            description = "A link to the address in the parameter."
            apply { content, value, renderContext ->
                if(value == null) {
                    content
                } else {
                    "<a href=\"${HTMLEscape.escape(renderContext.safeUrl(value))}\">$content</a>".asSafeHTML()
                }
            }
        }
        translationTag("home") {
            apply { content, value, _ -> "<a href=\"/home\" data-value=\"$value\">$content</a>".asSafeHTML() }
        }
        translationTag("strong", StrongTag())
        translationTag("kind") {
            apply { content, value, _ -> "${value!!::class.simpleName}:$content".asSafeHTML() }
        }
        translationTag("shout") {
            apply { content, _, _ -> "<b>${content.toString().uppercase()}</b>" }
        }
        translationTag("boom") {
            apply { _, _, _ -> throw IllegalStateException("boom") }
        }
    }

    private fun render(
        layout: String,
        model: Map<String, Any?> = emptyMap(),
        locales: Map<String, String> = defaultLocales,
        configure: SiluetConfig.() -> Unit = {},
    ): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            registerTags()
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to layout) +
                    locales.mapKeys { "locales/${it.key}.json" }
            )
        }.render("home", model)

    private fun renderStrict(layout: String, model: Map<String, Any?> = emptyMap()): String =
        render(layout, model) { strictMode = true }

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    private fun localeError(message: String): SiluetLocaleException =
        assertFailsWith<SiluetLocaleException> {
            render("<p>{{ \"bad\" | t }}</p>", locales = mapOf("en" to """{ "bad": "$message" }"""))
        }

    // ============================================================================================
    // Tags
    // ============================================================================================

    @Test
    fun `tag wraps a part of the translation`() {
        assertEquals(
            "<p>I accept the <a href=\"/terms\">terms</a> and the <a href=\"/privacy\">privacy policy</a> of Fish &amp; Chips &lt;b&gt;</p>",
            render(
                "<p>{{ \"consent\" | t(terms = \"/terms\", privacy = \"/privacy\", shop = shop) }}</p>",
                mapOf("shop" to "Fish & Chips <b>"),
            ),
        )
    }

    @Test
    fun `tag without a parameter receives null`() {
        assertEquals("<p>Back to the <a href=\"/home\" data-value=\"null\">home page</a></p>", render("<p>{{ \"back\" | t }}</p>"))
    }

    @Test
    fun `tag receives the value of the parameter as it is`() {
        assertEquals("<p>Int:value</p>", render("<p>{{ \"kind\" | t(n = 42) }}</p>"))
    }

    @Test
    fun `placeholders inside a tag are filled and escaped`() {
        assertEquals(
            "<p>Read the <a href=\"/terms\">terms of A &amp; B</a></p>",
            render("<p>{{ \"named\" | t(terms = \"/terms\", shop = \"A & B\") }}</p>"),
        )
    }

    @Test
    fun `tags can be nested`() {
        assertEquals(
            "<p>Read the <a href=\"/terms\"><strong>terms</strong></a></p>",
            render("<p>{{ \"nested\" | t(terms = \"/terms\") }}</p>"),
        )
    }

    @Test
    fun `text returned by a tag is escaped`() {
        assertEquals("<p>&lt;b&gt;HEY&lt;/b&gt;</p>", render("<p>{{ \"upper\" | t }}</p>"))
    }

    @Test
    fun `tags work in plural and select branches`() {
        assertEquals("<p>1 <a href=\"/cart\">item</a></p>", render("<p>{{ \"items\" | t(count = 1, cart = \"/cart\") }}</p>"))
        assertEquals("<p>3 <a href=\"/cart\">items</a></p>", render("<p>{{ \"items\" | t(count = 3, cart = \"/cart\") }}</p>"))
        assertEquals("<p>Welcome to <strong>Premium</strong></p>", render("<p>{{ \"welcome\" | t(plan = \"PREMIUM\") }}</p>"))
    }

    @Test
    fun `SafeHTML parameters still work next to tags`() {
        assertEquals(
            "<p><strong>A &amp; B</strong>: <a href=\"/x\">x</a></p>",
            render("<p>{{ \"safe\" | t(name = n, link = l) }}</p>", mapOf("n" to "A & B", "l" to "<a href=\"/x\">x</a>".asSafeHTML())),
        )
    }

    @Test
    fun `translations without tags are text as before`() {
        assertEquals("<p>Say &quot;hi&quot; &amp; &lt;wave&gt;</p>", render("<p>{{ \"plain\" | t }}</p>"))
    }

    @Test
    fun `translation with tags in an attribute escapes only the attribute quote`() {
        assertEquals(
            "<p title=\"Read the <a href=&quot;/terms&quot;>terms of A &amp; B</a>\"></p>",
            render("<p title=\"{{ \"named\" | t(terms = \"/terms\", shop = \"A & B\") }}\"></p>"),
        )
    }

    @Test
    fun `translation with tags in JavaScript is encoded as text`() {
        val u = Char(92) + "u"
        assertEquals(
            "<script>var s = \"${u}003Cstrong${u}003Ex${u}003C/strong${u}003E: \";</script>",
            render("<script>var s = \"{{ \"safe\" | t(name = \"x\", link = \"\") }}\";</script>"),
        )
    }

    @Test
    fun `failure in a tag names the tag`() {
        assertFailsWith<SiluetViewException> { render("<p>{{ \"failing\" | t }}</p>") }
            .assertMessageContains("tag 'boom' failed: boom")
    }

    // ============================================================================================
    // Missing parameters
    // ============================================================================================

    @Test
    fun `parameter named in a tag and not passed gives null without strict mode`() {
        assertEquals("<p>Read the terms of A</p>", render("<p>{{ \"named\" | t(shop = \"A\") }}</p>"))
    }

    @Test
    fun `parameter named in a tag and not passed fails in strict mode`() {
        assertFailsWith<SiluetViewException> { renderStrict("<p>{{ \"named\" | t(shop = \"A\") }}</p>") }
            .assertMessageContains("issing parameter 'terms' for translation 'named'")
    }

    @Test
    fun `tag without a parameter renders in strict mode`() {
        assertEquals("<p>Back to the <a href=\"/home\" data-value=\"null\">home page</a></p>", renderStrict("<p>{{ \"back\" | t }}</p>"))
    }

    // ============================================================================================
    // Locale files
    // ============================================================================================

    @Test
    fun `unknown tag fails when the locale file is loaded`() {
        localeError("Read the {#lnik terms}terms{/lnik}").assertMessageContains("unknown tag 'lnik'")
    }

    @Test
    fun `unclosed tag fails when the locale file is loaded`() {
        localeError("Read the {#link terms}terms").assertMessageContains("unclosed tag 'link'")
    }

    @Test
    fun `tag closed by another tag fails when the locale file is loaded`() {
        localeError("{#link terms}{#strong}terms{/link}{/strong}").assertMessageContains("tag 'strong' is closed by '{/link}'")
    }

    @Test
    fun `closing tag without an opening tag fails when the locale file is loaded`() {
        localeError("terms{/link}").assertMessageContains("'{/link}' has no opening tag")
    }

    @Test
    fun `empty tag fails when the locale file is loaded`() {
        localeError("{#}x{/}").assertMessageContains("empty tag")
    }

    @Test
    fun `invalid parameter of a tag fails when the locale file is loaded`() {
        localeError("{#link my-terms}x{/link}").assertMessageContains("invalid parameter name 'my-terms'")
        localeError("{#link a b}x{/link}").assertMessageContains("invalid parameter name 'a b'")
    }

    @Test
    fun `tags are not available without registration`() {
        assertFailsWith<SiluetLocaleException> {
            Siluet { defaultLocale = Locale.ENGLISH }.theme {
                assetLoader = InMemorySiluetAssetLoader(
                    mapOf(
                        "templates/home.json" to """{ "layout": "main" }""",
                        "layouts/main.html" to "<p>{{ \"back\" | t }}</p>",
                        "locales/en.json" to """{ "back": "Back to the {#home}home page{/home}" }""",
                    )
                )
            }.render("home")
        }.assertMessageContains("unknown tag 'home'")
    }

    // ============================================================================================
    // Registration
    // ============================================================================================

    @Test
    fun `tag name can be registered only once`() {
        assertFailsWith<IllegalArgumentException> {
            Siluet {
                translationTag("link") { apply { content, _, _ -> content } }
                translationTag("link") { apply { content, _, _ -> content } }
            }
        }.let { assertEquals("Translation tag 'link' is already registered by the application.", it.message) }

        assertFailsWith<IllegalArgumentException> {
            Siluet {
                install(LinkTagPlugin)
                translationTag("link") { apply { content, _, _ -> content } }
            }
        }.let { assertEquals("Translation tag 'link' is already registered by LinkTagPlugin.", it.message) }
    }

    @Test
    fun `tag name must be a valid parameter name`() {
        assertFailsWith<IllegalArgumentException> { Siluet { translationTag("my-link") { apply { content, _, _ -> content } } } }
            .let { assertEquals("'my-link' is not a valid translation tag name.", it.message) }
    }

    @Test
    fun `tag without apply fails`() {
        assertFailsWith<IllegalArgumentException> { Siluet { translationTag("x") { } } }
            .let { assertEquals("Translation tag 'x' has no apply block", it.message) }
    }

    // ============================================================================================
    // rawHTML after t
    // ============================================================================================

    @Test
    fun `rawHTML after t with parameters fails when the view loads`() {
        listOf(
            "<p>{{ \"plain\" | t(name = n) | rawHTML }}</p>",
            "<p>{{ \"plain\" | t(name = n) | uppercase | rawHTML }}</p>",
        ).forEach { view ->
            assertFailsWith<SiluetViewException>(view) { render("@if(false) { $view }", mapOf("n" to "x")) }
                .assertMessageContains("rawHTML can't follow 't' with parameters")
        }
    }

    @Test
    fun `rawHTML after t without parameters prints the translation as it is`() {
        assertEquals("<p>Say \"hi\" & <wave></p>", render("<p>{{ \"plain\" | t | rawHTML }}</p>"))
    }

    // ============================================================================================
    // RenderContext.safeUrl
    // ============================================================================================

    private fun checked(url: Any?, configure: SiluetConfig.() -> Unit = {}): String =
        render("<div data-url=\"{{ u | checked }}\"></div>", mapOf("u" to url)) {
            filter<Any?>("checked") { apply { value, renderContext -> renderContext.safeUrl(value) } }
            configure()
        }

    @Test
    fun `safeUrl keeps relative addresses and allowed schemes and normalizes them`() {
        assertEquals("<div data-url=\"/a%20b?q=1&amp;r=%C5%82\"></div>", checked(" /a b?q=1&r=ł "))
        assertEquals("<div data-url=\"https://shop.example/x\"></div>", checked("https://shop.example/x"))
        assertEquals("<div data-url=\"mailto:a@b.example\"></div>", checked("mailto:a@b.example"))
        assertEquals("<div data-url=\"\"></div>", checked(null))
    }

    @Test
    fun `safeUrl replaces other schemes`() {
        assertEquals("<div data-url=\"about:invalid#siluet\"></div>", checked("javascript:alert(1)"))
        assertEquals("<div data-url=\"about:invalid#siluet\"></div>", checked(" JAVA\tSCRIPT:alert(1)"))
        assertEquals("<div data-url=\"about:invalid#siluet\"></div>", checked("whatsapp://send"))
    }

    @Test
    fun `safeUrl follows allowedUrlSchemes`() {
        assertEquals("<div data-url=\"whatsapp://send\"></div>", checked("whatsapp://send") { allowedUrlSchemes = setOf("whatsapp") })
    }

    @Test
    fun `safeUrl fails in strict mode for other schemes`() {
        assertFailsWith<SiluetViewException> { checked("javascript:alert(1)") { strictMode = true } }
            .assertMessageContains("scheme 'javascript' is not allowed")
    }

    @Test
    fun `tag can check its address with safeUrl`() {
        assertEquals(
            "<p>I accept the <a href=\"about:invalid#siluet\">terms</a> and the <a href=\"/p?a=1&amp;b=2\">privacy policy</a> of A</p>",
            render("<p>{{ \"consent\" | t(terms = \"javascript:alert(1)\", privacy = \"/p?a=1&b=2\", shop = \"A\") }}</p>"),
        )
    }
}
