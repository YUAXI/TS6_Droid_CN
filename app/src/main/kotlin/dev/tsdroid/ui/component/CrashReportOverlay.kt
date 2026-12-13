package dev.tsdroid.ui.component

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.widget.Toast
import dev.tsdroid.han.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val CRASH_FILE = "last_crash.txt"

/**
 * 上次崩溃报告浮层：启动时读取 filesDir/last_crash.txt（由 TsDroidApp 的
 * 崩溃陷阱写入），存在则悬浮展示，支持一键复制回传排障、删除清除。
 */
@Composable
fun CrashReportOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val file = remember(context) { File(context.filesDir, CRASH_FILE) }
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<CrashReport?>(null) }
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    file.inputStream().use { input ->
                        checkNotNull(context.contentResolver.openOutputStream(uri)).use { input.copyTo(it) }
                    }
                }.isSuccess
            }
            val message = if (saved) context.getString(R.string.file_saved, CRASH_FILE)
                else context.getString(R.string.crash_export_failed)
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        report = withContext(Dispatchers.IO) {
            if (file.exists()) runCatching { file.bufferedReader().use(::readCrashReport) }.getOrNull() else null
        }
    }

    report?.let { crash ->
        Card(
            modifier = modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.crash_report_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Row {
                    TextButton(onClick = {
                        val copied = crash.copyTo { clipboard.setText(AnnotatedString(it)) }
                        val message = when {
                            !copied -> R.string.crash_copy_failed
                            crash.shortened -> R.string.crash_copy_short
                            else -> R.string.common_copied
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }) {
                        Text(stringResource(R.string.common_copy))
                    }
                    TextButton(onClick = {
                        runCatching { export.launch(CRASH_FILE) }.onFailure {
                            Toast.makeText(context, R.string.crash_export_failed, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text(stringResource(R.string.crash_export))
                    }
                    TextButton(onClick = {
                        runCatching { file.delete() }
                        report = null
                    }) {
                        Text(stringResource(R.string.close))
                    }
                }
                Text(
                    text = crash.text.take(2000),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
