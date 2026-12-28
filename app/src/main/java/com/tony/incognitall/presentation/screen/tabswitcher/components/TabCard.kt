package com.tony.incognitall.presentation.screen.tabswitcher.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.presentation.ui.theme.Ground
import com.tony.incognitall.presentation.ui.theme.TabTints
import com.tony.incognitall.presentation.viewmodel.browser.TabSwitcherTabUiModel

private val CardShape = RoundedCornerShape(18.dp)

/**
 * One row of the tab list: the site's letter, the title, the site and a close button. A swipe
 * towards the start closes the tab too.
 *
 * @param tab Tab shown by the row.
 * @param onSelect Invoked by a tap on the row.
 * @param onClose Invoked by the close button and by a swipe.
 * @param modifier Modifier applied to the row.
 */
@Composable
fun TabCard(
    tab: TabSwitcherTabUiModel,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { distance -> distance * 0.35f },
    )
    // Once per swipe: asked while dragging, the state would report the same swipe several times,
    // and the extra calls could close the tab that is left.
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) onClose()
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = tab.isClosable,
        backgroundContent = {
            if (dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(MaterialTheme.colorScheme.errorContainer),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_x),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .padding(end = 22.dp)
                            .size(24.dp),
                    )
                }
            }
        },
    ) {
        val background = if (tab.isActive) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(background)
                .border(2.dp, if (tab.isActive) MaterialTheme.colorScheme.primary else background, CardShape)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onSelect)
                    .semantics { selected = tab.isActive }
                    .padding(start = 14.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TabLetter(tab)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tab.subtitle.isNotBlank()) {
                        Text(
                            text = tab.subtitle,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            // The end of a site says whose it is.
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                }
            }
            if (tab.isClosable) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.ic_x),
                        contentDescription = stringResource(
                            R.string.tab_switcher_close_tab_content_description,
                            tab.title,
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabLetter(tab: TabSwitcherTabUiModel) {
    val source = tab.subtitle.ifBlank { tab.title }
    val letter = tab.title.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TabTints[source.hashCode().mod(TabTints.size)])
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = Ground,
        )
    }
}
