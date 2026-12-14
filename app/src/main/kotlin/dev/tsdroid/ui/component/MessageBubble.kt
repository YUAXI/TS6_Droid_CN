package dev.tsdroid.ui.component

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import android.graphics.Typeface
import android.text.Html
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tsdroid.data.ChatLinkParser
import okhttp3.HttpUrl
import dev.tsdroid.han.R
import dev.tsdroid.ui.theme.LocalNightMode
import dev.tsdroid.viewmodel.ChatMessage
import dev.tsdroid.viewmodel.DownloadState
import dev.tsdroid.viewmodel.FileAttachment
import dev.tslib.BBCode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.StateFlow



/**
 * Widest a bubble may get. Bubbles hug their text; only this cap keeps a long message from spanning
 * the whole panel, and it is also what a media bubble grows to.
 */
private val BubbleMaxWidth = 300.dp

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: ChatMessage,
    avatar: ImageBitmap? = null,
    onQuote: ((String) -> Unit)? = null,
    receivedPreviews: Boolean = false,
    showLinkThumbnails: Boolean = false,
    autoLoadImages: Boolean = false,
    onDownload: ((FileAttachment) -> StateFlow<DownloadState>)? = null,
    modifier: Modifier = Modifier,
) {
    val isMe = message.isMe
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val scheme = MaterialTheme.colorScheme
    val night = LocalNightMode.current
    val context = LocalContext.current
    val (quote, body) = remember(message.text) { splitChatQuote(message.text) }
    val codeBackground = scheme.onSurface.copy(alpha = .12f)
    val parsed = remember(body, scheme.primary, codeBackground, showLinkThumbnails) {
        parseMessage(body, scheme.primary, codeBackground, showLinkThumbnails)
    }
    val content = message.fileAttachment?.fileName ?: if (parsed.imageUrls.isNotEmpty()) body
        else parsed.text.text.ifBlank { body }
    val time = timeFormat.format(Date(message.timestamp))
    val textOnly = message.fileAttachment == null && parsed.text.isNotBlank() &&
        parsed.imageUrls.isEmpty() && parsed.pages.isEmpty()
    val copy = {
        copyChatText(context, if (quote == null) content else "› $quote\n$content", message.isPrivate)
    }
    var actions by remember(message) { mutableStateOf(false) }
    val bubble = if (!isMe) scheme.surfaceContainer else if (night) Color(0xFF24505B) else Color(0xFFDDFBCF)
    val shape = RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp,
        bottomStart = if (isMe) 17.dp else 4.dp, bottomEnd = if (isMe) 4.dp else 17.dp)
    val nameColor = if (message.sender.hashCode() % 2 == 0) scheme.primary
        else if (night) Color(0xFF7AE1CB) else Color(0xFF08705B)
    Row(modifier.fillMaxWidth().padding(start = if (isMe) 36.dp else 0.dp, end = if (isMe) 0.dp else 22.dp),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom) {
        if (!isMe && avatar != null) {
            ChatAvatar(avatar)
            Spacer(Modifier.width(6.dp))
        } else if (!isMe) {
            val name = message.sender.trim().ifEmpty { "?" }
            Box(Modifier.size(32.dp).background(nameColor, CircleShape), contentAlignment = Alignment.Center) {
                Text(name.substring(0, name.offsetByCodePoints(0, 1)), color = scheme.surfaceContainer,
                    style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            Spacer(Modifier.width(6.dp))
        }
        Box(Modifier.weight(1f, fill = false).widthIn(max = BubbleMaxWidth)) {
            Column(Modifier.shadow(1.dp, shape).background(bubble, shape).clip(shape)
                .combinedClickable(onClick = { actions = true },
                    onLongClickLabel = stringResource(R.string.common_copy), onLongClick = copy)
                .padding(horizontal = 11.dp, vertical = 6.dp)) {
                if (!isMe) {
                    Text(message.sender, style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold, color = nameColor)
                }
                if (quote != null) QuoteStrip(quote, Modifier.padding(bottom = 4.dp))

                if (message.fileAttachment != null) {
                    FileAttachmentCard(message.fileAttachment, onDownload, autoLoadImages)
                } else {
                    if (textOnly) {
                        TimedText(parsed.text, time)
                    } else if (parsed.text.isNotBlank()) {
                        Text(
                            text = parsed.text,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                            color = scheme.onSurface,
                        )
                    }

                    for ((index, url) in parsed.imageUrls.withIndex()) {
                        RemoteChatImage(url, autoLoadImages && index < 4)
                    }
                    for (page in parsed.pages) {
                        LinkCard(page, automatic = message.isMe || receivedPreviews || ChatLinkParser.isVideo(page),
                            autoLoadImages = autoLoadImages)
                    }
                }

                if (!textOnly) TimeLabel(time, Modifier.align(Alignment.End))
            }
            DropdownMenu(expanded = actions, onDismissRequest = { actions = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.common_copy)) }, onClick = {
                    actions = false
                    copy()
                })
                val link = parsed.text.getLinkAnnotations(0, parsed.text.length)
                    .mapNotNull { (it.item as? LinkAnnotation.Url)?.url }.singleOrNull()
                if (link != null && link != content) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.chat_copy_link)) }, onClick = {
                        actions = false
                        copyChatText(context, link, message.isPrivate)
                    })
                }
                if (onQuote != null) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.chat_quote)) }, onClick = {
                        actions = false
                        onQuote(chatQuote(message.sender, content))
                    })
                }
            }
        }
        if (isMe && avatar != null) {
            Spacer(Modifier.width(6.dp))
            ChatAvatar(avatar)
        }
    }
}

