package dev.tsdroid.ui.screen

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.tsdroid.han.R
import dev.tsdroid.service.TsConnectionService
import dev.tsdroid.ui.component.AppBackground
import dev.tsdroid.ui.component.ChannelTree
import dev.tsdroid.ui.component.CompactTopBar
import dev.tsdroid.ui.component.AppCard
import dev.tsdroid.ui.component.GlassDialog
import dev.tsdroid.ui.component.GlassMenuItem
import dev.tsdroid.ui.component.LiquidGlassNavBar
import dev.tsdroid.ui.component.LiquidGlassNavItem
import dev.tsdroid.ui.component.AppPanel
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.viewmodel.ConnectionViewModel
import dev.tslib.ConnectionState
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionScreen(
    onConnected: () -> Unit,
    onChat: () -> Unit,
    onNavigateToAbout: () -> Unit,
    viewModel: ConnectionViewModel = viewModel(),
) {
    val address by viewModel.address.collectAsStateWithLifecycle()
    val nickname by viewModel.nickname.collectAsStateWithLifecycle()
    val password by viewModel.password.collectAsStateWithLifecycle()
    val channel by viewModel.channel.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val bookmarkIcons by viewModel.bookmarkIcons.collectAsStateWithLifecycle()
    val autoReconnect by viewModel.autoReconnect.collectAsStateWithLifecycle()
    val editingIndex by viewModel.editingIndex.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val browsedChannels by viewModel.browsedChannels.collectAsStateWithLifecycle()
    val isBrowsing by viewModel.isBrowsing.collectAsStateWithLifecycle()
    val showChannelPicker by viewModel.showChannelPicker.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var deleteConfirmIndex by remember { mutableStateOf<Int?>(null) }
    var showBottomSheet by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf<Int?>(null) }
    val reduced = LocalAppearance.current.reducedMotion
    BackHandler(enabled = section != null) { section = null }

    var menuIndex by remember { mutableStateOf<Int?>(null) }
    var menuAnchorRight by remember { mutableFloatStateOf(0f) }
    var menuAnchorBottom by remember { mutableFloatStateOf(0f) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    // Both overlays live inside this screen instead of a window of their own, so they have to claim
    // the back gesture themselves: a ModalBottomSheet and a DropdownMenu used to do it for us, and
    // without it back would leave the screen with a half-filled form still pinned open.
    BackHandler(enabled = showBottomSheet) {
        showBottomSheet = false
        viewModel.cancelEdit()
    }
    BackHandler(enabled = menuIndex != null) { menuIndex = null }

    // The two tabs are pages: swipe left/right to switch them, and the floating bar follows. Tapping
    // the bar animates the pager, swiping the pager moves the selection — both directions, one state.
    val pagerState = rememberPagerState(pageCount = { 2 })
    val pagerDragging by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { selectedTab = it }
    }

    // The connection sheet can be dragged down to dismiss it, like the sheet it replaces.
    val sheetOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(showBottomSheet) { if (!showBottomSheet) sheetOffset.snapTo(0f) }

    // True while an in-place overlay (the sheet or the bookmark menu) floats above the tab content:
    // the Scaffold is composed below the floating bar, so it has to outrank it while one is open.
    // Dialogs do not need this — they render through GlassOverlayHost at the root of the app.
    val overlayOpen = showBottomSheet || menuIndex != null

    val isConnecting = connectionState == ConnectionState.CONNECTING

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(permissions.toTypedArray())
        // Only once per process: coming back here while a session runs must stay here, not bounce
        // straight back into the server screen.
        viewModel.resumeExistingConnectionOnce(onConnected)
    }

    LaunchedEffect(autoReconnect) {
        if (autoReconnect) {
            viewModel.tryAutoReconnect(onConnected)
        }
    }

    // A session that is still running lives in the service, which is the only thing that knows when
    // it ends — the server screen is gone by then. Tracking it here keeps the pill above honest.
    LaunchedEffect(Unit) {
        // Coming back here after disconnecting: the service has already stopped itself, so the
        // "connected" state this screen still holds from before is stale. Clear it before waiting.
        if (TsConnectionService.instance?.hasActiveConnection() != true) {
            viewModel.observeServiceState(ConnectionState.DISCONNECTED)
        }
        var attempts = 0
        while (TsConnectionService.instance == null && attempts < 50) {
            delay(100)
            attempts++
        }
        val service = TsConnectionService.instance ?: return@LaunchedEffect
        service.tsClient.state.collect { viewModel.observeServiceState(it) }
    }
    val sessionRunning = connectionState == ConnectionState.CONNECTED

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootSize = it.size },
    ) {
        AppBackground()

        // Floating tab bar: laid over the content instead of taking a Scaffold.bottomBar slot, so it
        // reserves no height and the content area keeps the whole screen. zIndex keeps it above the
        // Scaffold (drawn later) even though it is declared first.
        AnimatedVisibility(
            visible = section == null,
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(1f),
            enter = if (reduced) EnterTransition.None else fadeIn(tween(170)) +
                slideInVertically(tween(225)) { it / 2 },
            exit = if (reduced) ExitTransition.None else fadeOut(tween(120)) +
                slideOutVertically(tween(155)) { it / 2 },
        ) {
            LiquidGlassNavBar(
                items = listOf(
                    LiquidGlassNavItem(AppIcons.Home, stringResource(R.string.tab_home)),
                    LiquidGlassNavItem(AppIcons.Settings, stringResource(R.string.tab_settings)),
                ),
                selectedIndex = selectedTab,
                pagePosition = if (pagerDragging) pagerState.currentPage + pagerState.currentPageOffsetFraction else null,
                onSelect = { index ->
                    selectedTab = index
                    scope.launch { if (reduced) pagerState.scrollToPage(index) else pagerState.animateScrollToPage(index) }
                },
            )
        }

        Scaffold(
            // The overlays above are composed inside this Scaffold, and the floating tab bar is its
            // sibling at zIndex 1: while an overlay is open the Scaffold has to outrank the bar,
            // otherwise the bar is drawn over the sheet and covers its buttons.
            modifier = Modifier.zIndex(if (overlayOpen) 2f else 0f),
            containerColor = Color.Transparent,
            topBar = {
                AnimatedContent(
                    targetState = section,
                    transitionSpec = {
                        if (reduced) EnterTransition.None togetherWith ExitTransition.None
                        else pageEnter(targetState != null) togetherWith pageExit(targetState != null)
                    },
                    label = "settingsHeader",
                ) { headerSection ->
                    CompactTopBar(
                        title = stringResource(headerSection ?: if (selectedTab == 0) R.string.app_name else R.string.tab_settings),
                        height = 58.dp,
                        navigationIcon = if (headerSection == null) null else ({
                            IconButton(onClick = { section = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                            }
                        }),
                        actions = {
                            if (selectedTab == 0) {
                                AppCard(
                                    modifier = Modifier.padding(end = 8.dp).size(44.dp).clickable { showBottomSheet = true },
                                    shape = CircleShape,
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(AppIcons.Add, stringResource(R.string.add_server), tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            } else if (sessionRunning && headerSection == null) {
                                RunningSessionPill(onConnected)
                            }
                        },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { padding ->
            // The tabs are real pages now: swipe between them, and the bar keeps up in both
            // directions. The old hand-rolled alpha/translation swap is gone with it.
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = section == null && !overlayOpen,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                // Keep the off-screen tab composed: its scroll position and expansion state would
                // otherwise reset every time the user swipes away and back.
                beyondViewportPageCount = 1,
            ) { page ->
                if (page == 0) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 15.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (sessionRunning) {
                            ActiveSessionCard(onConnected, onChat)
                        }
                        if (bookmarks.isEmpty()) {
                            AppCard(modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(AppIcons.Server, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.no_connection), style = MaterialTheme.typography.bodyMedium)
                                    Button(onClick = { showBottomSheet = true }) {
                                        Text(stringResource(R.string.add_server))
                                    }
                                }
                            }
                        } else {
                            Text(stringResource(R.string.my_bookmarks), Modifier.padding(start = 6.dp, top = 6.dp),
                                style = MaterialTheme.typography.labelLarge)
                            bookmarks.forEachIndexed { index, bookmark ->
                                AppCard(
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        val icon = if (bookmark.iconId != 0L) bookmarkIcons[bookmark.iconId] else null
                                        if (icon != null) {
                                            Image(
                                                bitmap = icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(32.dp),
                                                contentScale = ContentScale.Fit,
                                            )
                                        } else {
                                            Box(
                                                Modifier.size(40.dp).background(
                                                    MaterialTheme.colorScheme.primaryContainer,
                                                    RoundedCornerShape(14.dp),
                                                ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(AppIcons.Server, null, Modifier.size(22.dp),
                                                    tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        // Deliberately no address line: the home list is the screen users
                                        // screenshot most, and a server's address is exactly what should not
                                        // travel with that screenshot. The name (and the server's own icon
                                        // above) is enough to pick the right entry.
                                        Text(
                                            text = bookmark.serverName ?: bookmark.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f),
                                        )
                                        FilledTonalButton(
                                            contentPadding = PaddingValues(horizontal = 14.dp),
                                            onClick = { viewModel.connectBookmark(bookmark, onConnected) },
                                            enabled = !isConnecting,
                                        ) {
                                            Text(stringResource(R.string.connect))
                                        }
                                        var anchorRight by remember { mutableFloatStateOf(0f) }
                                        var anchorBottom by remember { mutableFloatStateOf(0f) }
                                        IconButton(
                                            onClick = {
                                                menuIndex = index
                                                menuAnchorRight = anchorRight
                                                menuAnchorBottom = anchorBottom
                                            },
                                            modifier = Modifier.onGloballyPositioned { coordinates ->
                                                val position = coordinates.positionInRoot()
                                                anchorRight = position.x + coordinates.size.width
                                                anchorBottom = position.y + coordinates.size.height
                                            },
                                        ) {
                                            Icon(AppIcons.More, contentDescription = stringResource(R.string.more_actions), Modifier.size(21.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(84.dp).navigationBarsPadding())
                    }
                } else {
                    SettingsPage(
                        section = section,
                        onSection = { section = it },
                        onNavigateToAbout = onNavigateToAbout,
                        autoReconnect = autoReconnect,
                        onAutoReconnectChange = { viewModel.setAutoReconnect(it) },
                    )
                }
            }

            deleteConfirmIndex?.let { idx ->
                val bookmarkName = bookmarks.getOrNull(idx)?.let { it.serverName ?: it.name } ?: ""
                GlassDialog(
                    onDismissRequest = { deleteConfirmIndex = null },
                    title = stringResource(R.string.remove),
                    body = {
                        Text(
                            text = stringResource(R.string.confirm_delete, bookmarkName),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = { deleteConfirmIndex = null }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            viewModel.removeBookmark(idx)
                            deleteConfirmIndex = null
                        }) {
                            Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                        }
                    },
                )
            }

            if (showChannelPicker) {
                GlassDialog(
                    onDismissRequest = { viewModel.showChannelPicker.value = false },
                    title = stringResource(R.string.select_channel),
                    body = {
                        ChannelTree(
                            channels = browsedChannels,
                            users = emptyList(),
                            onChannelClick = { viewModel.selectChannel(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .height(400.dp),
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = { viewModel.showChannelPicker.value = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                )
            }

            menuIndex?.let { index ->
                Box(modifier = Modifier.fillMaxSize().zIndex(3f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // Swallows the dismissing tap and keeps what is behind it out of reach.
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { menuIndex = null },
                    )
                    AppCard(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            // A fixed width, hung from the icon's right edge: without it the rows
                            // would fill the whole screen, because a card measures itself from its
                            // widest child.
                            .width(156.dp)
                            .offset {
                                IntOffset(
                                    x = (menuAnchorRight - rootSize.width).toInt(),
                                    y = menuAnchorBottom.toInt() + with(density) { 4.dp.roundToPx() },
                                )
                            },
                        shape = RoundedCornerShape(18.dp),
                        elevation = 6.dp,
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        // A Column, not two more children of the card's Box: two children of a Box are
                        // two children stacked on top of each other, which painted the labels over
                        // one another.
                        Column {
                            GlassMenuItem(AppIcons.Edit, stringResource(R.string.edit)) {
                                menuIndex = null
                                // The list can have changed under the menu; never index into it blindly.
                                bookmarks.getOrNull(index)?.let { bookmark ->
                                    viewModel.editBookmark(bookmark, index)
                                    showBottomSheet = true
                                }
                            }
                            GlassMenuItem(
                                icon = AppIcons.Trash,
                                label = stringResource(R.string.remove),
                                destructive = true,
                            ) {
                                menuIndex = null
                                deleteConfirmIndex = index
                            }
                        }
                    }
                }
            }

            if (showBottomSheet) {
                Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.32f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                showBottomSheet = false
                                viewModel.cancelEdit()
                            },
                    )
                    AppPanel(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .offset { IntOffset(0, sheetOffset.value.roundToInt()) }
                            // Draggable downwards to dismiss, the way a sheet behaves; the scrim and
                            // the back gesture also close it.
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { delta ->
                                    scope.launch {
                                        // Only downwards: the panel is anchored to the bottom edge.
                                        sheetOffset.snapTo((sheetOffset.value + delta).coerceAtLeast(0f))
                                    }
                                },
                                onDragStopped = { velocity ->
                                    val draggedFar = sheetOffset.value > with(density) { 96.dp.toPx() }
                                    if (draggedFar || velocity > 1200f) {
                                        showBottomSheet = false
                                        viewModel.cancelEdit()
                                        sheetOffset.snapTo(0f)
                                    } else {
                                        sheetOffset.animateTo(0f, spring())
                                    }
                                },
                            )
                            // Keeps the panel above the keyboard while a field is being typed in.
                            .imePadding(),
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        elevation = 10.dp,
                        contentPadding = PaddingValues(0.dp),
                    ) { contentColor ->
                        CompositionLocalProvider(LocalContentColor provides contentColor) {
                            val isEditing = editingIndex >= 0
                            val glassTextFieldColors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.26f),
                                focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.44f),
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 24.dp),
                            ) {
                                // The handle is the drag target, and it sits outside the scrolling area so
                                // that a drag on it can never be swallowed by the field list's own scroll.
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .padding(top = 8.dp, bottom = 6.dp)
                                        .width(36.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(LocalContentColor.current.copy(alpha = 0.3f)),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        // fill = false: the panel wraps its content, and only when the
                                        // keyboard squeezes it do the fields start to scroll.
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        stringResource(if (isEditing) R.string.edit_bookmark else R.string.manual_connection),
                                        style = MaterialTheme.typography.titleLarge,
                                    )

                                    OutlinedTextField(
                                    value = address,
                                    onValueChange = { viewModel.address.value = it },
                                    label = { Text(stringResource(R.string.server_address)) },
                                    placeholder = { Text(stringResource(R.string.server_address_placeholder)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    maxLines = 1,
                                    enabled = !isConnecting,
                                    colors = glassTextFieldColors,
                                )

                                    OutlinedTextField(
                                    value = nickname,
                                    onValueChange = { viewModel.nickname.value = it },
                                    label = { Text(stringResource(R.string.nickname)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    maxLines = 1,
                                    enabled = !isConnecting,
                                    colors = glassTextFieldColors,
                                )

                                    OutlinedTextField(
                                    value = password,
                                    onValueChange = { viewModel.password.value = it },
                                    label = { Text(stringResource(R.string.password_optional)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    maxLines = 1,
                                    enabled = !isConnecting,
                                    visualTransformation = PasswordVisualTransformation(),
                                    colors = glassTextFieldColors,
                                )

                                    OutlinedTextField(
                                    value = channel,
                                    onValueChange = { viewModel.channel.value = it },
                                    label = { Text(stringResource(R.string.channel_optional)) },
                                    placeholder = { Text(stringResource(R.string.default_channel)) },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    maxLines = 1,
                                    enabled = !isConnecting,
                                    trailingIcon = {
                                        if (isBrowsing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.height(24.dp).width(24.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            IconButton(onClick = { viewModel.browseChannels() }, enabled = !isConnecting) {
                                                Icon(AppIcons.Search, contentDescription = stringResource(R.string.browse_channels))
                                            }
                                        }
                                    },
                                    colors = glassTextFieldColors,
                                )

                                }
                                // Outside the scrolling block, so the actions never scroll out of reach.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            showBottomSheet = false
                                            viewModel.connect(onConnected)
                                        },
                                        modifier = Modifier.weight(1f),
                                        enabled = !isConnecting,
                                    ) {
                                        if (isConnecting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.height(20.dp).width(20.dp),
                                                strokeWidth = 2.dp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Text(stringResource(if (isConnecting) R.string.connecting else R.string.connect))
                                    }

                                    FilledTonalButton(onClick = {
                                        viewModel.saveBookmark()
                                        showBottomSheet = false
                                    }) {
                                        Icon(AppIcons.Star, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(if (isEditing) R.string.save else R.string.add_bookmark))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The way back into a session that is still running in the background.
 *
 * Leaving the server screen no longer disconnects, so the connection has to stay visible from here;
 * it rides in the top bar's action slot rather than in a row of its own.
 */
@Composable
private fun RunningSessionPill(
    onClick: () -> Unit,
) {
    AppCard(
        modifier = Modifier
            .padding(end = 8.dp)
            .clickable(onClick = onClick),
        shape = CircleShape,
        elevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.session_running),
                style = MaterialTheme.typography.labelMedium,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                contentDescription = stringResource(R.string.back_to_session),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ActiveSessionCard(resume: () -> Unit, chat: () -> Unit) {
    val client = TsConnectionService.instance?.tsClient ?: return
    val info by client.serverInfo.collectAsStateWithLifecycle()
    val users by client.users.collectAsStateWithLifecycle()
    val channels by client.channels.collectAsStateWithLifecycle()
    val room = users.firstOrNull { it.id == client.clientId }?.channelId
    val name = channels.firstOrNull { it.id == room }?.name
    AppCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary.copy(alpha = .06f)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(AppIcons.Channel, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.session_running), style = MaterialTheme.typography.labelMedium)
            }
            Text(info?.name ?: stringResource(R.string.server), fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (name != null) {
                Text("$name · ${users.count { it.channelId == room }}", style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = resume, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.session_here))
                }
                FilledTonalButton(onClick = chat, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(AppIcons.Sms, stringResource(R.string.group_chat))
                }
            }
        }
    }
}
