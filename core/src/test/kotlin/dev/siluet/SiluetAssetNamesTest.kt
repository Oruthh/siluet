package dev.siluet

import dev.siluet.exception.SiluetAssetNotFoundException
import dev.siluet.exception.SiluetBlueprintException
import dev.siluet.exception.SiluetException
import dev.siluet.exception.SiluetViewException
import dev.siluet.loader.ResourceSiluetAssetLoader
import dev.siluet.loader.SiluetAsset
import dev.siluet.loader.SiluetAssetLoader
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Names of templates, layouts, sections, components and section groups are checked before they reach the asset
 * loader: a name is one or more segments of `A-Z a-z 0-9 _ -` separated by `/`. Anything else, such as `..`, `\`,
 * `:`, `%`, an absolute path or an empty segment, never reaches the loader, so a theme cannot read files of another
 * theme or outside its folder.
 *
 * - a template name passed to `render` fails with [SiluetAssetNotFoundException], like a template that does not exist;
 * - a layout or section name in a template or section group fails with [SiluetBlueprintException], and so does a
 *   layout that does not exist;
 * - a component or section group name in a view, also one that comes from data, fails with [SiluetViewException]
 *   at the directive.
 */
class SiluetAssetNamesTest {

    private class RecordingLoader(private val delegate: SiluetAssetLoader) : SiluetAssetLoader {
        val names = mutableListOf<String>()

        override fun loadTemplate(name: String): SiluetAsset? = delegate.loadTemplate(name.also { names += it })
        override fun loadSectionsGroup(name: String): SiluetAsset? = delegate.loadSectionsGroup(name.also { names += it })
        override fun loadLayout(name: String): SiluetAsset? = delegate.loadLayout(name.also { names += it })
        override fun loadSection(name: String): SiluetAsset? = delegate.loadSection(name.also { names += it })
        override fun loadComponent(name: String): SiluetAsset? = delegate.loadComponent(name.also { names += it })
        override fun loadLocale(locale: Locale): SiluetAsset? = delegate.loadLocale(locale)
    }

    private val invalidNames = listOf(
        "..", ".", "../x", "x/..", "a/../b", "....//x", "..\\x", "a\\b", "/x", "x/", "a//b", "",
        "C:x", "%2e%2e/x", "a b", "ł", "a\u0000b", "a.b", "~/x",
    )

    private fun loader(assets: Map<String, String>): RecordingLoader = RecordingLoader(InMemorySiluetAssetLoader(assets))

    private fun render(loader: SiluetAssetLoader, template: String = "home", model: Map<String, Any?> = emptyMap()): String =
        Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = loader }.render(template, model)

    private fun SiluetException.assertMessageContains(vararg parts: String) {
        parts.forEach { assertTrue(message.orEmpty().contains(it), "Unexpected message: $message") }
    }

    private fun RecordingLoader.assertNoInvalidName() {
        assertTrue(names.none { it.contains("..") || it.contains("\\") || it.startsWith("/") || it.contains("%") }, "Loader received: $names")
    }

    // ============================================================================================
    // Valid names
    // ============================================================================================

    @Test
    fun `names with folders, digits, dashes and underscores load`() {
        val loader = loader(
            mapOf(
                "templates/pages/home-2.json" to """{ "layout": "shop/main_v2", "sections": { "s": { "name": "home/hero-banner" } } }""",
                "layouts/shop/main_v2.html" to "@sections()@sections(\"footer/main\")",
                "sections/home/hero-banner.html" to "@component(\"forms/text-input\")",
                "sections/groups/footer/main.json" to """{ "sections": { "f": { "name": "footer/links" } } }""",
                "sections/footer/links.html" to "@component(name)",
                "components/forms/text-input.html" to "[input]",
                "components/Card_1.html" to "[card]",
            )
        )

        assertEquals("[input][card]", render(loader, "pages/home-2", mapOf("name" to "Card_1")))
    }

    // ============================================================================================
    // Template names
    // ============================================================================================

    @Test
    fun `invalid template name is a template that does not exist`() {
        invalidNames.forEach { name ->
            val loader = loader(mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to "x"))

            val exception = assertFailsWith<SiluetAssetNotFoundException>("No error for '$name'") { render(loader, name) }

            assertEquals("template", exception.assetType)
            assertEquals(name, exception.name)
            assertTrue(loader.names.isEmpty(), "Loader received: ${loader.names}")
        }
    }

    // ============================================================================================
    // Names in templates and section groups
    // ============================================================================================

    @Test
    fun `invalid layout name in a template fails with a blueprint error`() {
        invalidNames.filter { it.isNotEmpty() && !it.contains('"') && !it.contains('\\') && !it.contains('\u0000') }.forEach { name ->
            val loader = loader(mapOf("templates/home.json" to """{ "layout": "$name" }"""))

            assertFailsWith<SiluetBlueprintException>("No error for '$name'") { render(loader) }
                .assertMessageContains("Invalid layout name '$name'")
            assertEquals(listOf("home"), loader.names)
        }
    }

    @Test
    fun `layout that does not exist fails with a blueprint error`() {
        val loader = loader(mapOf("templates/home.json" to """{ "layout": "missing" }"""))

        val exception = assertFailsWith<SiluetBlueprintException> { render(loader) }

        exception.assertMessageContains("Could not find view for layout 'missing'")
        assertTrue(exception.sourceName.contains("templates/home.json"), "Unexpected source: ${exception.sourceName}")
    }

    @Test
    fun `invalid section name in a template fails with a blueprint error`() {
        val loader = loader(
            mapOf(
                "templates/home.json" to """{ "layout": "main", "sections": { "s": { "name": "../../other/sections/x" } } }""",
                "layouts/main.html" to "@sections()",
            )
        )

        val exception = assertFailsWith<SiluetBlueprintException> { render(loader) }

        exception.assertMessageContains("Invalid section name '../../other/sections/x'")
        assertTrue(exception.sourceName.contains("templates/home.json"), "Unexpected source: ${exception.sourceName}")
        loader.assertNoInvalidName()
    }

    @Test
    fun `invalid section name in a section group fails with a blueprint error`() {
        val loader = loader(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to "@sections(\"footer\")",
                "sections/groups/footer.json" to """{ "sections": { "s": { "name": "a/../b" } } }""",
            )
        )

        val exception = assertFailsWith<SiluetBlueprintException> { render(loader) }

        exception.assertMessageContains("Invalid section name 'a/../b'")
        assertTrue(exception.sourceName.contains("sections/groups/footer.json"), "Unexpected source: ${exception.sourceName}")
        loader.assertNoInvalidName()
    }

    // ============================================================================================
    // Names in views
    // ============================================================================================

    @Test
    fun `invalid component name from data fails at the directive`() {
        invalidNames.forEach { name ->
            val loader = loader(mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to "<p>\n@component(block.type)</p>"))

            val exception = assertFailsWith<SiluetViewException>("No error for '$name'") {
                render(loader, model = mapOf("block" to mapOf("type" to name)))
            }

            exception.assertMessageContains("Invalid component name '$name'")
            assertEquals(2, exception.sourceLocation.line)
            assertEquals(listOf("home", "main"), loader.names)
        }
    }

    @Test
    fun `invalid component name written in the view fails at the directive`() {
        val loader = loader(mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to "@component(\"../secret\")"))

        assertFailsWith<SiluetViewException> { render(loader) }.assertMessageContains("Invalid component name '../secret'")
        loader.assertNoInvalidName()
    }

    @Test
    fun `invalid section group name fails at the directive`() {
        val loader = loader(mapOf("templates/home.json" to """{ "layout": "main" }""", "layouts/main.html" to "@sections(group)"))

        assertFailsWith<SiluetViewException> { render(loader, model = mapOf("group" to "../../other/sections/groups/x")) }
            .assertMessageContains("Invalid section group name '../../other/sections/groups/x'")
        loader.assertNoInvalidName()
    }

    // ============================================================================================
    // Another theme on the classpath
    // ============================================================================================

    @Test
    fun `a theme cannot read files of another theme`() {
        val theme = Siluet { defaultLocale = Locale.ENGLISH }.theme { assetLoader = ResourceSiluetAssetLoader("test63/themeA") }

        assertEquals("card of theme A", theme.render("home", mapOf("name" to "card")).trim())
        assertFailsWith<SiluetViewException> { theme.render("home", mapOf("name" to "../../themeB/components/secret")) }
            .assertMessageContains("Invalid component name")
        assertFailsWith<SiluetAssetNotFoundException> { theme.render("../../themeB/templates/private") }
    }
}
