package dev.siluet.render

import dev.siluet.exception.SiluetSecurityException
import dev.siluet.html.asSafeHTML
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame

class PrintableTextTest {

    private enum class Tone {
        LOUD {
            override fun toString(): String = "overridden"
        },
    }

    private class Label(private val text: String) : SiluetPrintable {
        override fun toTemplateText(): CharSequence = text
    }

    /** Both text and printable: its template text wins over its own characters. */
    private class PrintableWord(private val text: String) : CharSequence by text, SiluetPrintable {
        override fun toTemplateText(): CharSequence = "printable $text"

        override fun toString(): String = text
    }

    private class Secret {
        override fun toString(): String = "secret-value"
    }

    @Test
    fun `null gives empty text`() {
        assertEquals("", PrintableText.of(null))
    }

    @Test
    fun `numbers and booleans give their text`() {
        assertEquals("42", PrintableText.of(42))
        assertEquals("1.50", PrintableText.of(BigDecimal("1.50")))
        assertEquals("true", PrintableText.of(true))
    }

    @Test
    fun `enum gives its name`() {
        assertEquals("LOUD", PrintableText.of(Tone.LOUD))
    }

    @Test
    fun `SiluetPrintable gives its template text`() {
        assertEquals("<new>", PrintableText.of(Label("<new>")).toString())
    }

    @Test
    fun `SiluetPrintable wins over CharSequence`() {
        assertEquals("printable x", PrintableText.of(PrintableWord("x")).toString())
    }

    @Test
    fun `SafeHTML stays SafeHTML`() {
        val html = "<i></i>".asSafeHTML()

        assertSame(html, PrintableText.of(html))
    }

    @Test
    fun `other objects are rejected instead of converted with toString`() {
        val exception = assertFailsWith<SiluetSecurityException> { PrintableText.of(Secret()) }

        assertFalse(exception.message.orEmpty().contains("secret-value"), "Unexpected message: ${exception.message}")
        assertFailsWith<SiluetSecurityException> { PrintableText.of(listOf("a")) }
    }
}
