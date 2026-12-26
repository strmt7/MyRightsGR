package gr.myrights.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

private val isoDay = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
private val localDay = Regex("[0-9]{1,2}/[0-9]{1,2}/[0-9]{4}")
private val dayFirst = DateTimeFormatter.ofPattern("d/M/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
private val paddedDay = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT)

/** Day-first in both languages. Continue accepting the ISO dates in existing cases. */
internal fun canonicalDate(raw: String): String? {
    val format = when {
        isoDay.matches(raw) -> DateTimeFormatter.ISO_LOCAL_DATE
        localDay.matches(raw) -> dayFirst
        else -> return null
    }
    return try {
        LocalDate.parse(raw, format).takeIf { it.year in 1..9999 }?.toString()
    } catch (_: DateTimeParseException) {
        null
    }
}

internal fun validDate(value: String) = isoDay.matches(value) && canonicalDate(value) != null

/** Civil dates never shift. Only timestamped events are shown in the device time zone. */
internal fun displayDate(raw: String, greek: Boolean): String {
    val day = try {
        if ('T' in raw) Instant.parse(raw).atZone(ZoneId.systemDefault()).toLocalDate()
        else LocalDate.parse(raw)
    } catch (_: DateTimeParseException) {
        return raw
    }
    return day.format(if (greek) dayFirst else paddedDay)
}
