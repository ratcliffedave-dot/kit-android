@file:OptIn(kotlin.time.ExperimentalTime::class)
// The few java.time calls Kit makes, answered with kotlinx-datetime. In the real port these calls move to
// kotlinx-datetime in the shared code instead, and this file goes.
package java.time

import java.time.format.DateTimeFormatter
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

class ZoneId private constructor(internal val zone: TimeZone) {
    companion object { fun systemDefault() = ZoneId(TimeZone.currentSystemDefault()) }
}

class LocalDate internal constructor(internal val d: kotlinx.datetime.LocalDate) {
    val year get() = d.year
    val monthValue get() = d.month.number
    val dayOfMonth get() = d.day
    fun toEpochDay(): Long = d.toEpochDays()
    fun format(f: DateTimeFormatter) = f.text(kotlinx.datetime.LocalDateTime(d, kotlinx.datetime.LocalTime(0, 0)))
    override fun toString() = d.toString()
    override fun equals(other: Any?) = other is LocalDate && other.d == d
    override fun hashCode() = d.hashCode()

    companion object {
        fun ofEpochDay(day: Long) = LocalDate(kotlinx.datetime.LocalDate.fromEpochDays(day))
        fun of(y: Int, m: Int, d: Int) = LocalDate(kotlinx.datetime.LocalDate(y, m, d))
        fun now() = LocalDate(kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)
    }
}

class ZonedDateTime internal constructor(internal val t: kotlinx.datetime.LocalDateTime) {
    fun format(f: DateTimeFormatter) = f.text(t)
}

class Instant private constructor(private val i: kotlin.time.Instant) {
    fun atZone(z: ZoneId) = ZonedDateTime(i.toLocalDateTime(z.zone))
    companion object { fun ofEpochMilli(ms: Long) = Instant(kotlin.time.Instant.fromEpochMilliseconds(ms)) }
}
