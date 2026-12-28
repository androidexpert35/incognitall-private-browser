package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.BackgroundWipePolicy
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.ui.theme.FilmFrame
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.viewmodel.browser.BrowserProtectionState
import com.tony.incognitall.presentation.viewmodel.browser.protectionState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Shorter screens, as in landscape, leave the decorative film strip out. */
private val FilmStripMinScreenHeight = 520.dp

/** Room the favourites take from the film strip. */
private val FavouritesHeight = 140.dp

private const val TILE_COUNT = 4

/**
 * Native screen of a blank tab: it loads nothing.
 *
 * @param policy Policy whose wipe timer and level the screen states; `null` until it is known.
 * @param onShowProtection Invoked by the level row.
 * @param modifier Modifier applied to the screen, which should end where the bottom bar starts.
 * @param favourites Saved pages, newest first. The first ones are shown.
 * @param onOpenFavourite Opens the page with this address.
 */
@Composable
fun NewTabScreen(
    policy: ProtectionPolicy?,
    onShowProtection: () -> Unit,
    modifier: Modifier = Modifier,
    favourites: ImmutableList<Favourite> = persistentListOf(),
    onOpenFavourite: (String) -> Unit = {},
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        val screenHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = screenHeight),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = 24.dp,
                        top = max(72.dp, statusBar + 16.dp),
                        end = 24.dp,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.new_tab_title),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 38.sp,
                            lineHeight = 42.sp,
                            letterSpacing = (-0.8).sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (policy != null) {
                        Text(
                            text = wipeSentence(policy.backgroundWipePolicy),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 17.sp,
                                lineHeight = 25.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }
                    if (favourites.isNotEmpty()) {
                        FavouriteTiles(
                            favourites = favourites,
                            onOpen = onOpenFavourite,
                            modifier = Modifier.padding(top = 28.dp, bottom = 24.dp),
                        )
                    }
                }
                val tilesHeight = if (favourites.isEmpty()) 0.dp else FavouritesHeight
                if (screenHeight >= FilmStripMinScreenHeight + tilesHeight) {
                    FilmStrip(
                        modifier = Modifier.padding(bottom = if (favourites.isEmpty()) 54.dp else 24.dp),
                    )
                }
                if (policy != null) {
                    LevelRow(
                        policy = policy,
                        onClick = onShowProtection,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
                    )
                }
            }
        }
    }
}

/** The newest favourites in one row; the sheet has them all. */
@Composable
private fun FavouriteTiles(
    favourites: ImmutableList<Favourite>,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.favourites_title),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Row(
            modifier = Modifier
                .padding(top = 10.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (favourite in favourites.take(TILE_COUNT)) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) { onOpen(favourite.url) }
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FavouriteLetter(favourite, size = 56.dp)
                    Text(
                        text = favourite.label,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Fewer tiles keep the width of a quarter.
            repeat(TILE_COUNT - favourites.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun wipeSentence(wipe: BackgroundWipePolicy): String = when (wipe) {
    BackgroundWipePolicy.Immediate -> stringResource(R.string.new_tab_wipe_immediately)
    BackgroundWipePolicy.Disabled -> stringResource(R.string.new_tab_wipe_on_close)
    is BackgroundWipePolicy.After -> {
        val minutes = (wipeValue(wipe) as TileValue.Minutes).count
        pluralStringResource(R.plurals.new_tab_wipe_after_minutes, minutes, minutes)
    }
}

/** A strip of empty film, which stands for the session that leaves no pictures behind. */
@Composable
private fun FilmStrip(modifier: Modifier = Modifier) {
    val band = MaterialTheme.colorScheme.outlineVariant
    val hole = MaterialTheme.colorScheme.background
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(184.dp),
    ) {
        rotate(degrees = -4f) {
            drawFilm(band = band, frame = FilmFrame, hole = hole)
        }
    }
}

/** Draws the strip 30 units wider than the screen on each side, so its ends are never seen. */
private fun DrawScope.drawFilm(band: Color, frame: Color, hole: Color) {
    val overhang = 30.dp.toPx()
    val width = size.width + overhang * 2
    drawRect(color = band, topLeft = Offset(-overhang, 0f), size = Size(width, size.height))

    val holeSize = Size(12.dp.toPx(), 8.dp.toPx())
    val holeInset = 6.dp.toPx()
    val holeStep = (width - holeInset * 2 - holeSize.width) / 13
    val holeRadius = CornerRadius(2.dp.toPx())
    for (top in listOf(10.dp.toPx(), size.height - 18.dp.toPx())) {
        repeat(14) { index ->
            drawRoundRect(
                color = hole,
                topLeft = Offset(-overhang + holeInset + holeStep * index, top),
                size = holeSize,
                cornerRadius = holeRadius,
            )
        }
    }

    val gap = 10.dp.toPx()
    val frameWidth = (width - gap * 4) / 3
    repeat(3) { index ->
        drawRoundRect(
            color = frame,
            topLeft = Offset(-overhang + gap + (frameWidth + gap) * index, 28.dp.toPx()),
            size = Size(frameWidth, 128.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
    }
}

@Composable
private fun LevelRow(policy: ProtectionPolicy, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(
                    R.string.browser_protection_panel_level,
                    stringResource(policy.level.labelRes()),
                ),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(
                    when {
                        policy.protectionState() == BrowserProtectionState.WARNING ->
                            R.string.new_tab_level_reduced
                        policy.cookieBlockingMode == CookieBlockingMode.STRICT ->
                            R.string.new_tab_level_cookies_blocked
                        else -> R.string.new_tab_level_trackers_blocked
                    },
                ),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = stringResource(R.string.new_tab_details),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Preview
@Composable
private fun NewTabScreenPreview() {
    IncognitAllPrivateBrowserTheme {
        NewTabScreen(
            policy = ProtectionPolicyResolver().resolve(
                ProtectionLevel.default,
                UserProtectionPreferences(
                    adblockEnabled = true,
                    cookieBlockingMode = CookieBlockingMode.default,
                    safeBrowsingEnabled = true,
                    ultraJavaScriptEnabled = true,
                    backgroundWipeDelay = null,
                ),
            ),
            onShowProtection = {},
        )
    }
}
