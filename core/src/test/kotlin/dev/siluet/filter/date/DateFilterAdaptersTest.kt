package dev.siluet.filter.date

import dev.siluet.Siluet
import dev.siluet.SiluetConfig
import dev.siluet.exception.SiluetViewException
import dev.siluet.support.InMemorySiluetAssetLoader
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Stands in for a date type from another library, such as `kotlinx.datetime.Instant`. */
class ForeignInstant(val epochSeconds: Long) {
    override fun toString(): String = "foreign:$epochSeconds"
}

/** Stands in for a calendar date type from another library, such as `kotlinx.datetime.LocalDate`. */
class ForeignDate(val year: Int, val month: Int, val day: Int)

/**
 * The `date` filter formats java.time values, epoch numbers and ISO-8601 strings directly. Any other value is
 * passed to the engine's value adapters, asking for `ZonedDateTime`, `OffsetDateTime`, `Instant`,
 * `LocalDateTime` and `LocalDate`, in that order, so one adapter is enough to format a date type of another
 * library. `OffsetDateTime` is also formatted directly.
 */
class DateFilterAdaptersTest {

    private val utc: ZoneId = ZoneOffset.UTC

    private fun render(
        layout: String,
        value: Any?,
        zone: ZoneId = utc,
        locale: Locale = Locale.ENGLISH,
        configure: SiluetConfig.() -> Unit = {},
    ): String =
        Siluet {
            defaultLocale = Locale.ENGLISH
            configure()
        }.theme {
            assetLoader = InMemorySiluetAssetLoader(
                mapOf(
                    "templates/home.json" to """{ "layout": "main" }""",
                    "layouts/main.html" to layout,
                )
            )
        }.render("home", mapOf("value" to value)) {
            this.locale = locale
            zoneId = zone
        }

    private fun format(value: Any?, zone: ZoneId = utc, configure: SiluetConfig.() -> Unit = {}): String =
        render("""{{ value | date("yyyy-MM-dd HH:mm") }}""", value, zone, configure = configure)

    // --- OffsetDateTime is formatted directly --------------------------------------------------

    @Test
    fun `offset date time is formatted directly in the render time zone`() {
        val value = OffsetDateTime.of(2026, 11, 10, 12, 30, 0, 0, ZoneOffset.ofHours(2))

        assertEquals("2026-11-10 10:30", format(value))
        assertEquals("2026-11-10 11:30", format(value, ZoneId.of("Europe/Warsaw")))
    }

    // --- one adapter per supported target ------------------------------------------------------

    @Test
    fun `value with an adapter to Instant is formatted`() {
        val configure: SiluetConfig.() -> Unit = {
            adapter<ForeignInstant, Instant> { Instant.ofEpochSecond(it.epochSeconds) }
        }

        assertEquals("2023-11-14 22:13", format(ForeignInstant(1_700_000_000), configure = configure))
        assertEquals("2023-11-14 23:13", format(ForeignInstant(1_700_000_000), ZoneId.of("Europe/Warsaw"), configure))
    }

    @Test
    fun `value with an adapter to ZonedDateTime is formatted in the render time zone`() {
        val result = format(ForeignInstant(1_700_000_000)) {
            adapter<ForeignInstant, ZonedDateTime> {
                Instant.ofEpochSecond(it.epochSeconds).atZone(ZoneId.of("Asia/Tokyo"))
            }
        }

        assertEquals("2023-11-14 22:13", result)
    }

    @Test
    fun `value with an adapter to OffsetDateTime is formatted in the render time zone`() {
        val result = format(ForeignInstant(1_700_000_000)) {
            adapter<ForeignInstant, OffsetDateTime> {
                Instant.ofEpochSecond(it.epochSeconds).atOffset(ZoneOffset.ofHours(-5))
            }
        }

        assertEquals("2023-11-14 22:13", result)
    }

    @Test
    fun `value with an adapter to LocalDateTime is formatted`() {
        val result = format(ForeignDate(2026, 11, 10)) {
            adapter<ForeignDate, LocalDateTime> { LocalDateTime.of(it.year, it.month, it.day, 8, 15) }
        }

        assertEquals("2026-11-10 08:15", result)
    }

    @Test
    fun `value with an adapter to LocalDate is formatted at the start of the day`() {
        val result = format(ForeignDate(2026, 11, 10)) {
            adapter<ForeignDate, LocalDate> { LocalDate.of(it.year, it.month, it.day) }
        }

        assertEquals("2026-11-10 00:00", result)
    }

    @Test
    fun `adapted value works with locale-aware styles`() {
        val result = render(
            """{{ value | date("long") }}""",
            ForeignDate(2026, 11, 10),
            locale = Locale.forLanguageTag("pl"),
        ) {
            adapter<ForeignDate, LocalDate> { LocalDate.of(it.year, it.month, it.day) }
        }

        assertEquals("10 listopada 2026", result)
    }

    // --- order of targets ------------------------------------------------------------------------

