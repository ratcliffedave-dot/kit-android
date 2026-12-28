package java.time.format

import java.util.Locale
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

/** The patterns Kit uses: EEE, d, MMM, HH and mm. Anything else stops with an error rather than showing wrong text. */
class DateTimeFormatter private constructor(private val pattern: String) {
    internal fun text(t: LocalDateTime): String = Regex("[A-Za-z]+").replace(pattern) { m ->
        when (m.value) {
            "EEE" -> listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[t.dayOfWeek.isoDayNumber - 1]
            "d" -> t.day.toString()
            "MMM" -> listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sept", "Oct", "Nov", "Dec")[t.month.number - 1]
            "HH" -> t.hour.toString().padStart(2, '0')
            "mm" -> t.minute.toString().padStart(2, '0')
            else -> error("Date pattern not supported: ${m.value}")
        }
    }
    companion object { fun ofPattern(p: String, @Suppress("UNUSED_PARAMETER") l: Locale = Locale.UK) = DateTimeFormatter(p) }
}
