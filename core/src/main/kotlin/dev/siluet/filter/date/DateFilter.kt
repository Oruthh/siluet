package dev.siluet.filter.date

import dev.siluet.declaration.Args
import dev.siluet.declaration.type
import dev.siluet.filter.SiluetFilter
import dev.siluet.render.RenderContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal class DateFilter : SiluetFilter<Any>(
    type<ZonedDateTime>(),
    type<OffsetDateTime>(),
    type<Instant>(),
    type<LocalDateTime>(),
    type<LocalDate>(),
    type<Number>(),
    type<String>(),
) {
    private val pattern = positional<String>("pattern", "yyyy-MM-dd HH:mm")

    override fun apply(value: Any, args: Args, renderContext: RenderContext): Any? {
        val zdt = DateConverter.toZonedDateTime(value, renderContext.zoneId)
            ?: rejectValue(
                "cannot read '$value' (${value::class.simpleName}) as a date or time; " +
                        "expected a java.time value, epoch seconds/millis, an ISO-8601 string or a value with an adapter to a java.time type"
            )

        val pattern = args[pattern]

        val formatter = when (pattern) {
            "short"  -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            "medium" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            "long"   -> DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
            "full"   -> DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
            "shortDateTime" -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            "mediumDateTime" -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
            "longDateTime" -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG)
            "fullDateTime" -> DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL)
            "iso"           -> DateTimeFormatter.ISO_OFFSET_DATE_TIME
            else -> try {
                DateTimeFormatter.ofPattern(pattern)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("invalid date pattern '$pattern': ${e.message}", e)
            }
        }.withLocale(renderContext.locale)

        return formatter.format(zdt)
    }
}