@Composable
private fun ChatAvatar(avatar: ImageBitmap) {
    Image(avatar, null, Modifier.size(32.dp).clip(CircleShape), contentScale = ContentScale.Crop)
}

@Composable
private fun TimeLabel(time: String, modifier: Modifier = Modifier) {
    Text(time, modifier, style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = .66f))
}

// Reserve a separate line only when the message and timestamp cannot fit side by side.
@Composable
private fun TimedText(text: AnnotatedString, time: String) {
    Layout(content = {
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
            color = MaterialTheme.colorScheme.onSurface)
        TimeLabel(time)
    }) { children, constraints ->
        val body = children[0].measure(constraints)
        val stamp = children[1].measure(constraints)
        val combined = body.width + 9.dp.roundToPx() + stamp.width
        val inline = combined <= constraints.maxWidth
        val width = if (inline) combined else maxOf(body.width, stamp.width)
        val height = if (inline) maxOf(body.height, stamp.height) else body.height + stamp.height
        layout(width, height) {
            body.placeRelative(0, 0)
            stamp.placeRelative(width - stamp.width, height - stamp.height)
        }
    }
}

private data class ParsedMessage(
    val text: AnnotatedString,
    val imageUrls: List<String>,
    val pages: List<HttpUrl>,
)

@Composable
private fun FileAttachmentCard(
    attachment: FileAttachment,
    onDownload: ((FileAttachment) -> StateFlow<DownloadState>)? = null,
    autoLoadImages: Boolean = false,
) {
    val context = LocalContext.current
    var downloadStateFlow by remember(attachment, autoLoadImages) { mutableStateOf<StateFlow<DownloadState>?>(null) }
    val downloadState = downloadStateFlow?.collectAsStateWithLifecycle()?.value ?: DownloadState.Idle
    // Only the bubble that started the download may auto-open the file;
    // other bubbles showing the same attachment share the state flow
    var initiatedHere by remember(attachment, autoLoadImages) { mutableStateOf(false) }

    // Auto-load images (served from disk cache if available)
    LaunchedEffect(attachment, autoLoadImages) {
        if (autoLoadImages && attachment.isImage && onDownload != null && downloadStateFlow == null) {
            downloadStateFlow = onDownload(attachment)
        }
    }

    // Auto-open non-image files after download completes
    LaunchedEffect(downloadState) {
        if (initiatedHere && downloadState is DownloadState.Done && !attachment.isImage && downloadState.fileUri != null) {
            openFile(context, downloadState.fileUri, attachment.fileName)
        }
    }

    // If download completed with an image, show it inline
    if (downloadState is DownloadState.Done && downloadState.image != null) {
        val uri = downloadState.fileUri
        androidx.compose.foundation.Image(
            bitmap = downloadState.image,
            contentDescription = attachment.fileName,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(8.dp))
                .then(
                    if (uri != null) Modifier.clickable { openFile(context, uri, attachment.fileName) }
                    else Modifier
                ),
            contentScale = ContentScale.FillWidth,
        )
        return
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(vertical = 4.dp)
            .then(
                when {
                    onDownload != null && (downloadState is DownloadState.Idle || downloadState is DownloadState.Error) ->
                        Modifier.clickable {
                            initiatedHere = true
                            downloadStateFlow = onDownload(attachment)
                        }
                    downloadState is DownloadState.Done && downloadState.fileUri != null -> {
                        val uri = downloadState.fileUri
                        Modifier.clickable { openFile(context, uri, attachment.fileName) }
                    }
                    else -> Modifier
                }
            ),
    ) {
        when (downloadState) {
            is DownloadState.Downloading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                )
            }
            else -> {
                Icon(
                    imageVector = if (attachment.isImage) Icons.Default.Image else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.fileName.substringAfterLast('/'),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = if (attachment.channelId > 0 && attachment.fileId.isEmpty())
                    stringResource(R.string.file_attachment_server, formatFileSize(context, attachment.fileSize))
                else
                    stringResource(R.string.file_attachment_info, formatFileSize(context, attachment.fileSize)),
                style = MaterialTheme.typography.labelSmall,
                color = LocalContentColor.current.copy(alpha = 0.7f),
            )
            when (downloadState) {
                is DownloadState.Idle -> {
                    if (onDownload != null) {
                        Text(
                            text = stringResource(R.string.tap_to_view),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                is DownloadState.Downloading -> {
                    Text(
                        text = stringResource(R.string.downloading),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalContentColor.current.copy(alpha = 0.7f),
                    )
                }
                is DownloadState.Done -> {
                    Text(
                        text = stringResource(R.string.tap_to_open),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                is DownloadState.Error -> {
                    Text(
                        text = downloadState.message + " · " + stringResource(R.string.retry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        if (onDownload != null && downloadState is DownloadState.Idle) {
            Icon(
                imageVector = if (attachment.isImage) Icons.Default.Image else Icons.Default.Download,
                contentDescription = stringResource(R.string.download),
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun openFile(context: android.content.Context, uri: android.net.Uri, fileName: String) {
    try {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: Exception) {}
}

private fun formatFileSize(context: android.content.Context, bytes: Long): String {
    if (bytes < 1024) return context.getString(R.string.file_size_bytes, bytes)
    val kb = bytes / 1024.0
    if (kb < 1024) return context.getString(R.string.file_size_kb, kb)
    val mb = kb / 1024.0
    if (mb < 1024) return context.getString(R.string.file_size_mb, mb)
    val gb = mb / 1024.0
    return context.getString(R.string.file_size_gb, gb)
}

private fun parseMessage(rawText: String, linkColor: Color, codeBackground: Color, showThumbnails: Boolean = false): ParsedMessage {
    val links = ChatLinkParser.parse(rawText)
    val cleanText = links.text

    // Convert remaining BBCode to annotated text with clickable links
    val displayText = try {
        // Replace <code>/<pre> with <tt> (supported by Html.fromHtml → TypefaceSpan monospace)
        val html = BBCode.toHtml(cleanText)
            .replace("<pre><code>", "<tt>")
            .replace("</code></pre>", "</tt>")
            .replace("<code>", "<tt>")
            .replace("</code>", "</tt>")
        val spanned = Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT)
        val fullText = spanned.toString()
        val trimmedStart = fullText.length - fullText.trimStart().length
        val plainText = fullText.trim()

        val linkStyle = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)

        // Collect link ranges from URLSpans (BBCode [url] tags)
        data class LinkRange(val start: Int, val end: Int, val url: String)
        val linkRanges = mutableListOf<LinkRange>()
        for (span in spanned.getSpans(0, spanned.length, URLSpan::class.java)) {
            val start = spanned.getSpanStart(span) - trimmedStart
            val end = spanned.getSpanEnd(span) - trimmedStart
            if (start >= 0 && end <= plainText.length && start < end) {
                linkRanges.add(LinkRange(start, end, span.url))
            }
        }

        // Detect bare URLs not already covered by a URLSpan
        ChatLinkParser.bareUrl.findAll(plainText).forEach { match ->
            val alreadyCovered = linkRanges.any { lr ->
                match.range.first < lr.end && match.range.last >= lr.start
            }
            if (!alreadyCovered) {
                val rawUrl = ChatLinkParser.trimEnd(match.value)
                val url = ChatLinkParser.parseUrl(rawUrl) ?: return@forEach
                linkRanges.add(LinkRange(match.range.first, match.range.first + rawUrl.length, url.toString()))
            }
        }

        linkRanges.sortBy { it.start }

        buildAnnotatedString {
            append(plainText)

            // Bold and italic from StyleSpan
            for (span in spanned.getSpans(0, spanned.length, StyleSpan::class.java)) {
                val start = spanned.getSpanStart(span) - trimmedStart
                val end = spanned.getSpanEnd(span) - trimmedStart
                if (start >= 0 && end <= plainText.length && start < end) {
                    when (span.style) {
                        Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                        Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                        Typeface.BOLD_ITALIC -> addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), start, end
                        )
                    }
                }
            }

            // Strikethrough
            for (span in spanned.getSpans(0, spanned.length, StrikethroughSpan::class.java)) {
                val start = spanned.getSpanStart(span) - trimmedStart
                val end = spanned.getSpanEnd(span) - trimmedStart
                if (start >= 0 && end <= plainText.length && start < end) {
                    addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, end)
                }
            }

            // Monospace code (from <tt> → TypefaceSpan)
            for (span in spanned.getSpans(0, spanned.length, TypefaceSpan::class.java)) {
                if (span.family == "monospace") {
                    val start = spanned.getSpanStart(span) - trimmedStart
                    val end = spanned.getSpanEnd(span) - trimmedStart
                    if (start >= 0 && end <= plainText.length && start < end) {
                        addStyle(
                            SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground),
                            start, end
                        )
                    }
                }
            }

            // Links
            for (lr in linkRanges) {
                addStyle(linkStyle, lr.start, lr.end)
                addLink(LinkAnnotation.Url(lr.url), lr.start, lr.end)
            }
        }
    } catch (_: Exception) {
        AnnotatedString(BBCode.strip(cleanText))
    }

    // Limit automatic lookups for pasted lists while leaving every text link clickable.
    val pages = links.previewPages(showThumbnails)
    return ParsedMessage(displayText, links.images, pages)
}
