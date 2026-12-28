package com.tony.incognitall.presentation.screen.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tony.incognitall.BuildConfig
import com.tony.incognitall.R
import com.tony.incognitall.presentation.screen.settings.components.SettingsNavigationRow
import com.tony.incognitall.presentation.screen.settings.components.SettingsPageScaffold
import com.tony.incognitall.presentation.screen.settings.components.SettingsSectionTitle
import com.tony.incognitall.presentation.screen.settings.components.paragraphStyle
import com.tony.incognitall.presentation.ui.theme.AppAlertDialog
import com.tony.incognitall.presentation.viewmodel.settings.SettingsUiEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The license shipped inside the app. */
private const val FONT_LICENSE = "licenses/OFL-SchibstedGrotesk.txt"

/**
 * Says what the app protects and what it does not. The wording follows the roadmap and must not
 * be made stronger here.
 *
 * @param onEvent Sends a user intent.
 * @param onOpenPrivacyPolicy Shows the published privacy policy.
 */
@Composable
fun AboutPage(
    onEvent: (SettingsUiEvent) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
) {
    var showLicense by rememberSaveable { mutableStateOf(false) }
    if (showLicense) LicenseDialog(onDismiss = { showLicense = false })

    SettingsPageScaffold(
        title = stringResource(R.string.settings_about_title),
        onBack = { onEvent(SettingsUiEvent.NavigateBack) },
    ) {
        SettingsSectionTitle(stringResource(R.string.settings_about_does), topPadding = 0.dp)
        Statement(R.string.settings_about_does_private)
        Statement(R.string.settings_about_does_no_clear_text)
        Statement(R.string.settings_about_does_no_analytics)

        SettingsSectionTitle(stringResource(R.string.settings_about_cannot))
        Statement(R.string.settings_about_cannot_network)
        Statement(R.string.settings_about_cannot_usage)
        Statement(R.string.settings_about_cannot_memory)

        SettingsSectionTitle(stringResource(R.string.settings_about_details))
        SettingsNavigationRow(
            label = stringResource(R.string.settings_about_version),
            value = BuildConfig.VERSION_NAME,
            minHeight = 48.dp,
        )
        SettingsNavigationRow(
            label = stringResource(R.string.settings_about_privacy_policy),
            onClick = onOpenPrivacyPolicy,
            minHeight = 48.dp,
        )
        SettingsNavigationRow(
            label = stringResource(R.string.settings_about_licenses),
            onClick = { showLicense = true },
            minHeight = 48.dp,
        )
    }
}

@Composable
private fun Statement(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = paragraphStyle,
        modifier = Modifier.padding(vertical = 7.dp),
    )
}

@Composable
private fun LicenseDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val license by produceState("", context) {
        value = withContext(Dispatchers.IO) {
            context.assets.open(FONT_LICENSE).bufferedReader().use { it.readText() }
        }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_license_font)) },
        text = {
            Text(
                text = license,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_license_close))
            }
        },
    )
}
