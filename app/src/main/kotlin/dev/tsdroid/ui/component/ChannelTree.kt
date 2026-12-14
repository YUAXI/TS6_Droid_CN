package dev.tsdroid.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tsdroid.data.PrivateConversations
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tslib.Channel
import dev.tslib.ChannelTree as JChannelTree
import dev.tslib.User

sealed class TreeItem {
    data class ChannelNode(val channel: Channel, val depth: Int) : TreeItem()
    data class UserNode(val user: User, val depth: Int) : TreeItem()
}

@Composable
fun ChannelTree(
    channels: List<Channel>,
    users: List<User>,
    onChannelClick: (Long) -> Unit,
    onUserClick: ((User) -> Unit)? = null,
    onUserLongClick: ((User) -> Unit)? = null,
    onUserLongPress: ((User) -> Unit)? = null,
    onChannelLongPress: ((Channel) -> Unit)? = null,
    onWhisperClick: ((User) -> Unit)? = null,
    mutedUserIds: Set<Int> = emptySet(),
    whisperChannelIds: Set<Long> = emptySet(),
    whisperTargetKeys: Set<String> = emptySet(),
    whisperTalkingUserIds: Set<Int> = emptySet(),
    whisperModeActive: Boolean = false,
    channelIcons: Map<Long, ImageBitmap> = emptyMap(),
    userAvatars: Map<String, ImageBitmap> = emptyMap(),
    selfId: Int? = null,
    modifier: Modifier = Modifier,
) {
    // Filter nulls early — JNI arrays can contain null elements
    @Suppress("USELESS_CAST")
    val safeUsers = remember(users) { users.filterNotNull() }
    val flattened = remember(channels, safeUsers) { buildTreeItems(channels, safeUsers) }
    val current = safeUsers.find { it.id == selfId }?.channelId
    val expandable = remember(channels) {
        channels.filterNotNull().filter { parseSpacer(it.name) == null }.map { it.id }.toSet()
    }
    var folded by remember { mutableStateOf(emptySet<Long>()) }
    LaunchedEffect(current, expandable) {
        val parents = channels.filterNotNull().associate { it.id to it.parentId }
        folded = folded.intersect(expandable) - channelPath(current, parents)
    }
    val treeItems = remember(flattened, folded) { visibleTreeItems(flattened, folded) }
    val radius = LocalAppearance.current.radius.dp
    val reduced = LocalAppearance.current.reducedMotion
    val userCountByChannel = remember(safeUsers) {
        safeUsers.groupingBy { it.channelId }.eachCount()
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.room_list), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { folded = if (folded.isEmpty()) expandable else emptySet() }) {
                Text(stringResource(if (folded.isEmpty()) R.string.collapse_all else R.string.expand_all))
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(treeItems.size, key = { index ->
                when (val item = treeItems[index]) {
                    is TreeItem.ChannelNode -> "ch_${item.channel.id}"
                    is TreeItem.UserNode -> "usr_${item.user.id}"
                }
            }) { index ->
                val item = treeItems[index]
                val channel = (item as? TreeItem.ChannelNode)?.channel
                val spacer = channel?.let { parseSpacer(it.name) } != null
                val start = channel != null
                val end = treeItems.getOrNull(index + 1) !is TreeItem.UserNode
                val top = if (start) radius else 0.dp
                val bottom = if (end) radius else 0.dp
                val card = RoundedCornerShape(top, top, bottom, bottom)
                val depth = when (item) {
                    is TreeItem.ChannelNode -> item.depth
                    is TreeItem.UserNode -> item.depth - 1
                }
                val placement = if (reduced) Modifier else Modifier.animateItem()
                Box(
                    placement.fillMaxWidth()
                        .padding(start = (depth.coerceAtMost(5) * 10).dp, bottom = if (end) 8.dp else 0.dp)
                        .background(if (spacer) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = .91f), card),
                ) {
                    when (item) {
                        is TreeItem.ChannelNode -> ChannelRow(
                            channel = item.channel,
                            userCount = userCountByChannel[item.channel.id] ?: 0,
                            expanded = item.channel.id !in folded,
                            current = item.channel.id == current,
                            onExpand = {
                                val id = item.channel.id
                                folded = if (id in folded) folded - id else folded + id
                            },
                            onJoin = { onChannelClick(item.channel.id) },
                            onLongClick = onChannelLongPress?.let { { it(item.channel) } },
                            isWhisperTarget = item.channel.id in whisperChannelIds,
                            icon = channelIcons[item.channel.iconId],
                        )
                        is TreeItem.UserNode -> UserItem(
                            user = item.user,
                            avatar = item.user.uid?.let { userAvatars[it] },
                            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, bottom = if (end) 5.dp else 0.dp),
                            onClick = onUserClick?.let { { it(item.user) } },
                            onLongClick = onUserLongPress?.let { { it(item.user) } },
                            onToggleMute = onUserLongClick?.let { { it(item.user) } },
                            onToggleWhisper = onWhisperClick?.let { { it(item.user) } },
                            isLocallyMuted = item.user.id in mutedUserIds,
                            isWhisperTarget = PrivateConversations.keyFor(item.user.uid, item.user.id) in whisperTargetKeys,
                            isWhisperTalking = item.user.id in whisperTalkingUserIds,
                            isWhisperModeActive = whisperModeActive,
                            isSelf = item.user.id == selfId,
                        )
                    }
                }
            }
        }
    }
}

