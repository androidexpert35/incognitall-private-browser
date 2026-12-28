package com.tony.incognitall.presentation.screen.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/**
 * One option of an exclusive choice. Put the cards of a choice in a `selectableGroup`.
 *
 * @param title Name of the option.
 * @param selected `true` for the option in use.
 * @param onClick Chooses the option.
 * @param modifier Modifier of the card.
 * @param description What the option does.
 * @param badge Short label next to the title.
 * @param enabled `false` when the choice cannot be changed here.
 */
@Composable
fun ChoiceCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    badge: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val border = BorderStroke(2.dp, if (selected) colors.primary else Color.Transparent)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(if (selected) colors.surfaceContainerHighest else colors.surfaceContainerLow)
            .border(border, shape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            // The mockup's padding is inside its border of 2.
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = rowTextStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = if (enabled || selected) colors.onSurface else colors.outline,
                )
                if (badge != null) ChoiceBadge(badge)
            }
            if (description != null) {
                Text(
                    text = description,
                    style = detailStyle.copy(lineHeight = 20.sp),
                    color = if (enabled || selected) colors.onSurfaceVariant else colors.outline,
                )
            }
        }
        Box(Modifier.size(22.dp)) {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * Small label that marks an option, for example the recommended one.
 *
 * @param text The label.
 */
@Composable
fun ChoiceBadge(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = text,
        style = detailStyle.copy(fontWeight = FontWeight.SemiBold),
        color = colors.onPrimary,
        modifier = Modifier
            .background(colors.primary, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
