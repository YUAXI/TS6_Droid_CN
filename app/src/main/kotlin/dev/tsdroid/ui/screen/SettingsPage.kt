package dev.tsdroid.ui.screen

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.m3.Markdown
import dev.tsdroid.bridge.IdentityFileStore
import dev.tsdroid.bridge.MicMode
import dev.tsdroid.bridge.VadGate
import dev.tsdroid.bridge.VoiceRoute
import dev.tsdroid.data.Appearance
import dev.tsdroid.data.SettingsStore
import dev.tsdroid.han.R
import dev.tsdroid.ui.component.AppCard
import dev.tsdroid.ui.component.ChatPatternPicker
import dev.tsdroid.ui.component.GlassDialog
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.ui.theme.accents
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsPage(
    section: Int?,
    onSection: (Int) -> Unit,
    onNavigateToAbout: () -> Unit,
    autoReconnect: Boolean,
    onAutoReconnectChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val receivedPreviews by settingsStore.receivedPreviews.collectAsStateWithLifecycle(initialValue = false)
    val showLinkThumbnails by settingsStore.showLinkThumbnails.collectAsStateWithLifecycle(initialValue = false)
    val autoLoadImages by settingsStore.autoLoadImages.collectAsStateWithLifecycle(initialValue = false)
    // Default matches the store default (enabled) so the switch does not
    // flash off→on on first composition.
    val enableFloatingWindow by settingsStore.enableFloatingWindow.collectAsStateWithLifecycle(initialValue = true)
    // Default matches the store default (enabled) so the switch does not flash off→on.
    val keepAlive by settingsStore.keepAlive.collectAsStateWithLifecycle(initialValue = true)
    val audioGain by settingsStore.audioGain.collectAsStateWithLifecycle(initialValue = 1.0f)
    val micGain by settingsStore.micGain.collectAsStateWithLifecycle(initialValue = 1.0f)
    val micMode by settingsStore.micMode.collectAsStateWithLifecycle(initialValue = MicMode.PTT)
    val vadThreshold by settingsStore.vadThresholdDb.collectAsStateWithLifecycle(initialValue = VadGate.DEFAULT_THRESHOLD_DB)

    val languageOptions = listOf(
        "zh" to stringResource(R.string.language_simplified_chinese),
        "en" to stringResource(R.string.language_english),
        "fr" to stringResource(R.string.language_french),
    )
    val selectedLanguageTag by settingsStore.language.collectAsStateWithLifecycle(initialValue = "zh")
    val selectedLanguageLabel = languageOptions.firstOrNull { it.first == selectedLanguageTag }?.second
        ?: stringResource(R.string.language_simplified_chinese)
    var languageMenuExpanded by remember { mutableStateOf(false) }
    var pendingLanguageTag by remember { mutableStateOf<String?>(null) }
    var showLogViewer by remember { mutableStateOf(false) }
    val activity = context as? Activity

    pendingLanguageTag?.let { languageTag ->
        val label = languageOptions.firstOrNull { it.first == languageTag }?.second ?: languageTag
        GlassDialog(
            onDismissRequest = { pendingLanguageTag = null },
            title = stringResource(R.string.language_change_title),
            body = {
                Text(
                    text = stringResource(R.string.language_change_message, label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
            },
            dismissButton = {
                TextButton(onClick = { pendingLanguageTag = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        settingsStore.setLanguage(languageTag)
                        activity?.recreate()
                    }
                    pendingLanguageTag = null
                }) {
                    Text(stringResource(R.string.restart))
                }
            },
        )
    }

    if (showLogViewer) {
        LogViewerDialog(onDismiss = { showLogViewer = false })
    }

    // ── 身份导出/导入 ──
    val identityStore = remember { IdentityFileStore(context) }
    var identityUid by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        identityUid = withContext(Dispatchers.IO) { identityStore.readUniqueId() }
    }
    val exportIdentityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            identityStore.exportTo(out)
                        } ?: false
                    } catch (_: Exception) {
                        false
                    }
                }
                Toast.makeText(
                    context,
                    if (ok) R.string.identity_export_success else R.string.identity_export_failed,
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
    val importIdentityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            identityStore.importFrom(input)
                        } ?: false
                    } catch (_: Exception) {
                        false
                    }
                }
                if (ok) {
                    identityUid = withContext(Dispatchers.IO) { identityStore.readUniqueId() }
                    Toast.makeText(context, R.string.identity_import_success, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, R.string.identity_import_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val prefs = LocalAppearance.current
    val update: (Appearance) -> Unit = { value -> scope.launch { settingsStore.setAppearance(value) } }
    val scrollStates = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = section ?: 0,
        transitionSpec = {
            val forward = targetState != 0
            if (prefs.reducedMotion) EnterTransition.None togetherWith ExitTransition.None
            else pageEnter(forward) togetherWith pageExit(forward)
        },
        label = "settingsSection",
    ) { page ->
        scrollStates.SaveableStateProvider(page) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 15.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (page) {
                    R.string.app_theme -> {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(stringResource(R.string.theme_mode), style = MaterialTheme.typography.labelLarge)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).forEachIndexed { i, label ->
                                        FilterChip(selected = prefs.mode == i, onClick = { update(prefs.copy(mode = i)) },
                                            label = { Text(stringResource(label)) })
                                    }
                                }
                                Text(stringResource(R.string.theme_accent), style = MaterialTheme.typography.labelLarge)
                                val names = listOf(R.string.theme_blue, R.string.theme_violet, R.string.theme_teal, R.string.theme_rose)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    accents.forEachIndexed { i, color ->
                                        val name = stringResource(names[i])
                                        IconButton(onClick = { update(prefs.copy(accent = i)) },
                                            modifier = Modifier.semantics { contentDescription = name }) {
                                            Box(Modifier.size(34.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                                                if (prefs.accent == i) Icon(AppIcons.Confirm, null, tint = Color.White)
                                            }
                                        }
                                    }
                                }
                                PreferenceSlider(R.string.theme_radius, prefs.radius, 12..30, " dp") {
                                    update(prefs.copy(radius = it))
                                }
                            }
                        }
                        AppCard(Modifier.fillMaxWidth()) {
                            ChatPatternPicker(prefs.chatPattern) { update(prefs.copy(chatPattern = it)) }
                        }
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                SettingsSwitchRow(stringResource(R.string.theme_gradient), prefs.gradient) {
                                    update(prefs.copy(gradient = it))
                                }
                                SettingsSwitchRow(stringResource(R.string.theme_water), prefs.liquid) {
                                    update(prefs.copy(liquid = it))
                                }
                                SettingsSwitchRow(stringResource(R.string.theme_motion), prefs.reducedMotion) {
                                    update(prefs.copy(reducedMotion = it))
                                }
                            }
                        }
                    }
                    R.string.overlay_title -> {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                // 悬浮窗
                                SettingsSwitchRow(
                                    label = stringResource(R.string.enable_floating_window),
                                    checked = enableFloatingWindow,
                                    onCheckedChange = { enabled ->
                                        scope.launch { settingsStore.setEnableFloatingWindow(enabled) }
                                        if (enabled && !canDrawOverlays(context)) {
                                            // The window cannot appear without this, and only the system settings can
                                            // grant it — so say why, and open that page. Previously the app asked for
                                            // it on the way to the background, where the prompt came out of nowhere.
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.overlay_permission_needed),
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            context.startActivity(
                                                Intent(
                                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                    Uri.parse("package:${context.packageName}"),
                                                ),
                                            )
                                        }
                                    },
                                )
                                SettingsSwitchRow(stringResource(R.string.overlay_mini), prefs.startCollapsed) {
                                    update(prefs.copy(startCollapsed = it))
                                }
                                Column(Modifier.padding(horizontal = 16.dp)) {
                                    PreferenceSlider(R.string.overlay_alpha, prefs.overlayOpacity, 45..100, "%") {
                                        update(prefs.copy(overlayOpacity = it))
                                    }
                                }
                            }
                        }
                        OverlaySample()
                    }
                    R.string.section_audio -> {
                        // ── 音频 ──
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                SettingsSectionTitle(stringResource(R.string.section_audio))
                                VoiceDeviceControls(settingsStore)

                                // 扬声器音量增益（0% = 静音）
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    var gainValue by remember(audioGain) { mutableFloatStateOf(audioGain) }
                                    Text(
                                        text = "${stringResource(R.string.audio_gain)} : ${stringResource(R.string.gain_percent, (gainValue * 100).roundToInt())}",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Slider(
                                        value = gainValue,
                                        onValueChange = { gainValue = it },
                                        onValueChangeFinished = { scope.launch { settingsStore.setAudioGain(gainValue) } },
                                        valueRange = 0.0f..8.0f,
                                        steps = 31,
                                    )
                                }

                                // 麦克风增益（0% = 关麦；超过 100% 由软限幅防破音）
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    var micGainValue by remember(micGain) { mutableFloatStateOf(micGain) }
                                    Text(
                                        text = "${stringResource(R.string.mic_gain)} : ${stringResource(R.string.gain_percent, (micGainValue * 100).roundToInt())}",
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Slider(
                                        value = micGainValue,
                                        onValueChange = { micGainValue = it },
                                        onValueChangeFinished = { scope.launch { settingsStore.setMicGain(micGainValue) } },
                                        valueRange = 0.0f..4.0f,
                                        steps = 15,
                                    )
                                }

                                // ── 麦克风模式：按住说话 / 语音激活 / 开放麦克风 ──
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        text = stringResource(R.string.mic_mode),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FilterChip(
                                            selected = micMode == MicMode.PTT,
                                            onClick = { scope.launch { settingsStore.setMicMode(MicMode.PTT) } },
                                            label = { Text(stringResource(R.string.push_to_talk)) },
                                        )
                                        FilterChip(
                                            selected = micMode == MicMode.VAD,
                                            onClick = { scope.launch { settingsStore.setMicMode(MicMode.VAD) } },
                                            label = { Text(stringResource(R.string.mic_mode_vad)) },
                                        )
                                        FilterChip(
                                            selected = micMode == MicMode.OPEN,
                                            onClick = { scope.launch { settingsStore.setMicMode(MicMode.OPEN) } },
                                            label = { Text(stringResource(R.string.mic_mode_open)) },
                                        )
                                    }
                                    if (micMode == MicMode.VAD) {
                                        var thresholdValue by remember(vadThreshold) { mutableFloatStateOf(vadThreshold) }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(R.string.vad_threshold, thresholdValue.roundToInt()),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        Slider(
                                            value = thresholdValue,
                                            onValueChange = { thresholdValue = it },
                                            onValueChangeFinished = {
                                                scope.launch { settingsStore.setVadThresholdDb(thresholdValue) }
                                            },
                                            valueRange = -70f..-15f,
                                            steps = 54,
                                        )
                                        Text(
                                            text = stringResource(R.string.vad_threshold_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    R.string.identity_section -> {
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                SettingsSectionTitle(stringResource(R.string.identity_section))
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                    Text(
                                        text = identityUid?.let { stringResource(R.string.identity_uid, it) }
                                            ?: stringResource(R.string.identity_uid_none),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        OutlinedButton(
                                            onClick = { exportIdentityLauncher.launch("ts6droid_identity.ini") },
                                            enabled = identityUid != null,
                                        ) {
                                            Text(stringResource(R.string.identity_export))
                                        }
                                        OutlinedButton(onClick = { importIdentityLauncher.launch(arrayOf("*/*")) }) {
                                            Text(stringResource(R.string.identity_import))
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.identity_warning),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    R.string.section_chat -> {
                        // ── 聊天 ──
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                SettingsSectionTitle(stringResource(R.string.section_chat))

                                SettingsSwitchRow(
                                    label = stringResource(R.string.show_link_thumbnails),
                                    checked = showLinkThumbnails,
                                    onCheckedChange = { scope.launch { settingsStore.setShowLinkThumbnails(it) } },
                                )
                                SettingsSwitchRow(
                                    label = stringResource(R.string.auto_load_images),
                                    checked = autoLoadImages,
                                    onCheckedChange = { scope.launch { settingsStore.setAutoLoadImages(it) } },
                                )
                                SettingsSwitchRow(
                                    label = stringResource(R.string.received_previews),
                                    checked = receivedPreviews,
                                    onCheckedChange = { scope.launch { settingsStore.setReceivedPreviews(it) } },
                                )
                                Text(stringResource(R.string.preview_privacy), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    R.string.section_more -> {
                        // ── 更多 ──
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                SettingsSectionTitle(stringResource(R.string.section_more))

                                // 在卡片内展开三个语言选项。
                                SettingsClickableRow(
                                    label = stringResource(R.string.language_change_title),
                                    onClick = { languageMenuExpanded = !languageMenuExpanded },
                                    trailing = {
                                        Text(
                                            text = selectedLanguageLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = LocalContentColor.current.copy(alpha = 0.72f),
                                        )
                                    },
                                )
                                if (languageMenuExpanded) {
                                    languageOptions.forEach { (tag, label) ->
                                        LanguageOptionRow(
                                            label = label,
                                            selected = tag == selectedLanguageTag,
                                            onClick = {
                                                languageMenuExpanded = false
                                                pendingLanguageTag = tag
                                            },
                                        )
                                    }
                                }

                                // 检查更新
                                UpdateCheckRow(context)

                                // 诊断日志 — reads this process's own logcat, so it also covers
                                // the native tslib output; the viewer handles refresh itself.
                                SettingsClickableRow(
                                    label = stringResource(R.string.diag_log_title),
                                    subtitle = stringResource(R.string.diag_log_hint),
                                    onClick = { showLogViewer = true },
                                )

                                // 关于软件 — last row of the page, where a footer item belongs.
                                SettingsClickableRow(
                                    label = stringResource(R.string.about_software),
                                    onClick = onNavigateToAbout,
                                )
                            }
                        }
                    }
                    else -> {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                SectionLink(AppIcons.Palette, R.string.app_theme, onSection)
                                SectionLink(AppIcons.Overlay, R.string.overlay_title, onSection)
                            }
                        }
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                SectionLink(AppIcons.MicOn, R.string.section_audio, onSection)
                                SectionLink(AppIcons.Sms, R.string.section_chat, onSection)
                                SettingsSwitchRow(
                                    label = stringResource(R.string.auto_reconnect),
                                    checked = autoReconnect,
                                    onCheckedChange = onAutoReconnectChange,
                                )
                                SettingsSwitchRow(
                                    label = stringResource(R.string.keep_alive_switch),
                                    checked = keepAlive,
                                    onCheckedChange = { scope.launch { settingsStore.setKeepAlive(it) } },
                                )
                            }
                        }
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                SectionLink(AppIcons.Identity, R.string.identity_section, onSection)
                                SectionLink(AppIcons.Tune, R.string.section_more, onSection)
                            }
                        }
                        val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                        Text("TS6 Droid v$version", Modifier.align(Alignment.CenterHorizontally),
                            style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(86.dp).navigationBarsPadding())
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLink(icon: ImageVector, label: Int, open: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { open(label) }.heightIn(min = 58.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer,
            androidx.compose.foundation.shape.RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.NavigateNext, null, Modifier.size(18.dp))
    }
}