    @Test
    fun `earlier target wins over registration order`() {
        val result = format(ForeignInstant(1_700_000_000)) {
            adapter<ForeignInstant, LocalDate> { LocalDate.of(2000, 1, 1) }
            adapter<ForeignInstant, Instant> { Instant.ofEpochSecond(it.epochSeconds) }
        }

        assertEquals("2023-11-14 22:13", result)
    }

    @Test
    fun `targets are asked in the order ZonedDateTime, OffsetDateTime, Instant, LocalDateTime, LocalDate`() {
        val asked = mutableListOf<String>()
        val result = format(ForeignInstant(1_700_000_000)) {
            adapter<ForeignInstant, LocalDate> { asked += "LocalDate"; LocalDate.of(2001, 2, 3) }
            adapter<ForeignInstant, LocalDateTime> { asked += "LocalDateTime"; null }
            adapter<ForeignInstant, Instant> { asked += "Instant"; null }
            adapter<ForeignInstant, OffsetDateTime> { asked += "OffsetDateTime"; null }
            adapter<ForeignInstant, ZonedDateTime> { asked += "ZonedDateTime"; null }
        }

        assertEquals("2001-02-03 00:00", result)
        assertEquals(listOf("ZonedDateTime", "OffsetDateTime", "Instant", "LocalDateTime", "LocalDate"), asked)
    }

    @Test
    fun `ZonedDateTime target wins over OffsetDateTime`() {
        val result = format(ForeignInstant(1_700_000_000)) {
            adapter<ForeignInstant, OffsetDateTime> { OffsetDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC) }
            adapter<ForeignInstant, ZonedDateTime> { Instant.ofEpochSecond(it.epochSeconds).atZone(ZoneOffset.UTC) }
        }

        assertEquals("2023-11-14 22:13", result)
    }

    // --- values formatted directly never reach adapters ----------------------------------------

    @Test
    fun `epoch number is formatted directly, not through an adapter`() {
        val calls = AtomicInteger()
        val result = format(1_700_000_000L) {
            adapter<Number, Instant> { calls.incrementAndGet(); Instant.EPOCH }
        }

        assertEquals("2023-11-14 22:13", result)
        assertEquals(0, calls.get())
    }

    @Test
    fun `java time value is formatted directly, not through an adapter`() {
        val calls = AtomicInteger()
        val result = format(LocalDate.of(2026, 11, 10)) {
            adapter<LocalDate, Instant> { calls.incrementAndGet(); Instant.EPOCH }
        }

        assertEquals("2026-11-10 00:00", result)
        assertEquals(0, calls.get())
    }

    @Test
    fun `ISO string is parsed directly, not through an adapter`() {
        val calls = AtomicInteger()
        val result = format("2026-11-10T12:00:00Z") {
            adapter<String, Instant> { calls.incrementAndGet(); Instant.EPOCH }
        }

        assertEquals("2026-11-10 12:00", result)
        assertEquals(0, calls.get())
    }

    @Test
    fun `string that is not ISO-8601 is passed to adapters`() {
        val result = format("10/11/2026") {
            adapter<String, LocalDate> {
                val (day, month, year) = it.split("/").map(String::toInt)
                LocalDate.of(year, month, day)
            }
        }

        assertEquals("2026-11-10 00:00", result)
    }

    @Test
    fun `null prints nothing without calling an adapter`() {
        val calls = AtomicInteger()
        val result = format(null) {
            adapter<Any, Instant> { calls.incrementAndGet(); Instant.EPOCH }
        }

        assertEquals("", result)
        assertEquals(0, calls.get())
    }

    // --- errors ----------------------------------------------------------------------------------

    @Test
    fun `value without an adapter fails and mentions adapters`() {
        val exception = assertFailsWith<SiluetViewException> { format(ForeignInstant(1)) }

        val message = exception.message!!
        assertTrue(
            message.startsWith("Filter 'date' failed: cannot read 'foreign:1' (ForeignInstant) as a date or time; "),
            "message was: $message"
        )
        assertTrue(message.contains("or a value with an adapter to a java.time type"), "message was: $message")
    }

    @Test
    fun `value whose adapters all return null fails like a value without an adapter`() {
        val exception = assertFailsWith<SiluetViewException> {
            format(ForeignInstant(1)) {
                adapter<ForeignInstant, Instant> { null }
                adapter<ForeignInstant, LocalDate> { null }
            }
        }

        assertTrue(
            exception.message!!.startsWith("Filter 'date' failed: cannot read 'foreign:1' (ForeignInstant) as a date or time; "),
            "message was: ${exception.message}"
        )
    }

    @Test
    fun `adapter exception is reported as a date filter error`() {
        val exception = assertFailsWith<SiluetViewException> {
            format(ForeignInstant(1)) {
                adapter<ForeignInstant, Instant> { throw IllegalStateException("clock is broken") }
            }
        }

        assertTrue(
            exception.message!!.startsWith("Filter 'date' failed: clock is broken at memory:layouts/main.html:1:"),
            "message was: ${exception.message}"
        )
    }
}
