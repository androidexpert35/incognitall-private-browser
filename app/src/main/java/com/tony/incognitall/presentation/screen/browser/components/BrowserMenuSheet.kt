package com.tony.incognitall.presentation.screen.browser.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.TextSize
import com.tony.incognitall.presentation.screen.components.SwitchTrack
import com.tony.incognitall.presentation.ui.theme.AppModalBottomSheet
import com.tony.incognitall.presentation.ui.theme.DisabledIcon
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.SheetScrim
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

private val RowShape = RoundedCornerShape(12.dp)

/**
 * What the browser menu shows.
 *
 * @property hasPage `false` on a blank tab, where the actions on a page are disabled.
 * @property canGoBack Whether the tab has a step to go back to.
 * @property canGoForward Whether the tab has a step to go forward to.
 * @property isDesktopSite `true` while the tab asks for desktop pages.
 * @property textSizePercent Text size of all pages.
 * @property canReopenClosedTab Whether a closed tab can be opened again, or `null` to leave the
 *           entry out because the level remembers no closed tabs.
 */
@Immutable
data class BrowserMenuModel(
    val hasPage: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopSite: Boolean = false,
    val textSizePercent: Int = TextSize.DEFAULT,
    val canReopenClosedTab: Boolean? = null,
)

/**
 * Actions of the browser menu. Each one that leaves the menu also closes it.
 *
 * @property onBack Goes one step back in the tab.
 * @property onForward Goes one step forward in the tab.
 * @property onReload Loads the page again.
 * @property onFindInPage Opens the bar that looks for text in the page.
 * @property onDesktopSiteChanged Switches the tab between desktop and mobile pages. The menu stays open.
 * @property onTextSizeStepped Makes the text larger (`true`) or smaller. The menu stays open.
 * @property onReopenClosedTab Opens the page of the tab closed last again.
 * @property onOpenSettings Opens the settings.
 */
@Immutable
data class BrowserMenuActions(
    val onBack: () -> Unit,
    val onForward: () -> Unit,
    val onReload: () -> Unit,
    val onFindInPage: () -> Unit,
    val onDesktopSiteChanged: (Boolean) -> Unit,
    val onTextSizeStepped: (larger: Boolean) -> Unit,
    val onReopenClosedTab: () -> Unit,
    val onOpenSettings: () -> Unit,
)

/**
 * Bottom sheet with the actions on the page and the way to the settings.
 *
 * @param model What the menu shows.
 * @param actions Invoked by the entries.
 * @param onDismiss Invoked by back, a tap outside and a swipe down.
 * @param isLeaving `true` once another screen takes the place of the menu, see [HideWhenLeaving].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserMenuSheet(
    model: BrowserMenuModel,
    actions: BrowserMenuActions,
    onDismiss: () -> Unit,
    isLeaving: Boolean = false,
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
    ) {
        BrowserMenu(model = model, actions = actions)
    }
}

/**
 * Slides a sheet down while another screen takes its place, then reports it gone. Also reports it
 * when the slide is cut short, so that the sheet never stays over that screen.
 *
 * @param sheetState State of the sheet.
 * @param isLeaving `true` once the sheet has to go.
 * @param onGone Removes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HideWhenLeaving(sheetState: SheetState, isLeaving: Boolean, onGone: () -> Unit) {
    val currentOnGone by rememberUpdatedState(onGone)
    LaunchedEffect(isLeaving) {
        if (isLeaving) {
            try {
                sheetState.hide()
            } finally {
                currentOnGone()
            }
        }
    }
}

/** Content of [BrowserMenuSheet]. */
@Composable
fun BrowserMenu(
    model: BrowserMenuModel,
    actions: BrowserMenuActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
    ) {
        NavigationTiles(model = model, actions = actions)
        MenuRow(
            iconRes = R.drawable.ic_search,
            label = stringResource(R.string.browser_menu_find_in_page),
            enabled = model.hasPage,
            onClick = actions.onFindInPage,
            modifier = Modifier.padding(top = 12.dp),
        )
        MenuRowLayout(
            iconRes = R.drawable.ic_desk,
            label = stringResource(R.string.browser_menu_desktop_site),
            enabled = true,
            modifier = Modifier
                .clip(RowShape)
                .toggleable(
                    value = model.isDesktopSite,
                    role = Role.Switch,
                    onValueChange = actions.onDesktopSiteChanged,
                ),
        ) {
            SwitchTrack(checked = model.isDesktopSite)
        }
        TextSizeRow(percent = model.textSizePercent, onStep = actions.onTextSizeStepped)
        model.canReopenClosedTab?.let { canReopen ->
            MenuRow(
                iconRes = R.drawable.ic_undo,
                label = stringResource(R.string.browser_menu_reopen_closed_tab),
                enabled = canReopen,
                onClick = actions.onReopenClosedTab,
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        MenuRow(
            iconRes = R.drawable.ic_gear,
            label = stringResource(R.string.settings_title),
            onClick = actions.onOpenSettings,
        )
    }
}

/** The three actions on the history of the tab, side by side. */
@Composable
private fun NavigationTiles(model: BrowserMenuModel, actions: BrowserMenuActions) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        NavigationTile(
            iconRes = R.drawable.ic_back,
            label = stringResource(R.string.browser_menu_back),
            enabled = model.canGoBack,
            onClick = actions.onBack,
            modifier = tile,
        )
        NavigationTile(
            iconRes = R.drawable.ic_fwd,
            label = stringResource(R.string.browser_menu_forward),
            enabled = model.canGoForward,
            onClick = actions.onForward,
            modifier = tile,
        )
        NavigationTile(
            iconRes = R.drawable.ic_reload,
            label = stringResource(R.string.browser_menu_reload),
            enabled = model.hasPage,
            onClick = actions.onReload,
            modifier = tile,
        )
    }
}

