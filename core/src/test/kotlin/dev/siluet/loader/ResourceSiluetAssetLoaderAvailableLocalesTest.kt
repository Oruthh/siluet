package dev.siluet.loader

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.net.URI
import java.net.URLClassLoader
import java.nio.file.FileSystems
import java.nio.file.Path
import java.util.Locale
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import kotlin.io.path.outputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResourceSiluetAssetLoaderAvailableLocalesTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `locales are discovered from a classpath directory`() {
        assertEquals(
            setOf(Locale.forLanguageTag("pt"), Locale.forLanguageTag("pt-BR"), Locale.forLanguageTag("zh-Hant")),
            ResourceSiluetAssetLoader("test24").availableLocales(),
        )
    }

    @Test
    fun `only json files named by a canonical language tag are discovered`() {
        assertEquals(
            setOf(Locale.forLanguageTag("en"), Locale.forLanguageTag("pl")),
            ResourceSiluetAssetLoader("test25").availableLocales(),
        )
    }

    @Test
    fun `discovered locales can be loaded`() {
        val loader = ResourceSiluetAssetLoader("test24")

        loader.availableLocales().forEach { locale ->
            assertTrue(loader.loadLocale(locale) != null, "Locale ${locale.toLanguageTag()} was discovered but could not be loaded")
        }
    }

    @Test
    fun `prefix without a locales directory reports unknown`() {
        assertEquals(emptySet(), ResourceSiluetAssetLoader("test1").availableLocales())
    }

    @Test
    fun `missing prefix reports unknown`() {
        assertEquals(emptySet(), ResourceSiluetAssetLoader("does-not-exist").availableLocales())
    }

    @Test
    fun `locales are discovered inside a JAR`() {
        val jar = jar(directoryEntries = true, "theme/locales/en.json", "theme/locales/de-AT.json", "theme/templates/index.json")

        assertEquals(
            setOf(Locale.forLanguageTag("en"), Locale.forLanguageTag("de-AT")),
            availableLocalesFromJar(jar, "theme"),
        )
    }

    @Test
    fun `JAR without directory entries reports unknown`() {
        val jar = jar(directoryEntries = false, "theme/locales/en.json", "theme/locales/de-AT.json")

        assertEquals(emptySet(), availableLocalesFromJar(jar, "theme"))
    }

    @Test
    fun `JAR file system opened by someone else is left open`() {
        val jar = jar(directoryEntries = true, "theme/locales/en.json")
        val fileSystem = FileSystems.newFileSystem(URI("jar:${jar.toUri()}"), emptyMap<String, Any>())

        fileSystem.use {
            assertEquals(setOf(Locale.forLanguageTag("en")), availableLocalesFromJar(jar, "theme"))
            assertTrue(it.isOpen)
        }
    }

    @Test
    fun `configured locales take precedence over discovery`() {
        val locales = setOf(Locale.forLanguageTag("pt-BR"))

        assertEquals(locales, ResourceSiluetAssetLoader("test24", locales = locales).availableLocales())
    }

    @Test
    fun `configured locales work without a locales directory`() {
        val locales = setOf(Locale.forLanguageTag("en"))

        assertEquals(locales, ResourceSiluetAssetLoader("does-not-exist", locales = locales).availableLocales())
    }

    @Test
    fun `custom loader without the method reports unknown`() {
        val loader = object : SiluetAssetLoader {
            override fun loadTemplate(name: String): SiluetAsset? = null
            override fun loadSectionsGroup(name: String): SiluetAsset? = null
            override fun loadLayout(name: String): SiluetAsset? = null
            override fun loadSection(name: String): SiluetAsset? = null
            override fun loadComponent(name: String): SiluetAsset? = null
            override fun loadLocale(locale: Locale): SiluetAsset? = null
        }

        assertEquals(emptySet(), loader.availableLocales())
    }

    private fun jar(directoryEntries: Boolean, vararg files: String): Path {
        val jar = tempDir.resolve("theme-${System.nanoTime()}.jar")
        JarOutputStream(jar.outputStream()).use { out ->
            val directories = files
                .flatMap { file -> file.split("/").dropLast(1).runningReduce { parent, name -> "$parent/$name" } }
                .distinct()
            if (directoryEntries) {
                directories.forEach { directory ->
                    out.putNextEntry(JarEntry("$directory/"))
                    out.closeEntry()
                }
            }
            files.forEach { file ->
                out.putNextEntry(JarEntry(file))
                out.write("{}".toByteArray())
                out.closeEntry()
            }
        }
        return jar
    }

    /**
     * Loads [ResourceSiluetAssetLoader] in a class loader that sees the [jar] instead of the test resources,
     * the same way the loader sees a theme packaged in an application JAR.
     */
    @Suppress("UNCHECKED_CAST")
    private fun availableLocalesFromJar(jar: Path, prefix: String): Set<Locale> {
        val classpath = listOf(
            jar.toUri().toURL(),
            ResourceSiluetAssetLoader::class.java.protectionDomain.codeSource.location,
            Unit::class.java.protectionDomain.codeSource.location,
        )
        return URLClassLoader(classpath.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { classLoader ->
            val loaderClass = classLoader.loadClass(ResourceSiluetAssetLoader::class.java.name)
            val loader = loaderClass.getConstructor(String::class.java, Set::class.java).newInstance(prefix, emptySet<Locale>())
            loaderClass.getMethod("availableLocales").invoke(loader) as Set<Locale>
        }
    }
}
