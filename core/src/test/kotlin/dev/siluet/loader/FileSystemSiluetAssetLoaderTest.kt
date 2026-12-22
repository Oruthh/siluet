package dev.siluet.loader

import dev.siluet.exception.SiluetSecurityException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * [FileSystemSiluetAssetLoader] reads a theme from a directory on disk, with the same layout as
 * [ResourceSiluetAssetLoader]. Files are read as UTF-8 on every call, and no file outside the theme directory is ever
 * read, also through a symbolic link. By default source names and errors from loading name the file relative to the
 * theme, with the name of the theme directory in front, so error pages and logs don't reveal where themes are stored;
 * with `absoluteSourceNames` they show the real path, e.g. in development.
 */
class FileSystemSiluetAssetLoaderTest {

    @TempDir
    lateinit var tempDir: Path

    private val root: Path by lazy { tempDir.resolve("theme").createDirectories() }

    private fun file(path: String, content: String): Path {
        val file = root.resolve(path)
        file.parent.createDirectories()
        file.writeText(content)
        return file
    }

    private fun sourceName(path: String): String = "theme/$path"

    // --- loading -----------------------------------------------------------------------------------

    @Test
    fun `every kind of asset is loaded from its directory`() {
        file("templates/home.json", "template")
        file("sections/groups/footer.json", "group")
        file("layouts/main.html", "layout")
        file("sections/hero.html", "section")
        file("components/card.html", "component")
        file("locales/pt-BR.json", "locale")
        val loader = FileSystemSiluetAssetLoader(root)

        assertEquals(SiluetAsset(sourceName("templates/home.json"), "template"), loader.loadTemplate("home"))
        assertEquals(SiluetAsset(sourceName("sections/groups/footer.json"), "group"), loader.loadSectionsGroup("footer"))
        assertEquals(SiluetAsset(sourceName("layouts/main.html"), "layout"), loader.loadLayout("main"))
        assertEquals(SiluetAsset(sourceName("sections/hero.html"), "section"), loader.loadSection("hero"))
        assertEquals(SiluetAsset(sourceName("components/card.html"), "component"), loader.loadComponent("card"))
        assertEquals(
            SiluetAsset(sourceName("locales/pt-BR.json"), "locale"),
            loader.loadLocale(Locale.forLanguageTag("pt-BR")),
        )
    }

    @Test
    fun `names with folders are loaded from subdirectories`() {
        file("templates/pages/content.json", "content")
        file("components/forms/input.html", "input")
        val loader = FileSystemSiluetAssetLoader(root)

        assertEquals("content", loader.loadTemplate("pages/content")?.content)
        assertEquals("input", loader.loadComponent("forms/input")?.content)
    }

    @Test
    fun `missing assets are null`() {
        val loader = FileSystemSiluetAssetLoader(root)

        assertNull(loader.loadTemplate("home"))
        assertNull(loader.loadSectionsGroup("footer"))
        assertNull(loader.loadLayout("main"))
        assertNull(loader.loadSection("hero"))
        assertNull(loader.loadComponent("card"))
        assertNull(loader.loadLocale(Locale.ENGLISH))
    }

    @Test
    fun `a directory with the name of an asset is not an asset`() {
        root.resolve("layouts/main.html").createDirectories()

        assertNull(FileSystemSiluetAssetLoader(root).loadLayout("main"))
    }

    @Test
    fun `files are read as UTF-8`() {
        Files.write(root.resolve("layouts").createDirectories().resolve("main.html"), "Zażółć gęślą jaźń ☕".toByteArray(Charsets.UTF_8))

        assertEquals("Zażółć gęślą jaźń ☕", FileSystemSiluetAssetLoader(root).loadLayout("main")?.content)
    }

    @Test
    fun `files are read again on every call`() {
        file("layouts/main.html", "first")
        val loader = FileSystemSiluetAssetLoader(root)

        assertEquals("first", loader.loadLayout("main")?.content)
        file("layouts/main.html", "second")

        assertEquals("second", loader.loadLayout("main")?.content)
    }

    @Test
    fun `source name starts with the name of the theme directory, not its absolute path`() {
        file("layouts/main.html", "layout")

        assertEquals("theme/layouts/main.html", FileSystemSiluetAssetLoader(root).loadLayout("main")?.sourceName)
    }

    @Test
    fun `source name uses the real theme directory when it is given through a link`() {
        file("layouts/main.html", "layout")
        val link = Files.createSymbolicLink(tempDir.resolve("current"), root)

        assertEquals("theme/layouts/main.html", FileSystemSiluetAssetLoader(link).loadLayout("main")?.sourceName)
    }

    @Test
    fun `source name of a link inside the theme is the file it was asked for`() {
        file("components/card.html", "card")
        Files.createSymbolicLink(root.resolve("components/tile.html"), root.resolve("components/card.html"))

        assertEquals("theme/components/tile.html", FileSystemSiluetAssetLoader(root).loadComponent("tile")?.sourceName)
    }

    @Test
    fun `absolute source names show the real path of the file`() {
        file("layouts/main.html", "layout")

        assertEquals(
            root.toRealPath().resolve("layouts/main.html").toString(),
            FileSystemSiluetAssetLoader(root, absoluteSourceNames = true).loadLayout("main")?.sourceName,
        )
    }

