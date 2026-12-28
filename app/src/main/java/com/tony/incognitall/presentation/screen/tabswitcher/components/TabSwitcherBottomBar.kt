package com.tony.incognitall.presentation.screen.tabswitcher.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.browser.components.WipeButton
import com.tony.incognitall.presentation.ui.theme.CappedFontScale

/**
 * Bar of the tab list: search, back to the page, wipe and new tab. It lies where the browser's bar
 * is, with Wipe on the same pixels, and fades in over it as [opacity] goes from 0 to 1.
 *
 * Until it is fully shown, only Wipe takes taps: the other controls lie over different ones of the
 * browser's bar, which the user still sees.
 *
 * @param isNewTabLocked Whether the active level keeps one tab, which a lock on the button shows.
 * @param onRestingHeightChange Receives the height in pixels that the bar has without a keyboard,
 * which is the height of the browser's one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TabSwitcherBottomBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onNewTab: () -> Unit,
    onWipe: () -> Unit,
    modifier: Modifier = Modifier,
    isNewTabLocked: Boolean = false,
    opacity: () -> Float = { 1f },
    onRestingHeightChange: (Int) -> Unit = {},
) {
    // The bar rises above the keyboard while the list is being searched.
    // The insets match those of the browser's bar, or Wipe would not stay still.
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.ime)
        .asPaddingValues()
        .calculateBottomPadding()
    val navigationInset = WindowInsets.navigationBarsIgnoringVisibility
        .asPaddingValues()
        .calculateBottomPadding()
    val bottomPadding = max(20.dp, bottomInset + 4.dp)
    val keyboardPadding = bottomPadding - max(20.dp, navigationInset + 4.dp)
    val density = LocalDensity.current
    val inert = Modifier.ignoreTapsUnless { opacity() >= 1f }
    val sideInsets = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal)
    CappedFontScale {
        Column(
            modifier = modifier
                .onSizeChanged {
                    onRestingHeightChange(it.height - with(density) { keyboardPadding.roundToPx() })
                }
                .graphicsLayer { alpha = opacity() }
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .windowInsetsPadding(sideInsets)
                .padding(
                    start = 12.dp,
                    top = 12.dp,
                    end = 12.dp,
                    bottom = bottomPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabSwitcherSearchBar(query = query, onQueryChange = onQueryChange, modifier = inert)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton(
                    iconRes = R.drawable.ic_back,
                    contentDescription = stringResource(R.string.tab_switcher_back_content_description),
                    onClick = onBack,
                    modifier = inert,
                )
                WipeButton(onWipe = onWipe)
                BarButton(
                    iconRes = R.drawable.ic_plus,
                    contentDescription = if (isNewTabLocked) {
                        stringResource(
                            R.string.tab_switcher_new_tab_locked_content_description,
                            stringResource(R.string.settings_protection_level_maximum),
                        )
                    } else {
                        stringResource(R.string.tab_switcher_new_tab_content_description)
                    },
                    onClick = onNewTab,
                    modifier = inert,
                    isLocked = isNewTabLocked,
                )
            }
        }
    }
}

/** Keeps touches from the control and its content while [isLive] is false. */
private fun Modifier.ignoreTapsUnless(isLive: () -> Boolean): Modifier = pointerInput(isLive) {
    awaitPointerEventScope {
        while (true) {
            // Before the control and its children see them.
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (!isLive()) event.changes.forEach { it.consume() }
        }
    }
}

@Composable
private fun BarButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier,
    isLocked: Boolean = false,
) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (isLocked) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(24.dp),
            )
            if (isLocked) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp),
                )
            }
        }
    }
}
