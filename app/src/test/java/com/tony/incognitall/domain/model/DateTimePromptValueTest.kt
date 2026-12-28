package com.tony.incognitall.domain.model

import com.google.common.truth.Truth.assertThat
import com.tony.incognitall.domain.model.DateTimePromptType.DATE
import com.tony.incognitall.domain.model.DateTimePromptType.DATE_TIME
import com.tony.incognitall.domain.model.DateTimePromptType.MONTH
import com.tony.incognitall.domain.model.DateTimePromptType.TIME
import com.tony.incognitall.domain.model.DateTimePromptType.WEEK
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Verifies conversion between calendar values and the formats HTML inputs require. */
class DateTimePromptValueTest {

    @Test
    fun `given a picked day and time when formatted then each input type gets its html format`() {
        val date = LocalDate.of(2026, 2, 9)
        val time = LocalTime.of(8, 5, 30)

        assertThat(DateTimePromptValue.format(DATE, date, time)).isEqualTo("2026-02-09")
        assertThat(DateTimePromptValue.format(MONTH, date, time)).isEqualTo("2026-02")
        assertThat(DateTimePromptValue.format(WEEK, date, time)).isEqualTo("2026-W07")
        assertThat(DateTimePromptValue.format(TIME, date, time)).isEqualTo("08:05")
        assertThat(DateTimePromptValue.format(DATE_TIME, date, time)).isEqualTo("2026-02-09T08:05")
    }

    @Test
    fun `given days around new year when formatted as weeks then the iso week year is used`() {
        val format = { date: LocalDate -> DateTimePromptValue.format(WEEK, date, LocalTime.MIDNIGHT) }

        assertThat(format(LocalDate.of(2027, 1, 1))).isEqualTo("2026-W53")
        assertThat(format(LocalDate.of(2024, 12, 30))).isEqualTo("2025-W01")
    }

    @Test
    fun `given html values when parsed then the first covered day and the time are returned`() {
        assertThat(DateTimePromptValue.dateOf(WEEK, "2026-W07")).isEqualTo(LocalDate.of(2026, 2, 9))
        assertThat(DateTimePromptValue.dateOf(MONTH, "2026-02")).isEqualTo(LocalDate.of(2026, 2, 1))
        assertThat(DateTimePromptValue.dateOf(DATE_TIME, "2026-02-09T08:05"))
            .isEqualTo(LocalDate.of(2026, 2, 9))
        assertThat(DateTimePromptValue.timeOf(TIME, "08:05:30")).isEqualTo(LocalTime.of(8, 5, 30))
    }

    @Test
    fun `given empty or invalid values when parsed then null is returned`() {
        listOf("", "not a date", "2026-13", "2026-W60").forEach { value ->
            DateTimePromptType.entries.forEach { type ->
                assertThat(DateTimePromptValue.dateOf(type, value)).isNull()
                assertThat(DateTimePromptValue.timeOf(type, value)).isNull()
            }
        }
    }

    @Test
    fun `given limits when checking days then whole boundary periods stay selectable`() {
        val months = prompt(MONTH, min = "2026-02", max = "2026-03")
        assertThat(DateTimePromptValue.isSelectable(months, LocalDate.of(2026, 1, 31))).isFalse()
        assertThat(DateTimePromptValue.isSelectable(months, LocalDate.of(2026, 3, 31))).isTrue()

        val weeks = prompt(WEEK, min = "", max = "2026-W07")
        assertThat(DateTimePromptValue.isSelectable(weeks, LocalDate.of(2026, 2, 15))).isTrue()
        assertThat(DateTimePromptValue.isSelectable(weeks, LocalDate.of(2026, 2, 16))).isFalse()
    }

    @Test
    fun `given absurd limits from a page when checking days then they are ignored`() {
        val day = LocalDate.of(2026, 2, 9)

        listOf(
            prompt(WEEK, min = "99999999999999999999-W01", max = "999999-W52"),
            prompt(MONTH, min = "", max = "+999999999-12"),
            prompt(DATE, min = "+999999999-12-31", max = "+999999999-12-31"),
        ).forEach { assertThat(DateTimePromptValue.isSelectable(it, day)).isTrue() }
    }

    private fun prompt(type: DateTimePromptType, min: String, max: String) =
        BrowserPrompt.DateTime(id = 0, type = type, value = "", minValue = min, maxValue = max)
}
