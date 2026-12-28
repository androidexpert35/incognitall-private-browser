package com.tony.incognitall.presentation.screen.settings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tony.incognitall.R
import com.tony.incognitall.domain.model.ProtectionLevel
import com.tony.incognitall.presentation.ui.theme.minimumTouchHeight

/**
 * Says that a choice made on this page lowers the protection.
 *
 * @param text What is no longer protected.
 * @param modifier Modifier of the note.
 */
@Composable
fun SettingsWarning(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_alert),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(22.dp),
        )
        Text(text = text, style = paragraphStyle)
    }
}

/**
 * Says which protection level owns the values of a page, with a way to the level.
 *
 * @param level The level in use.
 * @param onChangeLevel Opens the protection level page.
 * @param modifier Modifier of the note.
 */
@Composable
fun LockedByLevelNote(
    level: ProtectionLevel,
    onChangeLevel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsParagraph(
            stringResource(
                R.string.settings_protection_level_locked_caption,
                stringResource(level.labelRes()),
            ),
        )
        Box(
            modifier = Modifier
                .minimumTouchHeight()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = onChangeLevel),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(R.string.settings_change_level),
                style = paragraphStyle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
