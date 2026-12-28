package com.tony.incognitall.presentation.screen.browser.components

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BrowserPrompt
import com.tony.incognitall.domain.model.BrowserPromptResponse
import com.tony.incognitall.domain.model.DateTimePromptType
import com.tony.incognitall.domain.model.DateTimePromptValue
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.ui.theme.AppDatePickerDialog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Date and time pickers for HTML inputs.
 *
 * Month and week inputs reuse the day picker: any day selects the month or week it belongs to. A
 * combined date and time input asks for the date first and then for the time.
 *
 * Picker states are created with `remember` instead of the Material `remember…State` helpers,
 * which would copy the selection into the saved instance state.
 *
 * @param prompt Input to fill in.
 * @param onResponse Receives the formatted value, an empty value to clear it, or a dismissal.
 */
@Composable
internal fun DateTimePromptDialog(
    prompt: BrowserPrompt.DateTime,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    val date = pickedDate
    if (prompt.type != DateTimePromptType.TIME && date == null) {
        DateStep(
            prompt = prompt,
            onDatePicked = { picked ->
                if (prompt.type == DateTimePromptType.DATE_TIME) {
                    pickedDate = picked
                } else {
                    val value = DateTimePromptValue.format(prompt.type, picked, LocalTime.MIDNIGHT)
                    onResponse(BrowserPromptResponse.Value(value))
                }
            },
            onResponse = onResponse,
        )
    } else {
        TimeStep(
            prompt = prompt,
            onTimePicked = { time ->
                val value = DateTimePromptValue.format(prompt.type, date ?: LocalDate.now(), time)
                onResponse(BrowserPromptResponse.Value(value))
            },
            onResponse = onResponse,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateStep(
    prompt: BrowserPrompt.DateTime,
    onDatePicked: (LocalDate) -> Unit,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val state = remember {
        val initialDate = DateTimePromptValue.dateOf(prompt.type, prompt.value)
            ?.takeIf { it.year in DatePickerDefaults.YearRange }
        DatePickerState(
            locale = locale,
            initialSelectedDateMillis = initialDate?.toUtcMillis(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    DateTimePromptValue.isSelectable(prompt, utcTimeMillis.toUtcDate())
            },
        )
    }
    AppDatePickerDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        confirmButton = {
            PromptButton(
                labelRes = R.string.browser_prompt_ok,
                enabled = state.selectedDateMillis != null,
            ) {
                state.selectedDateMillis?.let { onDatePicked(it.toUtcDate()) }
            }
        },
        dismissButton = { ClearAndCancelButtons(onResponse) },
    ) {
        WithoutSavedState {
            DatePicker(
                state = state,
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeStep(
    prompt: BrowserPrompt.DateTime,
    onTimePicked: (LocalTime) -> Unit,
    onResponse: (BrowserPromptResponse) -> Unit,
) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val state = remember {
        val initialTime = DateTimePromptValue.timeOf(prompt.type, prompt.value) ?: LocalTime.now()
        TimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = is24Hour,
        )
    }
    AppAlertDialog(
        onDismissRequest = { onResponse(BrowserPromptResponse.Dismissed) },
        title = { Text(stringResource(R.string.browser_prompt_time_title)) },
        text = {
            WithoutSavedState {
                TimePicker(
                    state = state,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = {
            PromptButton(R.string.browser_prompt_ok) {
                onTimePicked(LocalTime.of(state.hour, state.minute))
            }
        },
        dismissButton = { ClearAndCancelButtons(onResponse) },
    )
}

@Composable
private fun ClearAndCancelButtons(onResponse: (BrowserPromptResponse) -> Unit) {
    Row {
        PromptButton(R.string.browser_prompt_clear) { onResponse(BrowserPromptResponse.Value("")) }
        PromptButton(R.string.browser_prompt_cancel) {
            onResponse(BrowserPromptResponse.Dismissed)
        }
    }
}

// Material date pickers express calendar days as UTC midnights, whatever the device time zone.
private fun LocalDate.toUtcMillis(): Long =
    atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

private fun Long.toUtcDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
