package dev.siluet.ktor

import dev.siluet.Siluet
import dev.siluet.ktor.support.InMemoryAssetLoader
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Test
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.fail

/**
 * Installing [SiluetKtor] fails with an [IllegalArgumentException] when the application starts if the engine is
 * missing, if neither or both of `theme` and the pair `themeKey` / `themeFactory` are set, if only one of the pair is
 * set, or if `maxThemes` is not positive.
 */
class SiluetKtorConfigTest {

    private val siluet = Siluet { defaultLocale = Locale.ENGLISH }

    private val theme = siluet.theme { assetLoader = InMemoryAssetLoader(emptyMap()) }

    /** Starts an application with [SiluetKtor] configured by [configure] and returns the message of the failure. */
    private fun installFailure(configure: SiluetKtorConfig.() -> Unit): String {
        val error = assertFails {
            testApplication {
                install(SiluetKtor, configure)
                startApplication()
            }
        }

        return generateSequence(error) { it.cause }
            .filterIsInstance<IllegalArgumentException>()
            .firstOrNull()
            ?.message
            ?: fail("Expected an IllegalArgumentException, but was: $error")
    }

    @Test
    fun `engine is required`() {
        assertEquals(
            "SiluetKtor: 'engine' is required.",
            installFailure { theme = this@SiluetKtorConfigTest.theme }
        )
    }

    @Test
    fun `a theme or a theme key with a factory is required`() {
        assertEquals(
            "SiluetKtor: set 'theme', or 'themeKey' together with 'themeFactory'.",
            installFailure { engine = siluet }
        )
    }

    @Test
    fun `theme key without a factory fails`() {
        assertEquals(
            "SiluetKtor: set 'theme', or 'themeKey' together with 'themeFactory'.",
            installFailure {
                engine = siluet
                themeKey { "a" }
            }
        )
    }

    @Test
    fun `factory without a theme key fails`() {
        assertEquals(
            "SiluetKtor: set 'theme', or 'themeKey' together with 'themeFactory'.",
            installFailure {
                engine = siluet
                themeFactory { _, _ -> this@SiluetKtorConfigTest.theme }
            }
        )
    }

    @Test
    fun `theme together with a theme key fails`() {
        assertEquals(
            "SiluetKtor: set either 'theme' or 'themeKey' with 'themeFactory', not both.",
            installFailure {
                engine = siluet
                theme = this@SiluetKtorConfigTest.theme
                themeKey { "a" }
                themeFactory { _, _ -> this@SiluetKtorConfigTest.theme }
            }
        )
    }

    @Test
    fun `maxThemes must be positive`() {
        assertEquals(
            "SiluetKtor: 'maxThemes' must be positive, was 0.",
            installFailure {
                engine = siluet
                theme = this@SiluetKtorConfigTest.theme
                maxThemes = 0
            }
        )
    }
}