@Composable
private fun PreferenceSlider(label: Int, current: Int, range: IntRange, suffix: String, commit: (Int) -> Unit) {
    var value by remember(current) { mutableFloatStateOf(current.toFloat()) }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(stringResource(label), Modifier.weight(1f))
        Text("${value.roundToInt()}$suffix", color = MaterialTheme.colorScheme.primary)
    }
    Slider(value, onValueChange = { value = it }, onValueChangeFinished = { commit(value.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat())
}

@Composable
private fun OverlaySample() {
    val prefs = LocalAppearance.current
    var collapsed by remember(prefs.startCollapsed) { mutableStateOf(prefs.startCollapsed) }
    Box(
        Modifier.fillMaxWidth().height(184.dp).background(
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHighest),
            ),
            androidx.compose.foundation.shape.RoundedCornerShape(prefs.radius.dp),
        ).padding(16.dp), contentAlignment = Alignment.CenterEnd,
    ) {
        AppCard(Modifier.clickable { collapsed = !collapsed }.graphicsLayer { alpha = prefs.overlayOpacity / 100f },
            shape = if (collapsed) CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(prefs.radius.dp)) {
            if (collapsed) {
                Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(AppIcons.Headset, stringResource(R.string.overlay_preview), Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.overlay_preview) + " · TS6 Droid")
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Icon(AppIcons.MicOn, null)
                        Icon(AppIcons.SpeakerOn, null)
                        Icon(AppIcons.Sms, null)
                    }
                }
            }
        }
    }
}

