package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.CookieBlockingMode
import com.tony.incognitall.domain.model.FingerprintingProtectionMode
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.domain.model.ProtectionPolicy
import com.tony.incognitall.domain.model.UserProtectionPreferences
import com.tony.incognitall.domain.policy.ProtectionPolicyResolver
import com.tony.incognitall.presentation.navigation.SettingsPage
import com.tony.incognitall.presentation.screen.settings.components.labelRes
import com.tony.incognitall.presentation.ui.theme.AppModalBottomSheet
import com.tony.incognitall.presentation.ui.theme.IncognitAllPrivateBrowserTheme
import com.tony.incognitall.presentation.ui.theme.ProtectionBasic
import com.tony.incognitall.presentation.ui.theme.ProtectionOffArc
import com.tony.incognitall.presentation.ui.theme.SheetScrim
import com.tony.incognitall.presentation.viewmodel.browser.BrowserProtectionState
import com.tony.incognitall.presentation.viewmodel.browser.protectionState

/** Keeps the first and last line as tall as the others, as the mockup measures its tiles. */
private val FullLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/**
 * Bottom sheet that shows the protection in force. It never changes it: every tile and the level
 * row lead to the settings.
 *
 * @param policy Policy described by the sheet.
 * @param address Address of the page, or blank on a new tab, which has no site row.
 * @param onOpenSettings Invoked by a tile or the level row with the page holding that setting.
 * @param onDismiss Invoked by back, a tap outside and a swipe down.
 * @param isLeaving `true` once another screen takes the place of the panel, see [HideWhenLeaving].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectionSummarySheet(
    policy: ProtectionPolicy,
    address: String,
    onOpenSettings: (SettingsPage) -> Unit,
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
        ProtectionSummary(policy = policy, address = address, onOpenSettings = onOpenSettings)
    }
}

/** Content of [ProtectionSummarySheet]. */
@Composable
fun ProtectionSummary(
    policy: ProtectionPolicy,
    address: String,
    onOpenSettings: (SettingsPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tiles = policy.tiles()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 24.dp),
    ) {
        SummaryHeader(policy = policy, tiles = tiles)
        val site = displayAddress(address)
        if (site.isSite) {
            SiteRow(site = site, modifier = Modifier.padding(top = 18.dp))
        }
        Column(
            modifier = Modifier.padding(top = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tiles.chunked(2).forEach { pair ->
                // Both tiles of a row are as tall as the taller one.
                Row(
                    modifier = Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { tile ->
                        Tile(
                            tile = tile,
                            onClick = { onOpenSettings(tile.page) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
        LevelRow(
            level = policy.level,
            onClick = { onOpenSettings(SettingsPage.LEVEL) },
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun SummaryHeader(policy: ProtectionPolicy, tiles: List<ProtectionTile>) {
    val state = policy.protectionState()
    val isReduced = state == BrowserProtectionState.WARNING
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            ProtectionRing(tiles)
            Icon(
                painter = painterResource(
                    if (isReduced) R.drawable.ic_shield_warn else R.drawable.ic_shield,
                ),
                contentDescription = null,
                tint = if (isReduced) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(44.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    if (isReduced) {
                        R.string.browser_protection_title_warning
                    } else {
                        R.string.browser_protection_title_active
                    },
                ),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    letterSpacing = (-0.4).sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = summaryText(policy),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun summaryText(policy: ProtectionPolicy): String {
    val off = listOfNotNull(
        R.string.protection_name_adblock.takeUnless { policy.adblockEnabled },
        R.string.protection_name_cookies.takeIf {
            policy.cookieBlockingMode == CookieBlockingMode.DISABLED
        },
        R.string.protection_name_safe_browsing.takeUnless { policy.safeBrowsingEnabled },
    ).map { stringResource(it) }
    return when (off.size) {
        0 -> stringResource(
            if (policy.fingerprintingProtectionMode == FingerprintingProtectionMode.BASELINE) {
                R.string.protection_summary_daily
            } else {
                R.string.protection_summary_full
            },
        )
        1 -> stringResource(R.string.protection_summary_off_one, off[0])
        2 -> stringResource(R.string.protection_summary_off_two, off[0], off[1])
        else -> stringResource(R.string.protection_summary_off_three, off[0], off[1], off[2])
    }
}

/** One arc for each tile, clockwise from the top; a screen reader reads it as one sentence. */
@Composable
private fun ProtectionRing(tiles: List<ProtectionTile>) {
    val full = MaterialTheme.colorScheme.primary
    val parts = listOf(
        ProtectionStrength.FULL to R.plurals.protection_ring_full,
        ProtectionStrength.BASIC to R.plurals.protection_ring_basic,
        ProtectionStrength.OFF to R.plurals.protection_ring_off,
    ).mapNotNull { (strength, textRes) ->
        val count = tiles.count { it.strength == strength }
        if (count > 0) pluralStringResource(textRes, count, count) else null
    }
    val description = stringResource(R.string.protection_ring_description, parts.joinToString(", "))
    Canvas(
        modifier = Modifier
            .size(100.dp)
            .semantics { contentDescription = description },
    ) {
        val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
        val radius = 44.dp.toPx()
        tiles.forEachIndexed { index, tile ->
            drawArc(
                color = when (tile.strength) {
                    ProtectionStrength.FULL -> full
                    ProtectionStrength.BASIC -> ProtectionBasic
                    ProtectionStrength.OFF -> ProtectionOffArc
                },
                startAngle = -115f + 60f * index,
                sweepAngle = 50f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = stroke,
            )
        }
    }
}

@Composable
private fun SiteRow(site: DisplayAddress, modifier: Modifier = Modifier) {
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
    // With large text the connection goes below the site, so that neither is cut.
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background)
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painter = painterResource(
                    if (site.isInsecure) R.drawable.ic_alert else R.drawable.ic_lock,
                ),
                contentDescription = null,
                tint = if (site.isInsecure) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = site.text,
                style = textStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
        Text(
            text = stringResource(
                if (site.isInsecure) {
                    R.string.browser_address_bar_insecure_content_description
                } else {
                    R.string.browser_address_bar_secure_content_description
                },
            ),
            style = textStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Tile(tile: ProtectionTile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isOff = tile.strength == ProtectionStrength.OFF
    val accent = if (isOff) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 96.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(
            painter = painterResource(tile.iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.padding(top = 10.dp)) {
            Text(
                text = stringResource(tile.labelRes),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    lineHeightStyle = FullLines,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when (val value = tile.value) {
                    is TileValue.Label -> stringResource(value.textRes)
                    is TileValue.Minutes -> pluralStringResource(
                        R.plurals.protection_value_wipe_minutes,
                        value.count,
                        value.count,
                    )
                },
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeightStyle = FullLines,
                ),
                color = if (isOff) accent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun LevelRow(level: ProtectionLevel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(
                R.string.browser_protection_panel_level,
                stringResource(level.labelRes()),
            ),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.protection_change),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Icon(
                painter = painterResource(R.drawable.ic_fwd),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Preview
@Composable
private fun ProtectionSummaryPreview() {
    IncognitAllPrivateBrowserTheme {
        ProtectionSummary(
            policy = ProtectionPolicyResolver().resolve(
                ProtectionLevel.default,
                UserProtectionPreferences(
                    adblockEnabled = false,
                    cookieBlockingMode = CookieBlockingMode.STANDARD,
                    safeBrowsingEnabled = true,
                    ultraJavaScriptEnabled = true,
                    backgroundWipeDelay = null,
                ),
            ),
            address = "https://quaderni.example/post",
            onOpenSettings = {},
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
        )
    }
}
