package dev.tsdroid.ui.component

import androidx.compose.animation.core.tween
import dev.tsdroid.ui.theme.LocalAppearance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.tsdroid.han.R
import dev.tsdroid.viewmodel.ChatMessage
import dev.tsdroid.viewmodel.DownloadState
import dev.tsdroid.viewmodel.FileAttachment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.StateFlow

private const val INITIAL_PAGE = 15
private const val PAGE_SIZE = 20

@Composable
fun ChatView(
    messages: List<ChatMessage>,
    avatarFor: (ChatMessage) -> ImageBitmap? = { null },
    onQuote: ((String) -> Unit)? = null,
    receivedPreviews: Boolean = false,
    showLinkThumbnails: Boolean = false,
    autoLoadImages: Boolean = false,
    onDownload: ((FileAttachment) -> StateFlow<DownloadState>)? = null,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var visibleCount by remember { mutableIntStateOf(INITIAL_PAGE) }

    // reverseLayout=true: index 0 = bottom (newest), high index = top (oldest)
    // Timestamps have ms resolution, so two messages can share one — LazyColumn
    // crashes on duplicate keys. Force strict monotonic order before rendering.
    val displayMessages = remember(messages, visibleCount) {
        val tail = messages.takeLast(visibleCount.coerceAtMost(messages.size))
        var lastTs = Long.MIN_VALUE
        val deduped = tail.map { msg ->
            val ts = if (msg.timestamp <= lastTs) lastTs + 1 else msg.timestamp
            lastTs = ts
            if (ts == msg.timestamp) msg else msg.copy(timestamp = ts)
        }
        deduped.asReversed()
    }

    // Auto-scroll to bottom on new messages (only if already near bottom)
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex <= 3) {
            listState.animateScrollToItem(0)
        }
    }

    // Load more when scrolling near the top (high indices in reversed layout)
    val totalMessages by rememberUpdatedState(messages.size)
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible to info.totalItemsCount
        }.collect { (lastVisible, totalItems) ->
            if (totalItems > 0 && lastVisible >= totalItems - 3 && visibleCount < totalMessages) {
                visibleCount = (visibleCount + PAGE_SIZE).coerceAtMost(totalMessages)
            }
        }
    }

    val reduced = LocalAppearance.current.reducedMotion
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    fun day(message: ChatMessage) = Instant.ofEpochMilli(message.timestamp).atZone(zone).toLocalDate()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        reverseLayout = true,
    ) {
        itemsIndexed(displayMessages, key = { _, message -> message.timestamp }) { index, message ->
            val date = day(message)
            if (displayMessages.getOrNull(index + 1)?.let { day(it) } != date) {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp), contentAlignment = Alignment.Center) {
                    Text(if (date == today) stringResource(R.string.chat_today) else date.format(dateFormat),
                        Modifier.background(Color(0x990F3147), CircleShape).padding(horizontal = 12.dp, vertical = 3.dp),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            MessageBubble(
                modifier = if (reduced) Modifier else Modifier.animateItem(fadeInSpec = tween(160), placementSpec = null),
                message = message,
                avatar = avatarFor(message),
                onQuote = onQuote,
                receivedPreviews = receivedPreviews,
                showLinkThumbnails = showLinkThumbnails,
                autoLoadImages = autoLoadImages,
                onDownload = onDownload,
            )
        }
    }
}
