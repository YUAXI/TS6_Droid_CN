package dev.tsdroid.ui.screen

import android.media.AudioDeviceInfo
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tsdroid.bridge.TransmitGate
import dev.tsdroid.bridge.VoiceRoute
import dev.tsdroid.data.SettingsStore
import dev.tsdroid.han.R
import dev.tsdroid.ui.component.GlassBottomSheet
import dev.tsdroid.viewmodel.ServerViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

@Composable
internal fun VoiceDiagnosticsSheet(model: ServerViewModel, settings: SettingsStore, close: () -> Unit) {
    // Only poll while this sheet is visible and the activity is started.
    val snapshots = remember(model) {
        flow {
            while (true) {
                emit(model.voiceDiagnostics())
                delay(200)
            }
        }
    }
    val snapshot by snapshots.collectAsStateWithLifecycle(initialValue = null)
    GlassBottomSheet(onDismissRequest = close) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.voice_diagnostics), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = close) { Text(stringResource(R.string.close)) }
        }
        Column(Modifier.fillMaxWidth().fillMaxHeight(.8f).verticalScroll(rememberScrollState())) {
            snapshot?.let { info ->
                val state = when {
                    info.ticket.route == TransmitGate.Route.FAILED -> R.string.voice_failed
                    info.effects == null -> R.string.voice_idle
                    info.ticket.muted -> R.string.voice_block
                    info.ticket.route == TransmitGate.Route.WHISPER -> R.string.voice_private
                    else -> R.string.voice_ready
                }
                Metric(R.string.voice_gate, stringResource(state))
                Metric(R.string.voice_input, device(info.input))
                Metric(R.string.voice_output, device(info.output))
                Metric(R.string.mic_gain, stringResource(R.string.gain_percent, (info.manualGain * 100).roundToInt()))
                Metric(R.string.voice_capture_db, info.levels?.inputDb?.let { "$it dBFS" } ?: "—")
                Metric(R.string.voice_encode_db, info.levels?.outputDb?.let { "$it dBFS" } ?: "—")
                Text(stringResource(R.string.voice_meter_note), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall)
                val active = info.effects?.let {
                    listOfNotNull(if (it.aec) "AEC" else null, if (it.ns) "NS" else null,
                        if (it.agc) "AGC" else null,
                        if (info.softwareBoost) stringResource(R.string.voice_boost) else null,
                    ).joinToString(" · ")
                }
                Metric(R.string.voice_effects, active?.ifBlank { "—" } ?: "—")
                HorizontalDivider(Modifier.padding(16.dp))
                Metric(R.string.voice_tx, info.sent.toString())
                Metric(R.string.voice_rx, info.received.toString())
                Metric(R.string.voice_gaps, info.missing.toString())
                Metric(R.string.voice_drops, info.dropped.toString())
                Metric(R.string.voice_fec, info.fec.toString())
                Metric(R.string.voice_buffer, info.bufferMs?.let { "$it ms" } ?: "—")
                Metric(R.string.voice_errors, "${info.encodeErrors} / ${info.decodeErrors} / ${info.playbackErrors}")
                Text(stringResource(R.string.voice_note), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
            VoiceDeviceControls(settings)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun device(type: Int?): String = when (type) {
    null -> "—"
    AudioDeviceInfo.TYPE_BUILTIN_MIC -> stringResource(R.string.voice_device_mic)
    else -> VoiceRoute.fromType(type).let { if (it == VoiceRoute.AUTO) "#$type" else stringResource(it.label) }
}

@Composable
private fun Metric(label: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
