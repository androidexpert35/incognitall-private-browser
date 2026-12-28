package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.CappedFontScale
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.viewmodel.browser.BrowserIntent
import com.tony.incognitall.presentation.viewmodel.browser.BrowserUiState

internal val ChromePadding = 12.dp

/** Space below the buttons on the mockup; it holds the gesture handle. */
internal val ChromeBottomPadding = 20.dp

/** Least distance between the buttons and the system's navigation buttons. */
internal val NavigationSpacing = 4.dp

/**
 * All browser controls in one bar at the bottom: the address row, then home, favourites, wipe,
 * tabs and menu. Its height does not depend on the page state, because Gecko lays out pages around it.
 *
 * @param state Screen state produced by the browser ViewModel.
 * @param navigationInset Height of the system navigation area, which the bar extends behind.
 * @param onIntent Single dispatcher for the browser actions.
 * @param onShowTabSwitcher Opens the tab switcher.
 * @param onOpenFavourites Opens the favourites.
 * @param onOpenMenu Opens the browser menu.
 * @param sideInsets Display cutout or navigation bar beside the controls in landscape.
 */
@Composable
internal fun BrowserBottomChrome(
    state: BrowserUiState,
    navigationInset: Dp,
    onIntent: (BrowserIntent) -> Unit,
    onShowTabSwitcher: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
    sideInsets: WindowInsets = WindowInsets(0),
) {
    CappedFontScale {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer)
                // Taps between the controls must not reach the page behind the bar.
                .pointerInput(Unit) {},
        ) {
            Column(
                modifier = Modifier
                    .windowInsetsPadding(sideInsets)
                    .padding(
                        start = ChromePadding,
                        top = ChromePadding,
                        end = ChromePadding,
                        bottom = max(ChromeBottomPadding, navigationInset + NavigationSpacing),
                    ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrowserAddressBar(
                    text = state.addressBarText,
                    isFocused = state.isAddressBarFocused,
                    isLoading = state.isLoading,
                    hasPage = state.url.isNotBlank(),
                    protectionState = state.protectionState,
                    protectionLevel = state.protectionLevel,
                    onIntent = onIntent,
                )
                BrowserActionRow(
                    state = state,
                    onIntent = onIntent,
                    onShowTabSwitcher = onShowTabSwitcher,
                    onOpenFavourites = onOpenFavourites,
                    onOpenMenu = onOpenMenu,
                )
            }
            if (state.isLoading) {
                PageLoadProgress(state.progress)
            }
        }
    }
}

@Composable
private fun BrowserActionRow(
    state: BrowserUiState,
    onIntent: (BrowserIntent) -> Unit,
    onShowTabSwitcher: () -> Unit,
    onOpenFavourites: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionButton(
            iconRes = R.drawable.ic_home,
            contentDescription = stringResource(R.string.browser_home_content_description),
            onClick = { onIntent(BrowserIntent.GoHome) },
            isSelected = !state.hasPage && state.url.isBlank(),
        )
        ActionButton(
            iconRes = if (state.isFavourite) R.drawable.ic_star_filled else R.drawable.ic_star,
            contentDescription = stringResource(
                if (state.isFavourite) {
                    R.string.favourites_page_saved_content_description
                } else {
                    R.string.favourites_title
                },
            ),
            onClick = onOpenFavourites,
            isSelected = state.isFavourite,
        )
        WipeButton(onWipe = { onIntent(BrowserIntent.PanicClose) })
        TabsButton(count = state.tabManagerState.tabCount, onClick = onShowTabSwitcher)
        ActionButton(
            iconRes = R.drawable.ic_menu,
            contentDescription = stringResource(R.string.browser_more_options_content_description),
            onClick = onOpenMenu,
        )
    }
}

/** A 48 x 48 button of the bars at the bottom of the browser. */
@Composable
internal fun ActionButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    isSelected: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .chromeButton(onClick = onClick, enabled = enabled),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp).rotate(iconRotation),
            tint = when {
                !enabled   -> MaterialTheme.colorScheme.outline
                isSelected -> MaterialTheme.colorScheme.primary
                else       -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun TabsButton(count: Int, onClick: () -> Unit) {
    val description = pluralStringResource(R.plurals.browser_tabs_open, count, count)
    Box(
        modifier = Modifier
            .size(48.dp)
            .chromeButton(onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .border(1.8.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(7.dp))
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = count.coerceAtMost(99).toString(),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                softWrap = false,
            )
        }
    }
}

/** Drawn over the top edge of the bar, so that loading does not change the bar's height. */
@Composable
private fun PageLoadProgress(progress: Int) {
    val modifier = Modifier
        .fillMaxWidth()
        .height(3.dp)
    if (progress > 0) {
        LinearProgressIndicator(
            progress = { progress.coerceAtMost(100) / 100f },
            modifier = modifier,
            trackColor = Color.Transparent,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    } else {
        LinearProgressIndicator(
            modifier = modifier,
            trackColor = Color.Transparent,
            strokeCap = StrokeCap.Butt,
            gapSize = 0.dp,
        )
    }
}

/**
 * Click behavior of the icon buttons in the bar. Compose enlarges the touch area of small
 * clickables by itself, so the drawn size can stay the one of the mockup.
 */
@Composable
internal fun Modifier.chromeButton(onClick: () -> Unit, enabled: Boolean = true): Modifier =
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = ripple(bounded = false, radius = 24.dp),
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
    )

@Preview
@Composable
private fun BrowserBottomChromePreview() {
    IncognitAllPrivateBrowserTheme {
        BrowserBottomChrome(
            state = BrowserUiState(
                url = "https://quaderni.example/",
                addressBarText = "https://quaderni.example/",
                canGoBack = true,
            ),
            navigationInset = 0.dp,
            onIntent = {},
            onShowTabSwitcher = {},
            onOpenFavourites = {},
            onOpenMenu = {},
        )
    }
}
