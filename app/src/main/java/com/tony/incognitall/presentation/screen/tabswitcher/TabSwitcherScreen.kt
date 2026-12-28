package com.tony.incognitall.presentation.screen.tabswitcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.browser.components.BrowserSheet
import com.tony.incognitall.presentation.screen.browser.components.SingleTabNotice
import com.tony.incognitall.presentation.screen.tabswitcher.components.EmptyTabSwitcherState
import com.tony.incognitall.presentation.screen.tabswitcher.components.TabCard
import com.tony.incognitall.presentation.screen.tabswitcher.components.TabSwitcherBottomBar
import com.tony.incognitall.presentation.viewmodel.browser.TabSwitcherUiModel
import java.util.UUID
import kotlin.math.roundToInt

/**
 * How far the tab switcher has come in. Both values are read only while drawing.
 *
 * @property list Position of the list: 0 behind the bar, 1 at rest.
 * @property bar Opacity of the bar: 0 shows the browser's one below it, 1 this one.
 */
class TabsMotion(val list: () -> Float, val bar: () -> Float) {
    companion object {
        /** The tab switcher in front, with nothing moving. */
        val AtRest = TabsMotion({ 1f }, { 1f })
    }
}

private val MovingCorner = 28.dp

/**
 * Lists the open tabs, with the search field and the tab actions in a bottom bar.
 *
 * @param uiModel Tabs to show and the current search.
 * @param onSearchQueryChange Invoked when the search text changes.
 * @param onBack Returns to the page.
 * @param onNewTab Opens a blank tab.
 * @param onCloseTab Closes the tab with the given ID.
 * @param onSwitchToTab Shows the tab with the given ID.
 * @param onWipe Ends the private session.
 * @param isSingleTab Whether the active level keeps one tab. A new tab would close the page, so a
 * notice asks first.
 * @param onChangeLevel Opens the settings page with the protection levels.
 * @param motion Arrival of the screen: the list rises from behind the bar, which stays still.
 * @param onBarHeightChange Receives the height in pixels that the bar has without a keyboard.
 */
@Composable
fun TabSwitcherScreen(
    uiModel: TabSwitcherUiModel,
    onSearchQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: (UUID) -> Unit,
    onSwitchToTab: (UUID) -> Unit,
    onWipe: () -> Unit,
    isSingleTab: Boolean = false,
    onChangeLevel: () -> Unit = {},
    motion: TabsMotion = TabsMotion.AtRest,
    onBarHeightChange: (Int) -> Unit = {},
) {
    // Not saved: a notice that led to the settings must not be back with the list.
    var isNoticeOpen by remember { mutableStateOf(false) }
    var isNoticeLeaving by remember { mutableStateOf(false) }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(modifier = Modifier.fillMaxSize()) {
        // Ends at the bar's top edge, so that the list comes from behind it.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val position = motion.list()
                        translationY = ((1f - position) * size.height).roundToInt().toFloat()
                        clip = position < 1f
                        shape = if (clip) {
                            RoundedCornerShape(topStart = MovingCorner, topEnd = MovingCorner)
                        } else {
                            RectangleShape
                        }
                    }
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.tab_switcher_tab_count,
                            uiModel.allTabsCount,
                            uiModel.allTabsCount,
                        ),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 32.sp,
                            lineHeight = 38.sp,
                            letterSpacing = (-0.6).sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .padding(start = 8.dp, top = max(64.dp, statusBar + 16.dp), end = 8.dp)
                            .semantics { heading() },
                    )
                    if (uiModel.visibleTabs.isEmpty()) {
                        EmptyTabSwitcherState(
                            isSearchResult = uiModel.isSearchResultEmpty,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(items = uiModel.visibleTabs, key = { tab -> tab.id }) { tab ->
                                TabCard(
                                    tab = tab,
                                    onSelect = { onSwitchToTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                )
                            }
                            if (isSingleTab) item(key = "single-tab") { SingleTabHint() }
                        }
                    }
                }
            }
        }
        TabSwitcherBottomBar(
            query = uiModel.searchQuery,
            onQueryChange = onSearchQueryChange,
            onBack = onBack,
            onNewTab = { if (isSingleTab) isNoticeOpen = true else onNewTab() },
            onWipe = onWipe,
            isNewTabLocked = isSingleTab,
            opacity = motion.bar,
            onRestingHeightChange = onBarHeightChange,
        )
    }

    if (isNoticeOpen && isSingleTab) {
        BrowserSheet(
            onDismiss = {
                isNoticeOpen = false
                isNoticeLeaving = false
            },
            isLeaving = isNoticeLeaving,
        ) {
            SingleTabNotice(
                text = stringResource(R.string.single_tab_notice_new_tab_text),
                actionLabel = stringResource(R.string.single_tab_notice_restart),
                onAction = {
                    if (!isNoticeLeaving) {
                        isNoticeOpen = false
                        onNewTab()
                    }
                },
                onChangeLevel = {
                    if (!isNoticeLeaving) {
                        isNoticeLeaving = true
                        onChangeLevel()
                    }
                },
                dismissLabel = stringResource(R.string.single_tab_notice_stay),
                onDismiss = { isNoticeOpen = false },
            )
        }
    }
}

/** Says under the only tab why there is no other. */
@Composable
private fun SingleTabHint() {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_lock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(
                R.string.tab_switcher_single_tab,
                stringResource(R.string.settings_protection_level_maximum),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
