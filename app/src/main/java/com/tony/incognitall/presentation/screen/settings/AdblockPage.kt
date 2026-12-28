package com.tony.incognitall.presentation.screen.settings

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BlocklistKey
import com.tony.incognitall.domain.model.BlocklistMeta
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.screen.settings.components.LockedByLevelNote
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsSectionTitle
import com.tony.incognitall.presentation.screen.settings.components.SettingsSwitchRow
import com.tony.incognitall.presentation.screen.settings.components.detailStyle
import com.tony.incognitall.presentation.screen.settings.components.rowTextStyle
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiState
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Switches ad blocking and shows the state of its filter lists.
 *
 * @param state Current settings.
 * @param onEvent Sends a user intent.
 */
@Composable
fun AdblockPage(state: SettingsUiState, onEvent: (SettingsUiEvent) -> Unit) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    // A result is news only to who was here when it came.
    DisposableEffect(Unit) {
        currentOnEvent(SettingsUiEvent.ListsStatusDismissed)
        onDispose { currentOnEvent(SettingsUiEvent.ListsStatusDismissed) }
    }

    SettingsPageScaffold(
        title = stringResource(R.string.settings_adblock_toggle_headline),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        if (state.isAdblockLocked) {
            LockedByLevelNote(
                level = state.protectionLevel,
                onChangeLevel = { onEvent(SettingsUiEvent.PageRequested(SettingsPage.LEVEL)) },
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        SettingsSwitchRow(
            label = stringResource(R.string.settings_adblock_switch),
            supporting = stringResource(
                if (state.isAdblockEnabled) R.string.settings_adblock_on_detail
                else R.string.settings_adblock_off_detail,
            ),
            checked = state.isAdblockEnabled,
            enabled = !state.isAdblockLocked,
            isCard = true,
            onToggle = { onEvent(SettingsUiEvent.AdblockToggled) },
        )
        SettingsSectionTitle(stringResource(R.string.settings_section_filter_lists))
        state.blocklistMeta.forEach { meta -> FilterListRow(meta) }
        UpdateButton(
            isUpdating = state.isUpdatingLists,
            onClick = { onEvent(SettingsUiEvent.UpdateListsRequested) },
        )
        Text(
            text = state.listsStatus.orEmpty(),
            style = detailStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun FilterListRow(meta: BlocklistMeta) {
    val locale = LocalConfiguration.current.locales[0]
    val updated = if (meta.lastUpdated > 0L) {
        stringResource(R.string.settings_list_updated_on, shortDate(meta.lastUpdated, locale))
    } else {
        stringResource(R.string.settings_list_never_updated)
    }
    val detail = if (meta.isLoaded) {
        stringResource(
            R.string.settings_list_loaded,
            NumberFormat.getIntegerInstance(locale).format(meta.ruleCount),
            updated,
        )
    } else {
        stringResource(R.string.settings_list_not_loaded, updated)
    }
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Text(text = stringResource(listName(meta.key)), style = rowTextStyle)
            Text(
                text = detail,
                style = detailStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Day and month, with the year once it is no longer this one. */
private fun shortDate(millis: Long, locale: Locale): String {
    val year = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
    val skeleton = if (year == Calendar.getInstance().get(Calendar.YEAR)) "dMMM" else "dMMMy"
    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
    return SimpleDateFormat(pattern, locale).format(Date(millis))
}

@Composable
private fun UpdateButton(isUpdating: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = !isUpdating,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.surfaceContainerHighest,
            contentColor = colors.primary,
            disabledContainerColor = colors.surfaceContainerHighest,
            disabledContentColor = colors.outline,
        ),
        modifier = Modifier
            .padding(top = 20.dp)
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(min = 52.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isUpdating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = colors.primary,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_reload),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = stringResource(R.string.settings_blocklist_update_button),
                style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@StringRes
private fun listName(key: String): Int = when (key) {
    BlocklistKey.EASYLIST -> R.string.blocklist_name_easylist
    BlocklistKey.EASYPRIVACY -> R.string.blocklist_name_easyprivacy
    BlocklistKey.ISTILLDONTCARE_COOKIE -> R.string.blocklist_name_istilldontcare
    BlocklistKey.EASYLIST_COOKIE -> R.string.blocklist_name_easylist_cookie
    else -> R.string.blocklist_name_unknown
}
