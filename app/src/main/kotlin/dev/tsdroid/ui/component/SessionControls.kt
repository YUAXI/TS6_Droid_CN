package dev.tsdroid.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tsdroid.data.AwayStatus
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.ui.theme.LocalNightMode

@Composable
internal fun SessionHeader(
    chat: Boolean, onWallpaper: () -> Unit, peerAvatar: ImageBitmap?,
    title: String, subtitle: String, inPanel: Boolean, status: AwayStatus, outputMuted: Boolean,
    onBack: () -> Unit, onStatus: () -> Unit, onOutput: () -> Unit,
    onAudio: () -> Unit, onInfo: () -> Unit, onFiles: () -> Unit, onMode: () -> Unit, onDisconnect: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val floating = if (chat) Modifier.background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .9f), CircleShape)
        else Modifier
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (chat) {
            IconButton(onClick = onBack, modifier = floating) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.server))
            }
            Row(Modifier.weight(1f).padding(horizontal = 6.dp).then(floating)
                .clip(CircleShape).clickable(onClickLabel = stringResource(R.string.away_status_title), onClick = onStatus)
                .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box {
                    if (peerAvatar != null) {
                        Image(peerAvatar, null, Modifier.size(37.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    } else {
                        Icon(AppIcons.Channel, null, Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                            .padding(8.dp).size(21.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Box(Modifier.align(Alignment.BottomEnd).size(11.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                        .padding(2.dp).background(awayStatusColor(status), CircleShape))
                }
                Column(Modifier.padding(start = 7.dp)) {
                    Crossfade(title, animationSpec = tween(if (LocalAppearance.current.reducedMotion) 0 else 160),
                        label = "chatTitle") { name ->
                        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            FilledTonalIconButton(onClick = onBack) {
                if (inPanel) Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.server))
                else Icon(AppIcons.ReturnHome, stringResource(R.string.tab_home))
            }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.clip(CircleShape).clickable(onClick = onStatus).heightIn(min = 44.dp).padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(9.dp).background(awayStatusColor(status), CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(when (status) {
                    AwayStatus.ONLINE -> R.string.away_status_online
                    AwayStatus.AWAY -> R.string.away_status_away
                    AwayStatus.DND -> R.string.away_status_dnd
                }), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    modifier = Modifier.widthIn(max = 74.dp), overflow = TextOverflow.Ellipsis)
            }
        }
        Row(floating, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOutput) {
                Icon(if (outputMuted) AppIcons.SpeakerOff else AppIcons.SpeakerOn,
                    stringResource(if (outputMuted) R.string.notif_unmute else R.string.notif_mute),
                    tint = if (outputMuted) MaterialTheme.colorScheme.error else LocalContentColor.current)
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(AppIcons.More, stringResource(R.string.more_actions), Modifier.size(21.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (chat) {
                        MenuAction(R.string.chat_background, AppIcons.Palette) { menu = false; onWallpaper() }
                        MenuAction(R.string.away_status_title, AppIcons.Profile) { menu = false; onStatus() }
                    }
                    MenuAction(R.string.server_info, AppIcons.Info) { menu = false; onInfo() }
                    MenuAction(R.string.file_manager, AppIcons.File) { menu = false; onFiles() }
                    MenuAction(R.string.voice_diagnostics, AppIcons.MicOn) { menu = false; onAudio() }
                    MenuAction(R.string.voice_mode_switch, AppIcons.Tune, status != AwayStatus.DND) {
                        menu = false
                        onMode()
                    }
                    HorizontalDivider()
                    MenuAction(R.string.disconnect, AppIcons.Exit) { menu = false; onDisconnect() }
                }
            }
        }
    }
}

@Composable
private fun MenuAction(label: Int, icon: ImageVector, enabled: Boolean = true, action: () -> Unit) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, leadingIcon = { Icon(icon, null) },
        enabled = enabled, onClick = action)
}

@Composable
internal fun SessionDock(
    channel: String,
    selectedTab: Int,
    pager: PagerState?,
    onTab: (Int) -> Unit,
    channelUnread: Int,
    privateUnread: Int,
    ptt: Boolean,
    micMuted: Boolean,
    dnd: Boolean,
    whisperCount: Int,
    whisperNames: String?,
    onTargets: () -> Unit,
    onWhisperText: () -> Unit,
    onTalk: (Boolean) -> Unit,
    onMode: () -> Unit,
    onWhisper: (Boolean) -> Unit,
) {
    val prefs = LocalAppearance.current
    val scheme = MaterialTheme.colorScheme
    val gold = if (LocalNightMode.current) Color(0xFF49321C) else Color(0xFFFFEED6)
    val ink = if (LocalNightMode.current) Color(0xFFFFD19A) else Color(0xFF844308)
    var held by remember { mutableStateOf<Int?>(null) }
    val inChat = selectedTab >= 0
    val keyHeight = if (inChat) 52.dp else 60.dp
    // The dock owns bottom insets. Scaffold reserves its measured height for the message list.
    val bottomInsets = WindowInsets.navigationBars.union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    Column(Modifier.fillMaxWidth().windowInsetsPadding(bottomInsets).padding(horizontal = 10.dp, vertical = 6.dp)) {
        if (!inChat || whisperCount > 0) {
            Row(
                Modifier.fillMaxWidth().background(if (whisperCount > 0) gold else scheme.surfaceContainer, CircleShape),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).clip(CircleShape).clickable(enabled = held == null, onClick = onTargets)
                        .heightIn(min = 44.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(AppIcons.Whisper, null, Modifier.size(18.dp), if (whisperCount > 0) ink else scheme.primary)
                    Text(whisperNames ?: stringResource(R.string.whisper_edit),
                        Modifier.weight(1f), color = if (whisperCount > 0) ink else scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (whisperCount > 0) stringResource(R.string.whisper_edit_count, whisperCount)
                        else "+ " + stringResource(R.string.whisper_new),
                        color = scheme.primary, style = MaterialTheme.typography.labelMedium)
                }
                if (whisperCount > 0) {
                    TextButton(onClick = onWhisperText, enabled = held == null) {
                        Text(stringResource(R.string.whisper_sms), color = ink, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidTabs(
                items = listOf(
                    LiquidGlassNavItem(AppIcons.GroupChat, stringResource(R.string.group_chat), channelUnread),
                    LiquidGlassNavItem(AppIcons.Sms, stringResource(R.string.tab_private), privateUnread),
                ),
                pager = pager,
                selectedIndex = selectedTab, onSelect = { if (held == null) onTab(it) },
                modifier = Modifier.weight(1.12f).height(keyHeight),
            )
            val shape = if (inChat) CircleShape else RoundedCornerShape(prefs.radius.dp)
            val disabled = scheme.surfaceContainerHighest
            val live = held == 0
            Column(
                Modifier.weight(1f).height(keyHeight).clip(shape)
                    .background(when { dnd -> disabled; live -> Color(0xFF007961); else -> scheme.primary })
                    .then(when {
                        dnd -> Modifier
                        ptt && (micMuted || live) -> Modifier.holdVoice(held == null || live) { down ->
                            held = if (down) 0 else null
                            onTalk(down)
                        }
                        else -> Modifier.clickable(enabled = held == null, onClick = onMode)
                    }),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val tint = when { dnd -> scheme.onSurfaceVariant; live -> Color.White; else -> scheme.onPrimary }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Icon(if (dnd || !micMuted) AppIcons.MicOff else AppIcons.MicOn, null, Modifier.size(17.dp), tint)
                    Spacer(Modifier.width(3.dp))
                    Text(stringResource(when {
                        dnd -> R.string.away_status_dnd
                        live -> R.string.on_air
                        ptt && micMuted -> R.string.hold_channel
                        micMuted -> R.string.unmute_mic
                        else -> R.string.mute
                    }), color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!inChat) Text(channel, Modifier.padding(horizontal = 6.dp), color = tint,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val whispering = held == 1
            val blocked = dnd && whisperCount > 0
            val tint = when { blocked -> scheme.onSurfaceVariant; whispering -> gold; else -> ink }
            Column(
                Modifier.width(60.dp).height(keyHeight).clip(shape)
                    .background(when { blocked -> disabled; whispering -> ink; else -> gold })
                    .then(when {
                        whisperCount == 0 -> Modifier.clickable(enabled = held == null, onClick = onTargets)
                        blocked -> Modifier
                        else -> Modifier.holdVoice(held == null || whispering) { down ->
                            held = if (down) 1 else null
                            onWhisper(down)
                        }
                    }),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(AppIcons.Whisper, stringResource(R.string.whisper_hold_mic), Modifier.size(20.dp), tint)
                Text(stringResource(R.string.whisper_key) + if (whisperCount > 0) " $whisperCount" else " +",
                    style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Modifier.holdVoice(enabled: Boolean, onHold: (Boolean) -> Unit): Modifier {
    val vibrateOnPress = rememberVoiceHaptics()
    val action by rememberUpdatedState(onHold)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed && !LocalAppearance.current.reducedMotion) 1.045f else 1f,
        label = "voicePress")
    return graphicsLayer { scaleX = scale; scaleY = scale }.pointerInput(enabled) {
        if (enabled) detectTapGestures(onPress = {
            pressed = true
            try {
                vibrateOnPress()
                action(true)
                tryAwaitRelease()
            } finally {
                action(false)
                pressed = false
            }
        })
    }
}
