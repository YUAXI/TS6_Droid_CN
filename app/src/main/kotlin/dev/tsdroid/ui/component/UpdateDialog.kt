package dev.tsdroid.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.m3.Markdown
import dev.tsdroid.han.R
import dev.tsdroid.update.AppUpdates

internal val LocalAppUpdates = staticCompositionLocalOf<AppUpdates> { error("Missing update controller") }

@Composable
internal fun UpdateDialog(updates: AppUpdates) {
    val state by updates.state.collectAsStateWithLifecycle()
    val info = state.prompt ?: return
    val context = LocalContext.current
    GlassDialog(
        onDismissRequest = updates::dismiss,
        title = stringResource(R.string.update_available, info.versionName),
        body = {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).padding(top = 12.dp)
                .heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                if (state.downloading) {
                    val progress = state.download.progress
                    val percent = if (progress >= 0f) " ${(progress * 100).toInt()}%" else ""
                    Text(stringResource(R.string.update_downloading) + percent, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    if (progress >= 0f) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                } else {
                    state.download.error?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (info.changelog.isBlank()) {
                        Text(stringResource(R.string.update_no_changelog), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Markdown(content = info.changelog.take(4000), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = updates::dismiss) {
                Text(stringResource(if (state.downloading) R.string.update_hide else R.string.update_later))
            }
        },
        confirmButton = {
            if (!state.downloading) {
                FilledTonalButton(onClick = { updates.install(context) }) {
                    Text(stringResource(R.string.update_download))
                }
            }
        },
    )
}
