package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.presentation.ui.theme.AppModalBottomSheet
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.SheetScrim
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay

private const val REMOVAL_PAUSE_MS = 500L

/**
 * Bottom sheet with the saved pages and the way to save or forget the visible one.
 *
 * @param favourites Saved pages, newest first.
 * @param isPageSaved Whether the visible page is saved, or `null` when there is none to save.
 * @param onTogglePage Saves the visible page, or forgets it.
 * @param onOpen Opens the page with this address.
 * @param onRemove Forgets the page with this address.
 * @param onDismiss Invoked by back, a tap outside and a swipe down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavouritesSheet(
    favourites: ImmutableList<Favourite>,
    isPageSaved: Boolean?,
    onTogglePage: () -> Unit,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // The sheet draws its shape with the system density, so the radius is resolved here.
    val radius = with(LocalDensity.current) { 28.dp.toPx() }
    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = radius, topEnd = radius),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        scrimColor = SheetScrim,
        dragHandle = null,
    ) {
        Favourites(favourites, isPageSaved, onTogglePage, onOpen, onRemove)
    }
}

/** Content of [FavouritesSheet]. Everything scrolls together, so it also fits in landscape. */
@Composable
fun Favourites(
    favourites: ImmutableList<Favourite>,
    isPageSaved: Boolean?,
    onTogglePage: () -> Unit,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The next row moves under the finger, so a double tap must not remove that one too.
    var isRemovalPaused by remember { mutableStateOf(false) }
    LaunchedEffect(isRemovalPaused) {
        if (isRemovalPaused) {
            delay(REMOVAL_PAUSE_MS)
            isRemovalPaused = false
        }
    }
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 24.dp),
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.favourites_title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .semantics { heading() },
            )
        }
        if (isPageSaved != null) {
            item(key = "page") { PageTile(isPageSaved, onTogglePage) }
        }
        if (favourites.isEmpty()) {
            item(key = "empty") { Note(stringResource(R.string.favourites_empty)) }
        }
        items(items = favourites, key = { "favourite:" + it.url }) { favourite ->
            FavouriteRow(
                favourite = favourite,
                onOpen = { onOpen(favourite.url) },
                onRemove = {
                    if (!isRemovalPaused) {
                        isRemovalPaused = true
                        onRemove(favourite.url)
                    }
                },
            )
        }
        item(key = "note") {
            HorizontalDivider(
                modifier = Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Note(stringResource(R.string.favourites_note))
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun PageTile(isSaved: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .padding(bottom = 12.dp)
            .fillMaxWidth()
            .minimumTouchHeight()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(if (isSaved) R.drawable.ic_star_filled else R.drawable.ic_star),
            contentDescription = null,
            tint = if (isSaved) colors.primary else colors.onSurface,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = stringResource(
                if (isSaved) R.string.favourites_remove_page else R.string.favourites_add_page,
            ),
            color = colors.onSurface,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun FavouriteRow(favourite: Favourite, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .minimumTouchHeight()
                .heightIn(min = 60.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavouriteLetter(favourite, size = 40.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = favourite.label,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = displayAddress(favourite.url).text,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    maxLines = 1,
                    // The end of a site says whose it is.
                    overflow = TextOverflow.StartEllipsis,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .chromeButton(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_x),
                contentDescription = stringResource(
                    R.string.favourites_remove_content_description,
                    favourite.label,
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun FavouritesPreview() {
    IncognitAllPrivateBrowserTheme {
        Favourites(
            favourites = persistentListOf(
                Favourite("https://meteo.example/", "Meteo"),
                Favourite("https://rail.example/", "Rail times"),
            ),
            isPageSaved = false,
            onTogglePage = {},
            onOpen = {},
            onRemove = {},
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        )
    }
}