    @Test
    fun `absolute source names are used in errors about files outside the theme`() {
        val loader = FileSystemSiluetAssetLoader(root, absoluteSourceNames = true)

        val error = assertFailsWith<SiluetSecurityException> { loader.loadLayout("../../secret") }

        assertEquals(
            "Theme file '${root.toRealPath()}/layouts/../../secret.html' is outside the theme directory.",
            error.message,
        )
    }

    // --- theme directory ---------------------------------------------------------------------------

    @Test
    fun `missing theme directory fails at once`() {
        val missing = tempDir.resolve("missing")

        val error = assertFailsWith<IllegalArgumentException> { FileSystemSiluetAssetLoader(missing) }

        assertEquals("Theme directory '${missing.toAbsolutePath().normalize()}' does not exist.", error.message)
    }

    @Test
    fun `theme directory that is a file fails at once`() {
        val notADirectory = tempDir.resolve("theme.zip")
        notADirectory.writeText("zip")

        val error = assertFailsWith<IllegalArgumentException> { FileSystemSiluetAssetLoader(notADirectory) }

        assertEquals("Theme directory '${notADirectory.toAbsolutePath().normalize()}' is not a directory.", error.message)
    }

    // --- files outside the theme -------------------------------------------------------------------

    @Test
    fun `symbolic link to a file outside the theme fails`() {
        val secret = tempDir.resolve("secret.html")
        secret.writeText("secret")
        Files.createSymbolicLink(root.resolve("layouts").createDirectories().resolve("main.html"), secret)

        val error = assertFailsWith<SiluetSecurityException> { FileSystemSiluetAssetLoader(root).loadLayout("main") }

        assertEquals(
            "Theme file 'theme/layouts/main.html' is outside the theme directory.",
            error.message,
        )
    }

    @Test
    fun `symbolic link to a directory outside the theme fails`() {
        val elsewhere = tempDir.resolve("elsewhere").createDirectories()
        elsewhere.resolve("hero.html").writeText("secret")
        Files.createSymbolicLink(root.resolve("sections"), elsewhere)

        val error = assertFailsWith<SiluetSecurityException> { FileSystemSiluetAssetLoader(root).loadSection("hero") }

        assertEquals(
            "Theme file 'theme/sections/hero.html' is outside the theme directory.",
            error.message,
        )
    }

    @Test
    fun `symbolic link inside the theme is followed`() {
        file("components/card.html", "card")
        Files.createSymbolicLink(
            root.resolve("components/tile.html"),
            root.resolve("components/card.html"),
        )

        assertEquals("card", FileSystemSiluetAssetLoader(root).loadComponent("tile")?.content)
    }

    @Test
    fun `a name leaving the theme directory fails also when the file does not exist`() {
        tempDir.resolve("secret.html").writeText("secret")
        val loader = FileSystemSiluetAssetLoader(root)

        val existing = assertFailsWith<SiluetSecurityException> { loader.loadLayout("../../secret") }
        val missing = assertFailsWith<SiluetSecurityException> { loader.loadLayout("../../missing") }

        assertEquals(
            "Theme file 'theme/layouts/../../secret.html' is outside the theme directory.",
            existing.message,
        )
        assertEquals(
            "Theme file 'theme/layouts/../../missing.html' is outside the theme directory.",
            missing.message,
        )
    }

    // --- available locales -------------------------------------------------------------------------

    @Test
    fun `locales are listed from the locales directory`() {
        file("locales/en.json", "{}")
        file("locales/pt-BR.json", "{}")
        file("locales/zh-Hant.json", "{}")

        assertEquals(
            setOf(Locale.ENGLISH, Locale.forLanguageTag("pt-BR"), Locale.forLanguageTag("zh-Hant")),
            FileSystemSiluetAssetLoader(root).availableLocales(),
        )
    }

    @Test
    fun `only json files named by a canonical language tag are listed`() {
        file("locales/en.json", "{}")
        file("locales/PT-br.json", "{}")
        file("locales/_draft.json", "{}")
        file("locales/notes.txt", "")
        root.resolve("locales/de.json/").createDirectories()

        assertEquals(setOf(Locale.ENGLISH), FileSystemSiluetAssetLoader(root).availableLocales())
    }

    @Test
    fun `locales are listed again on every call`() {
        file("locales/en.json", "{}")
        val loader = FileSystemSiluetAssetLoader(root)

        assertEquals(setOf(Locale.ENGLISH), loader.availableLocales())
        file("locales/pl.json", "{}")

        assertEquals(setOf(Locale.ENGLISH, Locale.forLanguageTag("pl")), loader.availableLocales())
    }

    @Test
    fun `theme without a locales directory reports unknown`() {
        assertEquals(emptySet(), FileSystemSiluetAssetLoader(root).availableLocales())
    }

    @Test
    fun `given locales replace the listing`() {
        file("locales/en.json", "{}")
        file("locales/pl.json", "{}")

        assertEquals(
            setOf(Locale.forLanguageTag("pl")),
            FileSystemSiluetAssetLoader(root, locales = setOf(Locale.forLanguageTag("pl"))).availableLocales(),
        )
    }
}
