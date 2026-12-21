package dev.tsdroid.ui.screen

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.tsdroid.han.BuildConfig
import dev.tsdroid.han.R
import dev.tsdroid.ui.component.AppBackground
import dev.tsdroid.ui.component.AppCard
import dev.tsdroid.ui.component.CompactTopBar
import dev.tsdroid.ui.component.copyChatText
import dev.tsdroid.ui.icon.AppIcons
import java.io.IOException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException

private const val QQ_GROUP = "1140408674"
private const val REPO = "YUAXI/TS6_Droid_CN"
private const val PROJECT = "https://github.com/$REPO"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val handler = LocalUriHandler.current
    fun open(url: String) {
        try {
            handler.openUri(url)
        } catch (_: IllegalArgumentException) {
            Toast.makeText(context, R.string.about_link_error, Toast.LENGTH_SHORT).show()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.surface)) {
        AppBackground()
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            CompactTopBar(
                title = stringResource(R.string.about_software), height = 58.dp,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AboutBrand()
                CommunityCard()
                AppCard(Modifier.fillMaxWidth()) {
                    Column {
                        AboutRow(Icons.Outlined.Code, stringResource(R.string.about_repo_title)) { open(PROJECT) }
                        AboutRow(AppIcons.Sms, stringResource(R.string.about_issues)) { open("$PROJECT/issues") }
                        AboutRow(AppIcons.File, stringResource(R.string.about_license_title), detail = "GNU GPLv3") {
                            open("$PROJECT/blob/main/LICENSE")
                        }
                        var expanded by rememberSaveable { mutableStateOf(false) }
                        AboutRow(Icons.Outlined.Groups, stringResource(R.string.about_contributors_title),
                            endIcon = if (expanded) AppIcons.Expand else AppIcons.Chevron) {
                            expanded = !expanded
                        }
                        if (expanded) Contributors { open("$PROJECT/graphs/contributors") }
                    }
                }
                Text(stringResource(R.string.about_credits), Modifier.padding(bottom = 12.dp),
                    color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun AboutBrand() {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // The waveform echoes the app icon, leaving the centre clear for the logo.
        Canvas(Modifier.widthIn(max = 304.dp).fillMaxWidth().height(76.dp)) {
            val heights = floatArrayOf(10f, 19f, 12f, 31f, 46f, 27f, 14f, 24f, 12f, 7f, 4f)
            val step = (center.x - 54.dp.toPx()) / heights.size
            if (step <= 0f) return@Canvas
            heights.forEachIndexed { i, height ->
                val half = height.dp.toPx() / 2f
                val x = 50.dp.toPx() + i * step
                val ink = colors.primary.copy(alpha = .32f - i * .024f)
                for (sign in -1..1 step 2) {
                    val dx = center.x + sign * x
                    drawLine(ink, Offset(dx, center.y - half), Offset(dx, center.y + half),
                        minOf(step * .52f, 4.dp.toPx()), StrokeCap.Round)
                }
            }
        }
        Image(painterResource(R.drawable.ic_launcher_foreground), null,
            Modifier.size(76.dp).background(Color(0xFF112A52), RoundedCornerShape(23.dp)))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold, color = colors.onSurface)
        Text("v${BuildConfig.VERSION_NAME}", Modifier.background(colors.primaryContainer, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp), color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.about_summary), Modifier.padding(vertical = 6.dp),
            textAlign = TextAlign.Center, color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading))
    }
}

@Composable
private fun CommunityCard() {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    AppCard(Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.about_copy_qq)) {
                copyChatText(context, QQ_GROUP, privateChat = false)
            }.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            // Reserve a full line for the group number on narrow screens and at larger font scales.
            val compact = maxWidth < 298.dp || LocalDensity.current.fontScale > 1.25f
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!compact) {
                    Box(Modifier.size(44.dp).background(colors.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Icon(AppIcons.GroupChat, null, tint = colors.primary)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.about_qq), style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurfaceVariant)
                    Text(QQ_GROUP, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.background(colors.primary, CircleShape)
                    .then(if (compact) Modifier.padding(12.dp) else Modifier.padding(horizontal = 14.dp, vertical = 9.dp)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(if (compact) 20.dp else 16.dp), tint = colors.onPrimary)
                    if (!compact) Text(stringResource(R.string.common_copy), color = colors.onPrimary,
                        style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun AboutRow(
    icon: ImageVector, title: String, detail: String? = null,
    endIcon: ImageVector = Icons.AutoMirrored.Outlined.OpenInNew, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = colors.primary)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Icon(endIcon, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
}

private data class GitHubContributor(val login: String, val avatarUrl: String, val contributions: Int)

private suspend fun loadContributors(): List<GitHubContributor> = withContext(Dispatchers.IO) {
    val connection = URL("https://api.github.com/repos/$REPO/contributors").openConnection()
    connection.connectTimeout = 10000
    connection.readTimeout = 10000
    val entries = JSONArray(connection.getInputStream().bufferedReader().use { it.readText() })
    List(entries.length()) { i ->
        val entry = entries.getJSONObject(i)
        GitHubContributor(entry.getString("login"), entry.getString("avatar_url"), entry.getInt("contributions"))
    }
}

@Composable
private fun Contributors(openOnGitHub: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val contributors by produceState<List<GitHubContributor>?>(null) {
        value = try {
            loadContributors()
        } catch (_: IOException) {
            emptyList()
        } catch (_: JSONException) {
            emptyList()
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
        if (contributors == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            contributors.orEmpty().forEach { contributor ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = contributor.avatarUrl, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(colors.primaryContainer))
                    Text(contributor.login, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.about_contributions_count, contributor.contributions),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            TextButton(onClick = openOnGitHub) { Text(stringResource(R.string.about_contributors_link)) }
        }
    }
}
