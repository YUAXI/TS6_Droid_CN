package dev.tsdroid.ui.component

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.tsdroid.data.ChatLinkParser
import dev.tsdroid.data.LinkPreviews
import dev.tsdroid.data.PageSummary
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons
import okhttp3.HttpUrl

private object ChatImages {
    private var loader: ImageLoader? = null

    // Called on the composition thread. Keep previews out of the persistent image cache.
    fun loader(context: Context): ImageLoader = loader ?: ImageLoader.Builder(context.applicationContext)
        .okHttpClient(LinkPreviews.client).diskCache(null).build().also { loader = it }
}

@Composable
private fun PreviewAction(label: Int, action: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = action)
        .padding(vertical = 10.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (label == R.string.preview_retry) AppIcons.Retry else AppIcons.Download, null,
            Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun RemoteChatImage(url: String, automatic: Boolean, open: String = url) {
    val context = LocalContext.current
    val handler = LocalUriHandler.current
    var attempt by remember(url, automatic) { mutableIntStateOf(0) }
    if (!automatic && attempt == 0) {
        PreviewAction(R.string.tap_to_load_images) { attempt++ }
        return
    }
    key(url, attempt) {
        var failed by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(true) }
        if (failed) {
            PreviewAction(R.string.preview_retry) { attempt++ }
        } else {
            val request = remember(context, url) {
                ImageRequest.Builder(context).data(url).size(960, 1280).build()
            }
            Box(Modifier.fillMaxWidth().padding(top = 5.dp).clip(RoundedCornerShape(10.dp))
                .clickable { runCatching { handler.openUri(open) } }, contentAlignment = Alignment.Center) {
                AsyncImage(model = request, imageLoader = ChatImages.loader(context),
                    contentDescription = stringResource(R.string.image), contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp, max = 320.dp),
                    onSuccess = { loading = false }, onError = { failed = true })
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
internal fun LinkCard(url: HttpUrl, automatic: Boolean, autoLoadImages: Boolean) {
    val handler = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    val video = ChatLinkParser.isVideo(url)
    val direct = ChatLinkParser.thumbnail(url)
    var attempt by remember(url, automatic) { mutableIntStateOf(0) }
    val load = automatic || attempt > 0
    var result by remember(url, load, attempt) { mutableStateOf<PageSummary?>(null) }
    var loading by remember(url, load, attempt) { mutableStateOf(load && direct == null) }
    LaunchedEffect(url, load, attempt) {
        if (load && direct == null) {
            result = LinkPreviews.fetch(url)
            loading = false
        }
    }
    val page = result
    Column(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(scheme.primary.copy(alpha = .08f))
        .clickable { runCatching { handler.openUri(url.toString()) } }
        .padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(url.host, style = MaterialTheme.typography.labelMedium, color = scheme.primary,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!load) {
            PreviewAction(R.string.preview_show) { attempt++ }
        } else if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
        } else if (page == null && direct == null) {
            PreviewAction(R.string.preview_retry) { attempt++ }
        } else {
            if (!page?.title.isNullOrBlank()) {
                Text(page.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!page?.description.isNullOrBlank() && page.description != page.title) {
                Text(page.description, style = MaterialTheme.typography.bodySmall,
                    maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            (direct ?: page?.image)?.let {
                RemoteChatImage(it, automatic = video || autoLoadImages, open = url.toString())
            }
        }
    }
}
