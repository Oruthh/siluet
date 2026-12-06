package dev.siluet.filter.string

import dev.siluet.filter.DeclaredFilter
import dev.siluet.adapter.ValueAdapters
import dev.siluet.render.RenderContext
import dev.siluet.render.attribute.RenderAttributes
import org.junit.jupiter.api.Test
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.assertEquals

/**
 * `truncate(n)` keeps at most `n` characters as the reader sees them (grapheme clusters),
 * so it never splits an emoji or separates a letter from its combining marks.
 */
class TruncateFilterGraphemeTest {

    private val filter = DeclaredFilter("truncate", TruncateFilter(), "Siluet")

    private fun truncate(value: String, length: Int, locale: Locale = Locale.ENGLISH): Any? =
        filter.apply(value, listOf(length), emptyMap(), RenderContext(
            locale = locale,
            zoneId = ZoneOffset.UTC,
            attributes = RenderAttributes.EMPTY,
            adapters = ValueAdapters.EMPTY
        ))

    // --- emoji -----------------------------------------------------------------------------------

    @Test
    fun `emoji outside the basic plane is not split`() {
        assertEquals("😀", truncate("😀😀😀", 1))
        assertEquals("😀😀", truncate("😀😀😀", 2))
    }

    @Test
    fun `zwj sequence counts as one character`() {
        val technologist = "👩‍💻"

        assertEquals(technologist, truncate(technologist.repeat(3), 1))
        assertEquals(technologist.repeat(2), truncate(technologist.repeat(3), 2))
    }

    @Test
    fun `family zwj sequence counts as one character`() {
        val family = "👨‍👩‍👧‍👦"

        assertEquals(family, truncate("$family!", 1))
    }

    @Test
    fun `flag counts as one character`() {
        assertEquals("🇵🇱", truncate("🇵🇱🇩🇪🇫🇷", 1))
        assertEquals("🇵🇱🇩🇪", truncate("🇵🇱🇩🇪🇫🇷", 2))
    }

    @Test
    fun `emoji with a skin tone modifier counts as one character`() {
        val thumbsUp = "👍🏽"

        assertEquals(thumbsUp, truncate(thumbsUp.repeat(2), 1))
    }

    @Test
    fun `emoji with a variation selector counts as one character`() {
        val heart = "❤️"

        assertEquals(heart, truncate("${heart}ab", 1))
    }

    @Test
    fun `keycap sequence counts as one character`() {
        val keycapOne = "1️⃣"

        assertEquals(keycapOne, truncate("${keycapOne}2", 1))
    }

    // --- combining marks -------------------------------------------------------------------------

    @Test
    fun `letter keeps its combining accent`() {
        val eAcute = "é"

        assertEquals(eAcute, truncate("${eAcute}${eAcute}x", 1))
    }

    @Test
    fun `vietnamese letter keeps all its combining marks`() {
        val eDotCircumflex = "ệ"

        assertEquals("Vi$eDotCircumflex", truncate("Vi${eDotCircumflex}t Nam", 3, Locale.forLanguageTag("vi")))
    }

    @Test
    fun `hindi consonant keeps its vowel sign`() {
        val ki = "कि"

        assertEquals(ki, truncate("${ki}ताब", 1, Locale.forLanguageTag("hi")))
    }

    @Test
    fun `korean syllable written with jamo counts as one character`() {
        val han = "한"

        assertEquals(han, truncate("${han}글", 1, Locale.KOREAN))
    }

    // --- counting --------------------------------------------------------------------------------

    @Test
    fun `length counts characters as the reader sees them`() {
        val text = "a👩‍💻b🇵🇱c"

        assertEquals("a👩‍💻b🇵🇱", truncate(text, 4))
        assertEquals(text, truncate(text, 5))
        assertEquals(text, truncate(text, 50))
    }

    @Test
    fun `zero length gives an empty string`() {
        assertEquals("", truncate("👩‍💻abc", 0))
    }

    @Test
    fun `empty string stays empty`() {
        assertEquals("", truncate("", 3))
    }

    @Test
    fun `crlf counts as one character`() {
        assertEquals("a\r\n", truncate("a\r\nb", 2))
    }

    @Test
    fun `plain ascii text is truncated as before`() {
        assertEquals("Hello", truncate("Hello world", 5))
        assertEquals("Hello world", truncate("Hello world", 11))
        assertEquals("Hello world", truncate("Hello world", 100))
    }
}
