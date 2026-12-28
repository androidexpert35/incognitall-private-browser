package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.ContextMenuTarget
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/** Longest part of an address given to the text layout; a `data:` address can hold a whole image. */
private const val MAX_SHOWN_ADDRESS = 300

/**
 * What the entries of the context menu do. Each one receives the address it acts on.
 *
 * @property onOpenLinkInNewTab Opens a link in a new tab.
 * @property onOpenLinkHere Opens a link in place of the current page.
 * @property onCopyLink Copies the address of a link or an image.
 * @property onChangeLevel Opens the settings page with the protection levels.
 */
internal class ContextMenuActions(
    val onOpenLinkInNewTab: (String) -> Unit,
    val onOpenLinkHere: (String) -> Unit,
    val onCopyLink: (String) -> Unit,
    val onChangeLevel: () -> Unit,
)

/**
 * Sheet that appears when the user long-presses a link or image in the viewport.
 *
 * @param target What was pressed.
 * @param isSingleTab Whether the active level keeps one tab.
 * @param areClipboardActionsEnabled Whether the active level lets the user copy.
 * @param actions Invoked by the entries.
 * @param onDismiss Invoked by back, a tap outside and a swipe down.
 * @param isLeaving `true` once another screen takes the place of the menu, see [HideWhenLeaving].
 */
@Composable
internal fun ContextMenuBottomSheet(
    target: ContextMenuTarget,
    isSingleTab: Boolean,
    areClipboardActionsEnabled: Boolean,
    actions: ContextMenuActions,
    onDismiss: () -> Unit,
    isLeaving: Boolean = false,
) {
    BrowserSheet(onDismiss = onDismiss, isLeaving = isLeaving) {
        ContextMenu(target, isSingleTab, areClipboardActionsEnabled, actions, onDismiss)
    }
}

/**
 * Content of [ContextMenuBottomSheet]: where the link leads, then its actions, then those of the
 * image.
 *
 * With a single tab the link opens in place of the page. Opening it in a new tab stays listed with
 * a lock, and explains itself when tapped. Copy entries are left out when the level forbids them.
 */
@Composable
internal fun ContextMenu(
    target: ContextMenuTarget,
    isSingleTab: Boolean,
    areClipboardActionsEnabled: Boolean,
    actions: ContextMenuActions,
    onDismiss: () -> Unit,
) {
    val linkUrl = when (target) {
        is ContextMenuTarget.Link -> target.url
        is ContextMenuTarget.LinkAndImage -> target.linkUrl
        is ContextMenuTarget.Image -> null
    }
    val imageUrl = when (target) {
        is ContextMenuTarget.Link -> null
        is ContextMenuTarget.LinkAndImage -> target.imageUrl
        is ContextMenuTarget.Image -> target.url
    }
    var isNoticeShown by rememberSaveable(target) { mutableStateOf(false) }
    if (isNoticeShown && linkUrl != null) {
        SingleTabNotice(
            text = stringResource(R.string.single_tab_notice_link_text),
            actionLabel = stringResource(R.string.browser_context_menu_open_here),
            onAction = { actions.onOpenLinkHere(linkUrl) },
            onChangeLevel = actions.onChangeLevel,
            dismissLabel = stringResource(R.string.settings_protection_level_change_cancel),
            onDismiss = onDismiss,
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ContextMenuHeader(address = linkUrl ?: imageUrl.orEmpty())
        if (linkUrl != null) {
            EntryGroup {
                if (isSingleTab) {
                    Entry(
                        iconRes = R.drawable.ic_fwd,
                        label = stringResource(R.string.browser_context_menu_open_here),
                        detail = stringResource(R.string.browser_context_menu_open_here_detail),
                        onClick = { actions.onOpenLinkHere(linkUrl) },
                    )
                    EntryDivider()
                    Entry(
                        iconRes = R.drawable.ic_open,
                        label = stringResource(R.string.browser_context_menu_open_in_new_tab),
                        detail = stringResource(
                            R.string.browser_context_menu_not_available,
                            stringResource(R.string.settings_protection_level_maximum),
                        ),
                        isLocked = true,
                        onClick = { isNoticeShown = true },
                    )
                } else {
                    Entry(
                        iconRes = R.drawable.ic_open,
                        label = stringResource(R.string.browser_context_menu_open_in_new_tab),
                        onClick = { actions.onOpenLinkInNewTab(linkUrl) },
                    )
                }
                if (areClipboardActionsEnabled) {
                    EntryDivider()
                    Entry(
                        iconRes = R.drawable.ic_copy,
                        label = stringResource(R.string.browser_context_menu_copy_link),
                        onClick = { actions.onCopyLink(linkUrl) },
                    )
                }
            }
        }
        if (imageUrl != null && areClipboardActionsEnabled) {
            EntryGroup {
                Entry(
                    iconRes = R.drawable.ic_copy,
                    label = stringResource(R.string.browser_context_menu_copy_image_address),
                    onClick = { actions.onCopyLink(imageUrl) },
                )
            }
        }
    }
}

/** The site of [address] and the address itself, so that the user sees where it leads. */
@Composable
private fun ContextMenuHeader(address: String) {
    val site = displayAddress(address)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (site.isSite) SiteLetter(site = site.text, size = 44.dp)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (site.isSite) {
                Text(
                    text = site.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = address.take(MAX_SHOWN_ADDRESS),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EntryGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        content = content,
    )
}

@Composable
private fun EntryDivider() {
    // The usual divider color would hardly show on this background.
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
    )
}

@Composable
private fun Entry(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
    detail: String? = null,
    isLocked: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .minimumTouchHeight()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = if (isLocked) colors.onSurfaceVariant else colors.onSurface,
            )
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (isLocked) {
            Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