// ── 可复用组件 ──

internal val VoiceRoute.label: Int get() = when (this) {
    VoiceRoute.AUTO -> R.string.route_auto
    VoiceRoute.SPEAKER -> R.string.route_speaker
    VoiceRoute.EARPIECE -> R.string.route_ear
    VoiceRoute.WIRED -> R.string.route_wired
    VoiceRoute.BLUETOOTH -> R.string.route_bt
}

@Composable
internal fun VoiceDeviceControls(settings: SettingsStore) {
    val scope = rememberCoroutineScope()
    val selected by settings.voiceRoute.collectAsStateWithLifecycle(initialValue = VoiceRoute.AUTO)
    val echo by settings.echoCancellation.collectAsStateWithLifecycle(initialValue = true)
    val noise by settings.noiseSuppression.collectAsStateWithLifecycle(initialValue = true)
    val boost by settings.speechBoost.collectAsStateWithLifecycle(initialValue = false)
    val agc by settings.automaticGain.collectAsStateWithLifecycle(initialValue = false)
    var expanded by remember { mutableStateOf(false) }
    Box {
        SettingsClickableRow(
            stringResource(R.string.route_title), stringResource(selected.label),
            onClick = { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            VoiceRoute.entries.forEach { route ->
                DropdownMenuItem(
                    text = { Text(stringResource(route.label)) },
                    leadingIcon = { RadioButton(selected == route, onClick = null) },
                    onClick = {
                        expanded = false
                        scope.launch { settings.setVoiceRoute(route) }
                    },
                )
            }
        }
    }
    Text(stringResource(R.string.route_hint), Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodySmall)
    SettingsSwitchRow(stringResource(R.string.voice_aec), echo) { scope.launch { settings.setEchoCancellation(it) } }
    SettingsSwitchRow(stringResource(R.string.noise_suppression), noise) { scope.launch { settings.setNoiseSuppression(it) } }
    SettingsSwitchRow(stringResource(R.string.voice_agc), agc) { scope.launch { settings.setAutomaticGain(it) } }
    Text(stringResource(R.string.voice_fx_hint), Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodySmall)
    SettingsSwitchRow(stringResource(R.string.voice_boost), boost) { scope.launch { settings.setSpeechBoost(it) } }
    Text(stringResource(R.string.voice_boost_tip), Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = LocalContentColor.current.copy(alpha = 0.75f),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsClickableRow(
    label: String,
    subtitle: String? = null,
    onClick: () -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {
        Icon(
            Icons.AutoMirrored.Filled.NavigateNext,
            null,
            tint = LocalContentColor.current.copy(alpha = 0.6f),
        )
    },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.72f),
                )
            }
        }
        trailing()
    }
}


