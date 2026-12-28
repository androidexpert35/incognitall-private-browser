package com.tony.incognitall.presentation.screen.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.tony.incognitall.domain.model.Favourite
import com.tony.incognitall.presentation.ui.theme.PreviewInk
import com.tony.incognitall.presentation.ui.theme.TabTints

/** What a favourite is called: its title, or its site when the page had none. */
internal val Favourite.label: String
    get() = title.ifBlank { displayAddress(url).text }

/** [SiteLetter] of the site of [favourite]. */
@Composable
internal fun FavouriteLetter(favourite: Favourite, size: Dp, modifier: Modifier = Modifier) {
    SiteLetter(site = displayAddress(favourite.url).text, size = size, modifier = modifier)
}

/**
 * First letter of [site]. The site's own icon is not used, because loading it would contact the
 * site.
 */
@Composable
internal fun SiteLetter(site: String, size: Dp, modifier: Modifier = Modifier) {
    val tint = TabTints[Math.floorMod(site.hashCode(), TabTints.size)]
    Box(
        modifier = modifier
            .size(size)
            .background(tint, RoundedCornerShape(size / 3))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = site.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty(),
            color = PreviewInk,
            style = MaterialTheme.typography.titleMedium.copy(
                // Part of a drawing of fixed size, so it does not follow the font scale.
                fontSize = with(LocalDensity.current) { (size * 0.42f).toSp() },
                fontWeight = FontWeight.SemiBold,
            ),
            softWrap = false,
        )
    }
}
