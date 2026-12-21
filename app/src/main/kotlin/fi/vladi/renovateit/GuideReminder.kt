package fi.vladi.renovateit

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

internal fun fullGuideUrl(language: String): String =
    Uri.parse("https://vladi.fi/renovateit/manual/").buildUpon()
        .appendQueryParameter("lang", language)
        .build().toString()

@Composable
internal fun FullGuideLink(language: String) {
    val handler = LocalUriHandler.current
    val url = remember(language) { fullGuideUrl(language) }
    var linkFailed by rememberSaveable(language) { mutableStateOf(false) }
    OutlinedButton(
        modifier = Modifier.fillMaxWidth().testTag("fullGuideLink"),
        onClick = {
            linkFailed = try {
                handler.openUri(url)
                false
            } catch (_: IllegalArgumentException) {
                true
            } catch (_: android.content.ActivityNotFoundException) {
                true
            }
        }
    ) { Text(stringResource(R.string.guide_open_full)) }
    if (linkFailed) {
        Text(stringResource(R.string.operation_failed), color = MaterialTheme.colorScheme.error)
        Text(url, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun GuideReminder(language: String, onContinue: (Boolean) -> Unit) {
    var dontShowAgain by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.guide_reminder_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.guide_reminder_message))
                FullGuideLink(language)
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("guideDontShowAgain")
                        .toggleable(dontShowAgain, role = Role.Checkbox, onValueChange = { dontShowAgain = it }),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(dontShowAgain, onCheckedChange = null)
                    Text(stringResource(R.string.guide_hide_reminder), Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                modifier = Modifier.testTag("guideContinue"),
                onClick = { onContinue(dontShowAgain) }
            ) { Text(stringResource(R.string.guide_continue)) }
        }
    )
}
