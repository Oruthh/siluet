package dev.siluet.loader

import dev.siluet.Siluet
import dev.siluet.exception.SiluetViewException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A theme read with [FileSystemSiluetAssetLoader] renders like one from the classpath, keeps its views cached until
 * `clearCache()`, and points errors at the file within the theme, without the absolute path of the theme directory.
 */
class FileSystemSiluetAssetLoaderThemeTest {

    @TempDir
    lateinit var tempDir: Path

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    private fun theme(files: Map<String, String>): Pair<Path, dev.siluet.theme.SiluetTheme> {
        val root = tempDir.resolve("theme").createDirectories()
        files.forEach { (path, content) ->
            root.resolve(path).also { it.parent.createDirectories() }.writeText(content)
        }
        return root to siluet.theme { assetLoader = FileSystemSiluetAssetLoader(root) }
    }

    @Test
    fun `theme from disk renders a page`() {
        val (_, theme) = theme(
            mapOf(
                "templates/home.json" to """{ "layout": "main", "sections": { "hero": { "name": "hero" } } }""",
                "layouts/main.html" to """<main>@sections()</main><footer>@sections("footer")</footer>""",
                "sections/hero.html" to """<h1>{{ "greeting" | t(name = name) }}</h1>@component("badge", label = name)""",
                "sections/groups/footer.json" to """{ "sections": { "legal": { "name": "legal" } } }""",
                "sections/legal.html" to "<small>Legal</small>",
                "components/badge.html" to "<b>{{ label }}</b>",
                "locales/en.json" to """{ "greeting": "Hello, {name}" }""",
                "locales/pl.json" to """{ "greeting": "Cześć, {name}" }""",
            )
        )

        assertEquals(
            "<main><h1>Cześć, Ann</h1><b>Ann</b></main><footer><small>Legal</small></footer>",
            theme.render("home", mapOf("name" to "Ann")) { locale = Locale.forLanguageTag("pl") },
        )
        assertEquals(setOf(Locale.ENGLISH, Locale.forLanguageTag("pl")), theme.availableLocales())
    }

    @Test
    fun `edited file shows after clearing the cache`() {
        val (root, theme) = theme(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to "<p>first</p>",
            )
        )

        assertEquals("<p>first</p>", theme.render("home"))
        root.resolve("layouts/main.html").writeText("<p>second</p>")

        assertEquals("<p>first</p>", theme.render("home"))

        theme.clearCache()

        assertEquals("<p>second</p>", theme.render("home"))
    }

    @Test
    fun `errors point at the file on disk`() {
        val (root, theme) = theme(
            mapOf(
                "templates/home.json" to """{ "layout": "main" }""",
                "layouts/main.html" to "<p>{{ name | shout }}</p>",
            )
        )

        val error = assertFailsWith<SiluetViewException> { theme.render("home", mapOf("name" to "Ann")) }

        val message = error.message.orEmpty()
        assertTrue(message.contains(" theme/layouts/main.html:1:"), "Expected the file within the theme in: $message")
        assertFalse(message.contains(root.toRealPath().toString()), "Absolute path in: $message")
    }
}
