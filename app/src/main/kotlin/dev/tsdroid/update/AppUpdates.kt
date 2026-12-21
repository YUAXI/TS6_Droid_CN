package dev.tsdroid.update

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.tsdroid.han.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class UpdateViewModel : ViewModel() {
    val updates = AppUpdates(viewModelScope)
}

internal data class UpdateState(
    val checking: Boolean = false,
    val result: CheckResult? = null,
    val prompt: UpdateInfo? = null,
    val download: InAppUpdater.DownloadProgress = InAppUpdater.DownloadProgress(),
) {
    val downloading get() = download.state == InAppUpdater.DownloadState.DOWNLOADING
}

/** Activity-scoped so navigation and configuration changes keep the same check and download. */
internal class AppUpdates(
    private val scope: CoroutineScope,
    private val request: suspend () -> CheckResult = { UpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME) },
) {
    private val current = MutableStateFlow(UpdateState())
    val state = current.asStateFlow()
    private var manualRequested = false

    fun check(manual: Boolean = false) {
        if (state.value.prompt != null) return
        if (state.value.downloading) {
            if (manual) current.update { it.copy(prompt = it.result?.update) }
            return
        }
        // A manual tap during the startup request should get its result, even on failure.
        if (manual) manualRequested = true
        if (state.value.checking) return
        current.value = UpdateState(checking = true)
        scope.launch {
            val result = request()
            current.value = UpdateState(
                result = result.takeIf { manualRequested || it.update != null },
                prompt = result.update,
            )
            manualRequested = false
        }
    }

    fun dismiss() {
        current.update { it.copy(prompt = null) }
    }

    fun install(context: Context) {
        val info = state.value.prompt ?: return
        if (state.value.downloading) return
        if (!info.downloadUrl.endsWith(".apk", ignoreCase = true)) {
            // Releases without an APK link to a web page, not an installable file.
            dismiss()
            UpdateChecker.openDownload(context, info.downloadUrl)
            return
        }
        val app = context.applicationContext
        current.update { it.copy(download = InAppUpdater.DownloadProgress(InAppUpdater.DownloadState.DOWNLOADING)) }
        scope.launch {
            InAppUpdater.downloadAndInstall(app, info.downloadUrl) { progress ->
                current.update {
                    if (progress.state == InAppUpdater.DownloadState.DONE) it.copy(prompt = null, download = progress)
                    else it.copy(download = progress)
                }
            }
        }
    }
}
