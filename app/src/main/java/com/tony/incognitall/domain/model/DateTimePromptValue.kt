package com.tony.incognitall.domain.model

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

/** Converts between HTML date and time input values and calendar types. */
object DateTimePromptValue {

    private val weekPattern = Regex("""(\d{4,6})-W(\d{2})""")

    /** Last year HTML dates can express; pages control these values, so larger ones are ignored. */
    private const val MAX_HTML_YEAR = 275_760

    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    /**
     * @param type Kind of input [value] belongs to.
     * @param value HTML value, for example `2026-W07`.
     * @return The first day [value] covers, or `null` when it is empty, invalid, or has no date.
     */
    fun dateOf(type: DateTimePromptType, value: String): LocalDate? = parseOrNull {
        when (type) {
            DateTimePromptType.DATE -> LocalDate.parse(value)
            DateTimePromptType.MONTH -> YearMonth.parse(value).atDay(1)
            DateTimePromptType.WEEK -> weekPattern.matchEntire(value)?.destructured
                ?.let { (year, week) -> firstDayOfWeek(year.toLong(), week.toLong()) }
            DateTimePromptType.DATE_TIME -> LocalDateTime.parse(value).toLocalDate()
            DateTimePromptType.TIME -> null
        }?.takeIf { it.year <= MAX_HTML_YEAR }
    }

    /**
     * @param type Kind of input [value] belongs to.
     * @param value HTML value, for example `09:30`.
     * @return The time in [value], or `null` when it is empty, invalid, or has no time.
     */
    fun timeOf(type: DateTimePromptType, value: String): LocalTime? = parseOrNull {
        when (type) {
            DateTimePromptType.TIME -> LocalTime.parse(value)
            DateTimePromptType.DATE_TIME -> LocalDateTime.parse(value).toLocalTime()
            else -> null
        }
    }

    /**
     * @param prompt Input whose limits apply.
     * @param date Day the user may pick.
     * @return `true` when [date] falls in a day, week, or month the page accepts.
     */
    fun isSelectable(prompt: BrowserPrompt.DateTime, date: LocalDate): Boolean {
        val earliest = dateOf(prompt.type, prompt.minValue)
        val latest = dateOf(prompt.type, prompt.maxValue)?.let { start ->
            when (prompt.type) {
                DateTimePromptType.MONTH -> start.plusMonths(1).minusDays(1)
                DateTimePromptType.WEEK -> start.plusDays(6)
                else -> start
            }
        }
        return (earliest == null || !date.isBefore(earliest)) &&
                (latest == null || !date.isAfter(latest))
    }

    /**
     * @param type Kind of value the page expects.
     * @param date Selected day; ignored by [DateTimePromptType.TIME].
     * @param time Selected time; used only by types that include one.
     * @return The selection in the format the HTML input expects.
     */
    fun format(type: DateTimePromptType, date: LocalDate, time: LocalTime): String = when (type) {
        DateTimePromptType.DATE -> date.toString()
        DateTimePromptType.MONTH -> YearMonth.from(date).toString()
        DateTimePromptType.WEEK -> "%04d-W%02d".format(
            Locale.ROOT,
            date.get(IsoFields.WEEK_BASED_YEAR),
            date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
        )
        DateTimePromptType.TIME -> time.format(timeFormat)
        DateTimePromptType.DATE_TIME -> "${date}T${time.format(timeFormat)}"
    }

    // 4 January always belongs to the first ISO week, so it is a safe anchor for week arithmetic.
    private fun firstDayOfWeek(year: Long, week: Long): LocalDate =
        LocalDate.of(year.toInt(), 1, 4)
            .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week)
            .with(DayOfWeek.MONDAY)

    private fun <T> parseOrNull(parse: () -> T?): T? = try {
        parse()
    } catch (_: DateTimeException) {
        null
    }
}
