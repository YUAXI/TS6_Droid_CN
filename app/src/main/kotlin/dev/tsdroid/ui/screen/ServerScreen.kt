package dev.tsdroid.ui.screen

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.tsdroid.bridge.AudioBridge
import dev.tsdroid.data.AwayStatus
import dev.tsdroid.data.PrivateConversations
import dev.tsdroid.han.R
import dev.tsdroid.service.WhisperManager
import dev.tsdroid.service.WhisperRouting
import dev.tsdroid.service.WhisperTargets
import dev.tsdroid.ui.component.AppBackground
import dev.tsdroid.ui.component.AwayStatusSheet
import dev.tsdroid.ui.component.ChannelPasswordDialog
import dev.tsdroid.ui.component.ChannelTree
import dev.tsdroid.ui.component.ChatView
import dev.tsdroid.ui.component.FileManagerDialog
import dev.tsdroid.ui.component.ChatWallpaper
import dev.tsdroid.ui.component.ChatPatternPicker
import dev.tsdroid.ui.component.ChatComposer
import dev.tsdroid.data.SettingsStore
import dev.tsdroid.ui.component.NicknameDialog
import dev.tsdroid.ui.component.ServerInfoSheet
import dev.tsdroid.ui.component.SessionDock
import dev.tsdroid.ui.component.TAB_SWITCH_MS
import dev.tsdroid.ui.component.SessionHeader
import dev.tsdroid.ui.component.ShareTarget
import dev.tsdroid.ui.component.UserPanelSheet
import dev.tsdroid.ui.component.WhisperListSheet
import dev.tsdroid.ui.component.WhisperTextSheet
import dev.tsdroid.ui.component.parseSpacer
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.viewmodel.ChatMessage
import dev.tsdroid.viewmodel.DownloadState
import dev.tsdroid.viewmodel.FileAttachment
import dev.tsdroid.viewmodel.ServerViewModel
import dev.tslib.Channel
import dev.tslib.ConnectionState
import dev.tslib.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerScreen(
    onBackToHome: () -> Unit,
    openChat: Boolean = false,
    viewModel: ServerViewModel = viewModel(),
) {
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    // Channels that refused a password-less move (so the prompt can be shown at
    // once next time), and the newest such demand from the server.
    val channelsNeedingPassword by viewModel.channelsNeedingPassword.collectAsStateWithLifecycle()
    val passwordRequiredFor by viewModel.passwordRequiredFor.collectAsStateWithLifecycle()
    val channelIcons by viewModel.channelIcons.collectAsStateWithLifecycle()
    val userAvatars by viewModel.avatars.collectAsStateWithLifecycle()
    val serverInfo = viewModel.serverInfo.collectAsStateWithLifecycle()
    // Uptime changes regularly. Only the details sheet needs the full snapshot.
    val serverTitle by remember(serverInfo) { derivedStateOf { serverInfo.value?.name } }
    val channelMessages by viewModel.channelMessages.collectAsStateWithLifecycle()
    val privateMessages by viewModel.privateMessages.collectAsStateWithLifecycle()
    val micMuted by viewModel.micMuted.collectAsStateWithLifecycle()
    val isPttMode by viewModel.isPttMode.collectAsStateWithLifecycle()
    val userVolumes by viewModel.userVolumes.collectAsStateWithLifecycle()
    val isOutputMuted by viewModel.isOutputMuted.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val unreadChannel by viewModel.unreadChannel.collectAsStateWithLifecycle()
    val unreadPrivate by viewModel.unreadPrivate.collectAsStateWithLifecycle()
    val showLinkThumbnails by viewModel.showLinkThumbnails.collectAsStateWithLifecycle()
    val autoLoadImages by viewModel.autoLoadImages.collectAsStateWithLifecycle()
    val mutedUserIds by viewModel.mutedUserIds.collectAsStateWithLifecycle()
    val whisperTalkingUserIds by viewModel.whisperTalkingUserIds.collectAsStateWithLifecycle()
    val serverGroups by viewModel.serverGroups.collectAsStateWithLifecycle()

    // Channel groups (id + name) for the member panel's channel-group row.
    val channelGroups by viewModel.channelGroups.collectAsStateWithLifecycle()
    val fileManagerOpen by viewModel.fileManagerOpen.collectAsStateWithLifecycle()
    val fileList by viewModel.fileList.collectAsStateWithLifecycle()
    val previewImageBitmap by viewModel.previewImageBitmap.collectAsStateWithLifecycle()
    val previewImageName by viewModel.previewImageName.collectAsStateWithLifecycle()
    val currentFilePath by viewModel.currentFilePath.collectAsStateWithLifecycle()
    val fileManagerLoading by viewModel.fileManagerLoading.collectAsStateWithLifecycle()
    val channelPermissions by viewModel.currentChannelPermissions.collectAsStateWithLifecycle()
    val reconnectStatus by viewModel.reconnectStatus.collectAsStateWithLifecycle()
    val micStatus by viewModel.micStatus.collectAsStateWithLifecycle()

    var chatOpen by remember { mutableStateOf(openChat) }
    val reduced = LocalAppearance.current.reducedMotion
    val chatPager = rememberPagerState { 2 }
    val chatTab = chatPager.settledPage
    val chatScope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    fun selectChat(tab: Int) {
        if (!chatOpen || reduced) chatPager.requestScrollToPage(tab)
        else chatScope.launch { chatPager.animateScrollToPage(tab, animationSpec = tween(TAB_SWITCH_MS)) }
        chatOpen = true
    }
    LaunchedEffect(chatTab) { focus.clearFocus() }
    var pickingPeer by remember { mutableStateOf(false) }
    val drafts = remember { mutableStateMapOf<String, String>() }
    // Conversations are identified by the peer's permanent uid, not by the session
    // client id: a reconnect used to reassign the client id and split one person
    // into several conversation chips.
    var pmTargetUid by remember { mutableStateOf<String?>(null) }
    var showVoiceDiagnostics by remember { mutableStateOf(false) }
    var showServerInfo by remember { mutableStateOf(false) }

    val selfId = viewModel.myClientId
    val onlinePeers = if (pickingPeer || pmTargetUid != null) {
        remember(users, selfId) {
            users.asSequence().filter { it.id != selfId }.associateBy { PrivateConversations.keyFor(it.uid, it.id) }
        }
    } else emptyMap()
    val pmTarget = pmTargetUid?.let { onlinePeers[it] }
    val self = remember(users, selfId) { users.find { it.id == selfId } }
    val roomId = self?.channelId
    val roomName = remember(channels, roomId) { channels.find { it.id == roomId }?.name }
        ?: stringResource(R.string.tab_channel)
    val myUid = self?.uid
    val avatarBusy by viewModel.avatarBusy.collectAsStateWithLifecycle()
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !myUid.isNullOrEmpty()) viewModel.changeAvatar(uri, myUid)
    }

    // 密聊 target list lives in the manager singleton; reading its Compose state
    // here is what repaints the indicators when a target is added or dropped.
    val whisperTargets = WhisperManager.targets
    var textRecipients by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    val whisperLabel = whisperTargetLabel(whisperTargets, users, channels, serverGroups)
    var whisperSheetOpen by remember { mutableStateOf(false) }
    // Channel waiting for its password (TS3 refuses the move without it).
    var channelPasswordTarget by remember { mutableStateOf<dev.tslib.Channel?>(null) }
    // Temporary-nickname dialog (own row's panel → 修改临时昵称).
    var nicknameDialogOpen by remember { mutableStateOf(false) }
    // 状态 (online / away / do-not-disturb), the desktop client's status menu.
    val awayStatus by viewModel.awayStatus.collectAsStateWithLifecycle()
    val awayMessage by viewModel.awayMessage.collectAsStateWithLifecycle()
    var awaySheetOpen by remember { mutableStateOf(false) }


    val context = LocalContext.current
    fun peerName(key: String): String =
        onlinePeers[key]?.nickname
            ?: privateMessages[key]?.lastOrNull { !it.isMe }?.sender
            ?: PrivateConversations.clientIdOf(key)?.let { context.getString(R.string.user_fallback, it) }
            ?: key

    val totalUnreadPrivate = unreadPrivate.values.sum()

    // One entry point for the whisper toggle, shared by the member row's inline
    // button and the long-press panel, so the feedback toast is identical.
    val toggleWhisperWithFeedback: (User) -> Unit = { user ->
        val toggled = viewModel.toggleWhisper(user)
        val key = PrivateConversations.keyFor(user.uid, user.id)
        val message = when {
            viewModel.whisperTargets.hasClient(key) ->
                context.getString(R.string.whisper_member_added, user.nickname)
            toggled ->
                context.getString(R.string.whisper_member_removed, user.nickname)
            else ->
                context.getString(R.string.whisper_list_full, WhisperRouting.MAX_TARGETS)
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // Sync chat state to ViewModel for unread tracking
    LaunchedEffect(chatOpen, chatTab, pmTargetUid) {
        viewModel.setChatState(chatOpen, chatTab, pmTargetUid)
    }

    DisposableEffect(Unit) {
        viewModel.bindToService()
        onDispose {}
    }
    // Leave this screen — home button or a session that ended on its own. Going home never drops the
    // connection; only the disconnect button above does that.
    // While the service is auto-reconnecting we stay here and show a banner instead.
    LaunchedEffect(connectionState, reconnectStatus.active) {
        if (connectionState == ConnectionState.DISCONNECTED && !reconnectStatus.active) {
            onBackToHome()
        }
    }
    if (connectionState == ConnectionState.DISCONNECTED && !reconnectStatus.active) return

    // The floating window is no longer driven from here: it belongs to the service, which shows it
    // when the app goes to the background. See TsConnectionService.setAppInForeground.


    val serverAddressLabel by viewModel.serverAddressLabel.collectAsStateWithLifecycle()


    // Member panel is shared by tap and long press.
    var userPanelUserId by remember { mutableStateOf<Int?>(null) }

    if (showServerInfo) {
        ServerInfoSheet(
            info = serverInfo.value,
            address = serverAddressLabel,
            onDismiss = { showServerInfo = false },
        )
    }

    val back: () -> Unit = {
        when {
            fileManagerOpen -> viewModel.closeFileManager()
            chatOpen -> chatOpen = false
            else -> onBackToHome()
        }
    }
    BackHandler(enabled = chatOpen || fileManagerOpen) { back() }
    val prefs = LocalAppearance.current
    val settings = remember(context) { SettingsStore(context) }
    if (showVoiceDiagnostics) {
        VoiceDiagnosticsSheet(viewModel, settings) { showVoiceDiagnostics = false }
    }
    val receivedPreviews by settings.receivedPreviews.collectAsStateWithLifecycle(initialValue = false)
    val editScope = rememberCoroutineScope()
    var choosePattern by remember { mutableStateOf(false) }
    val speakers = if (chatOpen && chatTab == 0) {
        remember(users, roomId) {
            users.asSequence().filter { it.channelId == roomId && it.isTalking }.joinToString { it.nickname }
        }
    } else ""
    val serverName = serverTitle ?: stringResource(R.string.server)
    Box(modifier = Modifier.fillMaxSize()) {
        AppBackground()
        AnimatedVisibility(chatOpen, enter = fadeIn(tween(if (reduced) 0 else 190)),
            exit = fadeOut(tween(if (reduced) 0 else 165))) {
            ChatWallpaper(prefs.chatPattern, Modifier.fillMaxSize().graphicsLayer())
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            topBar = {
                Column {
                    SessionHeader(
                        chat = chatOpen,
                        peerAvatar = if (chatTab == 1) pmTargetUid?.let { userAvatars[it] } else null,
                        onWallpaper = { choosePattern = true },
                        title = when {
                            fileManagerOpen -> stringResource(R.string.file_manager)
                            chatOpen && chatTab == 1 -> pmTargetUid?.let(::peerName) ?: stringResource(R.string.tab_private)
                            chatOpen -> roomName
                            else -> serverName
                        },
                        subtitle = when {
                            !chatOpen -> roomName
                            chatTab == 1 && pmTargetUid != null && pmTarget == null -> stringResource(R.string.whisper_target_offline)
                            chatTab == 1 -> roomName
                            speakers.isNotEmpty() -> stringResource(R.string.state_live) + " · " + speakers
                            else -> serverName
                        },
                        inPanel = chatOpen || fileManagerOpen,
                        status = awayStatus,
                        outputMuted = isOutputMuted,
                        onBack = back,
                        onStatus = { awaySheetOpen = true },
                        onOutput = viewModel::toggleOutputMute,
                        onAudio = { showVoiceDiagnostics = true },
                        onInfo = { showServerInfo = true },
                        onFiles = {
                            chatOpen = false
                            viewModel.toggleFileManager()
                        },
                        onMode = viewModel::toggleVoiceMode,
                        onDisconnect = viewModel::disconnect,
                    )
                    // Connection / microphone health, so a silent failure is never invisible again
                    if (reconnectStatus.active) {
                        StatusBanner(
                            text = stringResource(
                                R.string.reconnect_in_progress,
                                maxOf(reconnectStatus.attempt, 1),
                            ),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    } else if (micStatus == AudioBridge.MicStatus.UNAVAILABLE) {
                        StatusBanner(
                            text = stringResource(R.string.mic_unavailable_warning),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            },
            bottomBar = {
                SessionDock(
                    channel = roomName,
                    selectedTab = if (chatOpen) chatTab else -1,
                    pager = if (chatOpen) chatPager else null,
                    onTab = { tab ->
                        if (fileManagerOpen) viewModel.closeFileManager()
                        selectChat(tab)
                    },
                    channelUnread = unreadChannel,
                    privateUnread = totalUnreadPrivate,
                    ptt = isPttMode,
                    micMuted = micMuted,
                    dnd = awayStatus == AwayStatus.DND,
                    whisperCount = whisperTargets.size,
                    whisperNames = whisperLabel,
                    onTargets = { whisperSheetOpen = true },
                    onWhisperText = { textRecipients = viewModel.whisperTextRecipients() },
                    onTalk = viewModel::setPushToTalk,
                    onMode = viewModel::toggleMicrophone,
                    onWhisper = { pressed ->
                        if (pressed) {
                            if (!viewModel.beginWhisperHold()) whisperSheetOpen = true
                        } else viewModel.endWhisperHold()
                    },
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                // Channel tree —full screen
                ChannelTree(
                    channels = channels,
                    users = users,
                    onChannelClick = { channelId ->
                        // Just move. A client that may ignore channel passwords
                        // (admins) walks straight in, like the desktop client; for
                        // everybody else the server refuses and the native layer
                        // reports that refusal as an event, which opens the prompt
                        // below. A channel that asked for a password once asks at
                        // once on the next tap, without another failed move.
                        val channel = channels.find { it.id == channelId }
                        if (channel?.hasPassword == true && channelId in channelsNeedingPassword) {
                            channelPasswordTarget = channel
                        } else {
                            viewModel.moveToChannel(channelId)
                        }
                    },
                    onUserClick = { user -> userPanelUserId = user.id },
                    onUserLongClick = { user -> viewModel.toggleMuteUser(user.id) },
                    onUserLongPress = { user ->
                        // The own row opens the same panel to read your own server
                        // groups; the interactive sections hide themselves for self.
                        userPanelUserId = user.id
                    },
                    onChannelLongPress = { channel ->
                        // Long-press a channel to whisper to everyone in it (TS3 whisper
                        // list semantics: whole channels are targets too).
                        val toggled = viewModel.toggleChannelWhisper(channel.id)
                        val message = when {
                            viewModel.whisperTargets.hasChannel(channel.id) ->
                                context.getString(R.string.whisper_channel_added, channel.name)
                            toggled ->
                                context.getString(R.string.whisper_channel_removed, channel.name)
                            else ->
                                context.getString(
                                    R.string.whisper_list_full,
                                    WhisperRouting.MAX_TARGETS,
                                )
                        }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    },
                    onWhisperClick = { user -> toggleWhisperWithFeedback(user) },
                    mutedUserIds = mutedUserIds,
                    whisperChannelIds = whisperTargets.channels.toSet(),
                    whisperTargetKeys = whisperTargets.clients.toSet(),
                    whisperTalkingUserIds = whisperTalkingUserIds,
                    whisperModeActive = WhisperManager.isRouted,
                    channelIcons = channelIcons,
                    userAvatars = userAvatars,
                    selfId = viewModel.myClientId,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (chatOpen || fileManagerOpen) 0f else 1f }
                        .padding(horizontal = 8.dp),
                )

                if (chatOpen || fileManagerOpen) {
                    // Empty areas of an overlay must never activate a channel or member underneath.
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    })
                }
                // File manager —slides up from bottom, fills content area
                val fileManagerProgress by animateFloatAsState(
                    targetValue = if (fileManagerOpen) 0f else 1f,
                    animationSpec = tween(if (reduced) 0 else 230),
                    label = "fileManager",
                )
                val fileManagerVisible by remember { derivedStateOf { fileManagerProgress < 1f } }
                if (fileManagerOpen || fileManagerVisible) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationY = size.height * fileManagerProgress },
                    ) {
                        FileManagerDialog(
                            currentPath = currentFilePath,
                            files = fileList,
                            isLoading = fileManagerLoading,
                            users = users,
                            permissionHints = channelPermissions,
                            onNavigateToFolder = { viewModel.navigateToFolder(it) },
                            onNavigateUp = { viewModel.navigateUp() },
                            onRefresh = { viewModel.refreshFileList() },
                            onDownload = { viewModel.downloadFileFromManager(it) },
                            onDelete = { viewModel.deleteFileInChannel(it) },
                            onRename = { old, new -> viewModel.renameFileInChannel(old, new) },
                            onCreateDirectory = { viewModel.createDirectoryInChannel(it) },
                            onUploadFile = { name, data -> viewModel.uploadFileToChannel(name, data) },
                            onShareFile = { target, name, size ->
                                when (target) {
                                    is ShareTarget.Channel -> viewModel.shareFile(null, name, size)
                                    is ShareTarget.PrivateMessage -> viewModel.shareFile(target.peerKey, name, size)
                                }
                            },
                            onDismiss = { viewModel.closeFileManager() },
                            onPreviewImage = { fileName ->
                                viewModel.previewImageFile(fileName)
                            },
                        )
                    }
                }

                // Each page owns its scroll position, draft and reply. Read receipts use settledPage.
                AnimatedVisibility(
                    visible = chatOpen,
                    enter = fadeIn(tween(if (reduced) 0 else 160)) +
                        slideInVertically(tween(if (reduced) 0 else 245)) { it / 7 },
                    exit = fadeOut(tween(if (reduced) 0 else 125)) +
                        slideOutVertically(tween(if (reduced) 0 else 180)) { it / 8 },
                ) {
                    HorizontalPager(state = chatPager, modifier = Modifier.fillMaxSize()) { page ->
                        val draftKey = if (page == 0) "room:$roomId" else "peer:$pmTargetUid"
                        ChatPanel(
                            chatTab = page,
                            avatarFor = { message ->
                                val uid = when {
                                    message.isMe -> myUid
                                    !message.senderUid.isNullOrEmpty() -> message.senderUid
                                    page == 1 -> pmTargetUid
                                    else -> users.singleOrNull {
                                        it.nickname == message.sender && (message.senderId == 0 || message.senderId == it.id)
                                    }?.uid
                                }
                                uid?.let { userAvatars[it] }
                            },
                            channelMessages = channelMessages,
                            privateMessages = pmTargetUid?.let { privateMessages[it] }.orEmpty(),
                            messageText = drafts[draftKey].orEmpty(),
                            onMessageChange = { drafts[draftKey] = it },
                            pmTarget = pmTarget,
                            onPickPeer = { pickingPeer = true },
                            onSend = { body ->
                                if (page == 0) viewModel.sendChannelMessage(body)
                                else pmTargetUid?.let { viewModel.sendPrivateMessage(it, body) }
                                drafts.remove(draftKey)
                            },
                            conversation = draftKey,
                            receivedPreviews = receivedPreviews,
                            showLinkThumbnails = showLinkThumbnails,
                            autoLoadImages = autoLoadImages,
                            canUploadFiles = (channelPermissions and dev.tslib.Channel.PERM_FILE_UPLOAD) != 0L,
                            onUploadFile = { fileName, data ->
                                viewModel.uploadAndSendFile(fileName, data, page == 1, pmTargetUid)
                            },
                            onDownload = { attachment -> viewModel.downloadAttachment(attachment) },
                        )
                    }
                }
            }
    }

    if (choosePattern) {
        dev.tsdroid.ui.component.GlassBottomSheet(onDismissRequest = { choosePattern = false }) {
            ChatPatternPicker(prefs.chatPattern) { pattern ->
                editScope.launch { settings.setAppearance(prefs.copy(chatPattern = pattern)) }
                choosePattern = false
            }
        }
    }
    if (pickingPeer) {
        val online = onlinePeers.keys
        val peers = PrivateConversations.pickerKeys(online, privateMessages.keys, unreadPrivate)
        dev.tsdroid.ui.component.GlassBottomSheet(onDismissRequest = { pickingPeer = false },
            modifier = Modifier.imePadding()) {
            Text(stringResource(R.string.target_members), style = MaterialTheme.typography.titleMedium)
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 390.dp)) {
                items(peers.size) { i ->
                    val peer = peers[i]
                    TextButton(onClick = {
                        pmTargetUid = peer
                        pickingPeer = false
                    }) {
                        Icon(if (peer == pmTargetUid) AppIcons.Confirm else AppIcons.Profile, null)
                        Spacer(Modifier.width(10.dp))
                        Text(peerName(peer), Modifier.weight(1f))
                        if (peer !in online) Text(stringResource(R.string.whisper_target_offline))
                        val unread = unreadPrivate[peer] ?: 0
                        if (unread > 0) Badge { Text(unread.toString()) }
                    }
                }
            }
            TextButton(onClick = { pickingPeer = false }) { Text(stringResource(R.string.cancel)) }
        }
    }

    // 密聊 list editor — desktop-equivalent target picker (clients / channels / groups)
    if (whisperSheetOpen) {
        LaunchedEffect(Unit) { viewModel.refreshGroupLists() }
        val online = users.filter { it.id != viewModel.myClientId }.associate {
            PrivateConversations.keyFor(it.uid, it.id) to it.nickname
        }
        val offline = stringResource(R.string.whisper_target_offline)
        WhisperListSheet(
            targets = whisperTargets,
            groups = serverGroups,
            channels = channels.filter { parseSpacer(it.name) == null },
            members = (whisperTargets.clients + online.keys).distinct().map { it to (online[it] ?: offline) },
            membersOfGroup = viewModel::onlineMembersOfGroup,
            onApply = { next ->
                if (WhisperManager.replaceTargets(next)) whisperSheetOpen = false
                else Toast.makeText(context, R.string.target_busy, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { whisperSheetOpen = false },
        )
    }
    textRecipients?.let { recipients ->
        WhisperTextSheet(
            recipients = recipients,
            onDismiss = { textRecipients = null },
            onSend = { text ->
                recipients.forEach { (key, _) -> viewModel.sendPrivateMessage(key, text) }
                textRecipients = null
            },
        )
    }

    // Temporary nickname: applies to this connection only, and the identity file
    // is never touched (see ServerViewModel.changeTemporaryNickname).
    if (nicknameDialogOpen) {
        val selfName = users.firstOrNull { it.id == viewModel.myClientId }?.nickname ?: ""
        NicknameDialog(
            currentNickname = selfName,
            onConfirm = { nickname -> viewModel.changeTemporaryNickname(nickname) },
            onDismiss = { nicknameDialogOpen = false },
        )
    }

    // Password prompt, opened when the native layer reports that the server
    // refused our move into a protected channel. Unconditional clients (admins)
    // never produce that event, so they are never asked.
    LaunchedEffect(passwordRequiredFor) {
        val channelId = passwordRequiredFor ?: return@LaunchedEffect
        channels.find { it.id == channelId && it.id != roomId }
            ?.let { channelPasswordTarget = it }
        viewModel.clearPasswordRequired()
    }
    LaunchedEffect(roomId, channels, channelPasswordTarget) {
        val target = channelPasswordTarget ?: return@LaunchedEffect
        if (roomId == target.id || channels.none { it.id == target.id }) {
            channelPasswordTarget = null
        }
    }
    channelPasswordTarget?.let { channel ->
        ChannelPasswordDialog(
            channelName = channel.name,
            passwordKnown = channel.hasPassword,
            onConfirm = { password ->
                viewModel.moveToChannel(channel.id, password)
                channelPasswordTarget = null
            },
            onDismiss = { channelPasswordTarget = null },
        )
    }

    // Per-user panel (volume / mute / info) — long-press a user row
    val panelUser = users.find { it.id == userPanelUserId }

    // The panel names the member's groups, and the answers to both group list
    // requests may not have arrived yet when it opens.
    LaunchedEffect(userPanelUserId) {
        if (userPanelUserId != null) viewModel.refreshGroupLists()
    }
    UserPanelSheet(
        user = panelUser,
        avatar = panelUser?.uid?.let { userAvatars[it] },
        volumeDb = userPanelUserId?.let { userVolumes[it] } ?: 0f,
        isMuted = userPanelUserId != null && userPanelUserId in mutedUserIds,
        onVolumeChange = { db -> userPanelUserId?.let { viewModel.setUserVolumeDb(it, db, commit = false) } },
        onVolumeCommit = { db -> userPanelUserId?.let { viewModel.setUserVolumeDb(it, db, commit = true) } },
        onToggleMute = { userPanelUserId?.let { viewModel.toggleMuteUser(it) } },
        onPrivateMessage = {
            val id = userPanelUserId
            if (id != null) {
                // Open the conversation under the peer's uid, matching every other
                // entry point into private chat.
                users.find { it.id == id }?.let { pmTargetUid = PrivateConversations.keyFor(it.uid, it.id) }
                selectChat(1)
            }
            userPanelUserId = null
        },
        onDismiss = { userPanelUserId = null },
        isWhisperTarget = panelUser?.let {
            viewModel.whisperTargets.hasClient(PrivateConversations.keyFor(it.uid, it.id))
        } ?: false,
        onToggleWhisper = { panelUser?.let { toggleWhisperWithFeedback(it) } },
        isSelf = panelUser != null && panelUser.id == viewModel.myClientId,
        knownServerGroups = serverGroups,
        knownChannelGroups = channelGroups,
        avatarBusy = avatarBusy,
        onChangeAvatar = { avatarPicker.launch("image/*") },
        onChangeNickname = {
            // Close the panel first: two glass overlays stacked read as a bug.
            userPanelUserId = null
            nicknameDialogOpen = true
        },
        onChangeStatus = {
            userPanelUserId = null
            awaySheetOpen = true
        },
    )

    // Status is accessible from the header and the local member panel.
    if (awaySheetOpen) {
        AwayStatusSheet(
            status = awayStatus,
            message = awayMessage,
            onSave = viewModel::setAwayStatus,
            onDismiss = { awaySheetOpen = false },
        )
    }

    // Image preview overlay (bitmap is pre-decoded off the main thread)
    if (previewImageBitmap != null) {
        Dialog(onDismissRequest = { viewModel.closePreview() }) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .clipToBounds()
                    .clickable { viewModel.closePreview() },
                contentAlignment = Alignment.Center,
            ) {
                previewImageBitmap?.let { bitmap ->
                    androidx.compose.foundation.Image(
                        bitmap = bitmap,
                        contentDescription = previewImageName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatPanel(
    chatTab: Int,
    avatarFor: (ChatMessage) -> ImageBitmap?,
    channelMessages: List<ChatMessage>,
    privateMessages: List<ChatMessage>,
    messageText: String,
    onMessageChange: (String) -> Unit,
    pmTarget: User?,
    onPickPeer: () -> Unit,
    onSend: (String) -> Unit,
    conversation: String,
    receivedPreviews: Boolean,
    showLinkThumbnails: Boolean,
    autoLoadImages: Boolean = false,
    canUploadFiles: Boolean = true,
    onUploadFile: (String, ByteArray) -> Unit = { _, _ -> },
    onDownload: ((FileAttachment) -> StateFlow<DownloadState>)? = null,
) {
    val context = LocalContext.current
    val uploadScope = rememberCoroutineScope()
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploadScope.launch {
            var fileName: String? = null
            var data: ByteArray? = null
            var tooLarge = false
            // Reading (up to 10 MB) must not happen on the main thread
            withContext(Dispatchers.IO) {
                try {
                    val cursor = context.contentResolver.query(uri, null, null, null, null)
                    val nameIndex = cursor?.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME) ?: -1
                    val sizeIndex = cursor?.getColumnIndex(android.provider.OpenableColumns.SIZE) ?: -1
                    cursor?.moveToFirst()
                    fileName = if (nameIndex >= 0) cursor?.getString(nameIndex) ?: "file" else "file"
                    val fileSize = if (sizeIndex >= 0) cursor?.getLong(sizeIndex) ?: -1L else -1L
                    cursor?.close()
                    if (fileSize > 10_485_760) {
                        tooLarge = true
                        return@withContext
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.readBytes()
                        ?: return@withContext
                    if (bytes.size > 10_485_760) {
                        tooLarge = true
                    } else {
                        data = bytes
                    }
                } catch (_: Exception) {
                }
            }
            when {
                data != null && fileName != null -> onUploadFile(fileName!!, data!!)
                tooLarge -> Toast.makeText(context, R.string.file_too_large, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val canSend = chatTab == 0 || pmTarget != null
    var quote by remember(conversation) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
        if (chatTab == 1) {
            TextButton(onClick = onPickPeer, modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(24.dp))) {
                Icon(AppIcons.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.target_members))
            }
        }

        // Messages
        val messages = when (chatTab) {
            0 -> channelMessages
            1 -> privateMessages
            else -> emptyList()
        }
        ChatView(
            avatarFor = avatarFor,
            messages = messages,
            receivedPreviews = receivedPreviews,
            showLinkThumbnails = showLinkThumbnails,
            autoLoadImages = autoLoadImages,
            onDownload = onDownload,
            onQuote = if (canSend) { value -> quote = value } else null,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )

        ChatComposer(
            value = messageText,
            onChange = onMessageChange,
            enabled = canSend,
            placeholder = if (chatTab == 0) stringResource(R.string.message_channel_placeholder)
                else if (pmTarget == null) stringResource(R.string.target_members)
                else stringResource(R.string.message_private_placeholder, pmTarget.nickname),
            quote = quote,
            onCancelQuote = { quote = null },
            onAttach = if (canUploadFiles) ({ filePickerLauncher.launch("*/*") }) else null,
            onSend = {
                onSend(quote?.let { "› $it\n$messageText" } ?: messageText)
                quote = null
            },
        )
    }
}

/** Inline status strip used for reconnect / microphone health warnings. */
@Composable
private fun StatusBanner(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun whisperTargetLabel(
    targets: WhisperTargets,
    users: List<User>,
    channels: List<Channel>,
    groups: List<dev.tslib.ServerGroup>,
): String? {
    if (targets.isEmpty) return null
    val offline = stringResource(R.string.whisper_target_offline)
    val names = buildList {
        targets.clients.forEach { key ->
            val user = users.firstOrNull { PrivateConversations.keyFor(it.uid, it.id) == key }
            add(user?.nickname ?: offline)
        }
        targets.channels.forEach { id ->
            add(channels.firstOrNull { it.id == id }?.name ?: "#$id")
        }
        targets.groups.forEach { id ->
            val group = groups.firstOrNull { it.id == id }
            add(group?.name ?: stringResource(R.string.whisper_group_fallback, id))
        }
    }
    return names.joinToString(", ")
}