@Composable
private fun NavigationTile(
    @DrawableRes iconRes: Int,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurface else DisabledIcon
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            color = color,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun MenuRow(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MenuRowLayout(
        iconRes = iconRes,
        label = label,
        enabled = enabled,
        modifier = modifier
            .clip(RowShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}

/** A menu entry: icon, label and an optional [trailing] control. */
@Composable
private fun MenuRowLayout(
    @DrawableRes iconRes: Int,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val iconColor = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else DisabledIcon
    val textColor: Color = if (enabled) MaterialTheme.colorScheme.onSurface else DisabledIcon
    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(min = 54.dp)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun TextSizeRow(percent: Int, onStep: (larger: Boolean) -> Unit) {
    MenuRowLayout(
        iconRes = R.drawable.ic_text,
        label = stringResource(R.string.browser_menu_text_size),
        enabled = true,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextSizeButton(
                symbolRes = R.string.browser_menu_text_smaller_symbol,
                descriptionRes = R.string.browser_menu_text_smaller,
                enabled = percent > TextSize.MIN,
                onClick = { onStep(false) },
            )
            Text(
                text = stringResource(R.string.browser_menu_text_percent, percent),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                textAlign = TextAlign.Center,
                softWrap = false,
                modifier = Modifier
                    .widthIn(min = 54.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            TextSizeButton(
                symbolRes = R.string.browser_menu_text_larger_symbol,
                descriptionRes = R.string.browser_menu_text_larger,
                enabled = percent < TextSize.MAX,
                onClick = { onStep(true) },
            )
        }
    }
}

@Composable
private fun TextSizeButton(
    @StringRes symbolRes: Int,
    @StringRes descriptionRes: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(descriptionRes)
    Box(
        // Compose extends the touch area to 48 real dp; nothing else in the row can be tapped.
        modifier = Modifier
            .size(width = 48.dp, height = 44.dp)
            .clip(RowShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(symbolRes),
            color = if (enabled) MaterialTheme.colorScheme.onSurface else DisabledIcon,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Preview(widthDp = 390)
@Composable
private fun BrowserMenuPreview() {
    IncognitAllPrivateBrowserTheme {
        BrowserMenu(
            model = BrowserMenuModel(hasPage = true, canGoBack = true, canReopenClosedTab = true),
            actions = BrowserMenuActions(
                onBack = {},
                onForward = {},
                onReload = {},
                onFindInPage = {},
                onDesktopSiteChanged = {},
                onTextSizeStepped = {},
                onReopenClosedTab = {},
                onOpenSettings = {},
            ),
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        )
    }
}
