package com.tony.incognitall.presentation.screen.settings.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.components.SwitchTrack
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/** Text of a row, in the mockup's regular 16 units. */
internal val rowTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp)

/** Explanations and values, 15 units. */
internal val paragraphStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp)

/** Second line of a row or card, 14 units. */
internal val detailStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp)

/**
 * Name of a group of rows.
 *
 * @param text The name.
 * @param modifier Modifier of the title.
 */
@Composable
fun SettingsSectionTitle(text: String, modifier: Modifier = Modifier, topPadding: Dp = 24.dp) {
    Text(
        text = text,
        style = paragraphStyle.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(top = topPadding, bottom = 2.dp)
            .semantics { heading() },
    )
}

/**
 * Explanation shown as running text.
 *
 * @param text The explanation.
 * @param modifier Modifier of the text.
 */
@Composable
fun SettingsParagraph(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = paragraphStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/**
 * Row naming a topic and its value, which usually opens a page.
 *
 * @param label Name of the topic.
 * @param modifier Modifier of the row.
 * @param icon Leading icon, if the row has one.
 * @param value Current value of the topic.
 * @param onClick Opens the page; `null` for a row that only shows a value.
 * @param isLocked `true` when the protection level owns the value; the page stays reachable.
 * @param minHeight Height of a row with one line.
 */
@Composable
fun SettingsNavigationRow(
    label: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    isLocked: Boolean = false,
    minHeight: Dp = 56.dp,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val locked = stringResource(R.string.settings_locked_state)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) Modifier.semantics(mergeDescendants = true) {}
                else Modifier
                    .minimumTouchHeight()
                    .clickable(role = Role.Button, onClick = onClick),
            )
            .heightIn(min = minHeight)
            .semantics { if (isLocked) stateDescription = locked }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) RowIcon(icon, if (isLocked) MaterialTheme.colorScheme.outline else muted)
        Text(text = label, style = rowTextStyle, modifier = Modifier.weight(1f))
        if (value != null) Text(text = value, style = paragraphStyle, color = muted)
        if (onClick != null) {
            Icon(
                painter = painterResource(if (isLocked) R.drawable.ic_lock else R.drawable.ic_fwd),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Row that is a switch as a whole.
 *
 * @param label Name of the setting.
 * @param checked Current value.
 * @param onToggle Flips the value.
 * @param modifier Modifier of the row.
 * @param icon Leading icon, if the row has one.
 * @param supporting Second line saying what the value does.
 * @param enabled `false` while the value cannot be changed.
 * @param isCard `true` for the main switch of a page, drawn as a card.
 */
@Composable
fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    supporting: String? = null,
    enabled: Boolean = true,
    isCard: Boolean = false,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val card = if (isCard) {
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(
                min = when {
                    isCard -> 76.dp
                    supporting == null -> 54.dp
                    else -> 72.dp
                },
            )
            .then(card)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .padding(
                horizontal = if (isCard) 18.dp else 0.dp,
                vertical = if (isCard) 14.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (icon != null) RowIcon(icon, muted)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = if (isCard) {
                    rowTextStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    rowTextStyle
                },
            )
            if (supporting != null) Text(text = supporting, style = detailStyle, color = muted)
        }
        SwitchTrack(checked = checked)
    }
}

@Composable
private fun RowIcon(@DrawableRes icon: Int, tint: androidx.compose.ui.graphics.Color) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp),
    )
}
