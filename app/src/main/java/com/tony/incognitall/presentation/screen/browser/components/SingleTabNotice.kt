package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.AppModalBottomSheet
import com.tony.incognitall.presentation.ui.theme.SheetScrim
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/**
 * Bottom sheet in the style of the menu, without a drag handle.
 *
 * @param onDismiss Invoked by back, a tap outside and a swipe down.
 * @param isLeaving `true` once another screen takes the place of the sheet, see [HideWhenLeaving].
 * @param content What the sheet shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserSheet(
    onDismiss: () -> Unit,
    isLeaving: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    HideWhenLeaving(sheetState, isLeaving, onDismiss)
    // The sheet draws its shape with the system density, so the radius is resolved here.
    val radius = with(LocalDensity.current) { 28.dp.toPx() }
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = radius, topEnd = radius),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = SheetScrim,
        dragHandle = null,
        content = content,
    )
}

/**
 * Explains that the active level keeps a single tab, and offers what can be done instead.
 *
 * @param text Why nothing opened and what the first action does.
 * @param actionLabel Name of the first action.
 * @param onAction Does the thing that is possible with one tab.
 * @param onChangeLevel Opens the settings page with the protection levels.
 * @param dismissLabel Name of the action that changes nothing.
 * @param onDismiss Closes the notice.
 */
@Composable
internal fun SingleTabNotice(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    onChangeLevel: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 24.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(colors.primary, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = stringResource(
                    R.string.single_tab_notice_title,
                    stringResource(R.string.settings_protection_level_maximum),
                ),
                style = MaterialTheme.typography.headlineSmall.copy(
                    lineHeight = 30.sp,
                    letterSpacing = (-0.3).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = colors.onSurface,
                modifier = Modifier
                    .padding(top = 18.dp)
                    .semantics { heading() },
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Column(
            modifier = Modifier.padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NoticeButton(actionLabel, colors.primary, colors.onPrimary, onAction)
            NoticeButton(
                stringResource(R.string.single_tab_notice_change_level),
                colors.surfaceContainerHighest,
                colors.onSurface,
                onChangeLevel,
            )
            NoticeButton(dismissLabel, colors.surfaceContainerHighest, colors.onSurface, onDismiss)
        }
    }
}

@Composable
private fun NoticeButton(label: String, container: Color, content: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}
