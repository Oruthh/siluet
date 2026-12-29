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
 * No file outside the theme directory is ever read, and the names of files outside it are not disclosed either.
 * [FileSystemSiluetAssetLoader.availableLocales] lists the `locales/` directory, so a `locales/` that is a symbolic
 * link out of the theme, or a locale file that is a symbolic link out of it, must not leak the names of files from
 * elsewhere on the server.
 */
class FileSystemSiluetAssetLoaderTraversalTest {

    @TempDir
    lateinit var tempDir: Path

    private val root: Path by lazy { tempDir.resolve("theme").createDirectories() }

    private fun file(path: String, content: String): Path {
        val file = root.resolve(path)
        file.parent.createDirectories()
        file.writeText(content)
        return file
    }

    // --- reading content: still blocked everywhere -------------------------------------------------

    @Test
    fun `an absolute path in a name stays inside the theme`() {
        tempDir.resolve("etc").createDirectories().resolve("passwd.json").writeText("secret")
        val loader = FileSystemSiluetAssetLoader(root)

        assertNull(loader.loadTemplate("/etc/passwd"))
        assertNull(loader.loadComponent("/etc/passwd"))
    }

    @Test
    fun `a name reaching out through a subdirectory fails`() {
        tempDir.resolve("secret.html").writeText("secret")
        val loader = FileSystemSiluetAssetLoader(root)

        assertFailsWith<SiluetSecurityException> { loader.loadComponent("sub/../../../secret") }
    }

    // --- listing locales: names outside the theme must not leak ------------------------------------

    @Test
    fun `a locales directory that is a symbolic link out of the theme lists nothing`() {
        val outside = tempDir.resolve("outside").createDirectories()
        outside.resolve("fr.json").writeText("{}")
        outside.resolve("de-DE.json").writeText("{}")
        Files.createSymbolicLink(root.resolve("locales"), outside)

        assertEquals(emptySet(), FileSystemSiluetAssetLoader(root).availableLocales())
    }

    @Test
    fun `a locale file that is a symbolic link out of the theme is not listed`() {
        file("locales/en.json", "{}")
        val outside = tempDir.resolve("outside").createDirectories()
        outside.resolve("fr.json").writeText("{}")
        Files.createSymbolicLink(root.resolve("locales/fr.json"), outside.resolve("fr.json"))

        assertEquals(setOf(Locale.ENGLISH), FileSystemSiluetAssetLoader(root).availableLocales())
    }
}