internal fun channelPath(current: Long?, parents: Map<Long, Long>): Set<Long> {
    val path = mutableSetOf<Long>()
    var id = current
    while (id != null && id in parents && path.add(id)) id = parents[id]
    return path
}

internal fun visibleTreeItems(rows: List<TreeItem>, folded: Set<Long>): List<TreeItem> {
    if (folded.isEmpty()) return rows
    var hiddenBelow = Int.MAX_VALUE
    return rows.filter { row ->
        when (row) {
            is TreeItem.ChannelNode -> if (row.depth > hiddenBelow) false else {
                hiddenBelow = if (row.channel.id in folded) row.depth else Int.MAX_VALUE
                true
            }
            is TreeItem.UserNode -> row.depth <= hiddenBelow
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChannelRow(
    channel: Channel,
    userCount: Int,
    expanded: Boolean,
    current: Boolean,
    onExpand: () -> Unit,
    onJoin: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isWhisperTarget: Boolean = false,
    icon: ImageBitmap? = null,
) {
    val spacer = remember(channel.name) { parseSpacer(channel.name) }

    if (spacer != null) {
        when (spacer.type) {
            SpacerType.REPEAT -> {
                HorizontalDivider(
                    modifier = Modifier.padding(
                        start = 0.dp, top = 4.dp, bottom = 4.dp, end = 8.dp,
                    ),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
            else -> {
                val align = when (spacer.type) {
                    SpacerType.CENTER -> TextAlign.Center
                    SpacerType.RIGHT -> TextAlign.End
                    else -> TextAlign.Start
                }
                val hasText = spacer.displayText.isNotEmpty()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 0.dp,
                            top = if (hasText) 4.dp else 2.dp,
                            bottom = if (hasText) 4.dp else 2.dp,
                            end = 8.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = spacer.displayText.ifEmpty { " " },
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = align,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    } else {
        val angle by animateFloatAsState(
            if (expanded) 90f else 0f, tween(if (LocalAppearance.current.reducedMotion) 0 else 180),
            label = "expandChannel",
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 50.dp)
                    .combinedClickable(
                        onClick = if (channel.hasPassword && !current) onJoin else onExpand,
                        onLongClick = onLongClick,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(AppIcons.Chevron,
                    stringResource(if (expanded) R.string.collapse_room else R.string.expand_room, channel.name),
                    Modifier.size(32.dp).combinedClickable(onClick = onExpand)
                        .padding(6.dp).rotate(angle))
                if (icon != null) Image(icon, null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                Text(channel.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (isWhisperTarget) Icon(AppIcons.Whisper, stringResource(R.string.whisper_channel_target),
                    Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                if (channel.hasPassword) Icon(AppIcons.Lock, stringResource(R.string.channel_password_required),
                    Modifier.size(14.dp))
                Text("($userCount)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (current) {
                Icon(AppIcons.Channel, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.current_room), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium)
            } else {
                TextButton(onClick = onJoin, colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                )) { Text(stringResource(R.string.join_voice)) }
            }
        }
    }
}

private fun buildTreeItems(channels: List<Channel>, users: List<User>): List<TreeItem> {
    if (channels.isEmpty()) return emptyList()

    // Filter out any null elements that may come from JNI
    @Suppress("USELESS_CAST")
    val safeChannels = channels.filterNotNull()
    @Suppress("USELESS_CAST")
    val safeUsers = users.filterNotNull()

    if (safeChannels.isEmpty()) return emptyList()

    val tree = JChannelTree.fromChannels(safeChannels.toTypedArray())
    val usersByChannel = safeUsers.groupBy { it.channelId }


    val items = mutableListOf<TreeItem>()

    fun addChannel(channel: Channel, depth: Int) {
        items.add(TreeItem.ChannelNode(channel, depth))
        // Add users in this channel
        usersByChannel[channel.id]?.forEach { user ->
            items.add(TreeItem.UserNode(user, depth + 1))
        }
        // Add sub-channels (filter nulls from JNI array)
        tree.getChildren(channel.id)?.filterNotNull()?.forEach { child ->
            addChannel(child, depth + 1)
        }
    }

    try {
        tree.roots?.filterNotNull()?.forEach { root -> addChannel(root, 0) }
    } finally {
        tree.close()
    }
    return items
}