@Composable
private fun LanguageOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Indented one step further than the row it belongs to, so the choice reads as a
            // sub-item rather than as another setting.
            .padding(start = 32.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary
            else LocalContentColor.current.copy(alpha = 0.85f),
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = AppIcons.Confirm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ── 悬浮窗权限 ──

/** Whether the app may draw over other apps, i.e. whether the floating window can appear at all. */
private fun canDrawOverlays(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

// ── 检查更新 ──

@Composable
private fun UpdateCheckRow(context: Context) {
    val scope = rememberCoroutineScope()
    val versionName = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (_: Exception) { "" }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<dev.tsdroid.update.UpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isLatestVersion by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    if (showUpdateDialog && updateInfo != null) {
        GlassDialog(
            onDismissRequest = { if (!isDownloading) { showUpdateDialog = false } },
            title = stringResource(R.string.update_available, updateInfo!!.versionName),
            body = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (isDownloading) {
                        if (downloadProgress >= 0f) {
                            Text("${stringResource(R.string.update_downloading)} ${(downloadProgress * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            // Total size unknown (chunked transfer) — indeterminate progress
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.update_downloading), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        downloadError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        val changelog = updateInfo!!.changelog
                        if (changelog.isBlank()) {
                            Text(
                                text = stringResource(R.string.update_no_changelog),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            Markdown(
                                content = changelog.take(4000),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpdateDialog = false }) { Text(stringResource(R.string.update_later)) }
            },
            confirmButton = {
                if (!isDownloading) {
                    FilledTonalButton(onClick = {
                        isDownloading = true
                        downloadError = null
                        downloadProgress = 0f
                        scope.launch {
                            dev.tsdroid.update.InAppUpdater.downloadAndInstall(
                                context = context,
                                downloadUrl = updateInfo!!.downloadUrl,
                                onProgress = { progress ->
                                    downloadProgress = progress.progress
                                    if (progress.state == dev.tsdroid.update.InAppUpdater.DownloadState.FAILED) {
                                        downloadError = progress.error
                                        isDownloading = false
                                    } else if (progress.state == dev.tsdroid.update.InAppUpdater.DownloadState.DONE) {
                                        showUpdateDialog = false
                                    }
                                }
                            )
                            isDownloading = false
                        }
                    }) { Text(stringResource(R.string.update_download)) }
                }
            },
        )
    }

    SettingsClickableRow(
        label = stringResource(R.string.update_check),
        onClick = {
            if (!isCheckingUpdate) {
                isCheckingUpdate = true; isLatestVersion = false; updateInfo = null; updateError = null
                scope.launch {
                    val result = dev.tsdroid.update.UpdateChecker.checkForUpdate(versionName)
                    updateInfo = result.update
                    updateError = result.error
                    if (result.update != null) showUpdateDialog = true
                    else if (result.error == null) isLatestVersion = true
                    isCheckingUpdate = false
                }
            }
        },
        trailing = {
            when {
                isCheckingUpdate -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                updateInfo != null -> Text(stringResource(R.string.update_found), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                updateError != null -> Text(updateError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                isLatestVersion -> Text(stringResource(R.string.update_already_latest), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {}
            }
        },
    )
}
