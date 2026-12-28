package com.tony.incognitall.presentation.screen.tabswitcher.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R

/**
 * Renders the empty state shown when no tabs match the active search query.
 *
 * @param isSearchResult `true` when the empty state is caused by filtering.
 * @param modifier Modifier applied to the container.
 */
@Composable
fun EmptyTabSwitcherState(
    isSearchResult: Boolean,
    modifier: Modifier = Modifier,
) {
    val messageRes = if (isSearchResult) {
        R.string.tab_switcher_empty_search
    } else {
        R.string.tab_switcher_empty
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
