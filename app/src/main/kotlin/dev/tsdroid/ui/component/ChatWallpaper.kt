package dev.tsdroid.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tsdroid.data.ChatPattern
import dev.tsdroid.han.R
import dev.tsdroid.ui.icon.AppIcons
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.ui.theme.LocalNightMode

private data class Wallpaper(
    val label: Int,
    val light: List<Color>,
    val dark: List<Color>,
    val icons: Lazy<List<androidx.compose.ui.graphics.vector.ImageVector>>,
)

private fun colors(a: Long, b: Long, c: Long) = listOf(Color(a), Color(b), Color(c))

private val ChatPattern.wallpaper get() = wallpapers.getValue(this)

private val wallpapers by lazy {
    with(Icons.Outlined) {
        mapOf(
            ChatPattern.BREEZE to Wallpaper(R.string.pattern_breeze,
                colors(0xFFBEDFF5, 0xFFD7F5CF, 0xFFC8EDDC), colors(0xFF142942, 0xFF224747, 0xFF1E394B),
                lazy { listOf(Headphones, SportsEsports, FavoriteBorder, CameraAlt, Cloud, StarBorder, Pets, ChatBubbleOutline) }),
            ChatPattern.COSMOS to Wallpaper(R.string.pattern_cosmos,
                colors(0xFFC8D7FF, 0xFFE6D8FF, 0xFFF5DDEB), colors(0xFF151F43, 0xFF362952, 0xFF402643),
                lazy { listOf(RocketLaunch, Public, DarkMode, AutoAwesome, Flare, SatelliteAlt, StarOutline) }),
            ChatPattern.OCEAN to Wallpaper(R.string.pattern_ocean,
                colors(0xFFBDEDEB, 0xFFBBDAFA, 0xFFD8ECFF), colors(0xFF103E48, 0xFF143354, 0xFF182944),
                lazy { listOf(Sailing, Waves, Surfing, Anchor, BeachAccess, ScubaDiving, WaterDrop) }),
            ChatPattern.FOREST to Wallpaper(R.string.pattern_forest,
                colors(0xFFDCEAC1, 0xFFC9E5C9, 0xFFF7E9C4), colors(0xFF203B35, 0xFF15362E, 0xFF39402B),
                lazy { listOf(Forest, Landscape, Hiking, Park, LocalFlorist, Cabin, Grass, Terrain) }),
            ChatPattern.CAFE to Wallpaper(R.string.pattern_cafe,
                colors(0xFFFFE8CD, 0xFFF9D8D1, 0xFFECD9C8), colors(0xFF3C2D26, 0xFF432733, 0xFF312936),
                lazy { listOf(Coffee, BakeryDining, Icecream, Cookie, Cake, LocalPizza, BrunchDining) }),
            ChatPattern.PLAIN to Wallpaper(R.string.pattern_plain, emptyList(), emptyList(), lazyOf(emptyList())),
        )
    }
}

@Composable
internal fun ChatWallpaper(pattern: ChatPattern, modifier: Modifier = Modifier, sample: Boolean = false) {
    val spec = pattern.wallpaper
    val dark = LocalNightMode.current
    val palette = if (dark) spec.dark else spec.light
    val base = MaterialTheme.colorScheme.background
    val gradient = LocalAppearance.current.gradient && palette.isNotEmpty()
    val icons = spec.icons.value.map { rememberVectorPainter(it) }
    val ink = ColorFilter.tint((if (dark) Color.White else Color(0xFF163853))
        .copy(alpha = if (sample) .32f else .105f))
    Box(modifier.background(base).drawBehind {
        if (gradient) drawRect(Brush.linearGradient(palette))
        if (icons.isEmpty()) return@drawBehind
        // Position in dp, independent of the message list and keyboard height.
        val pitch = (if (sample) 25.dp else 48.dp).toPx()
        // VectorPainter caches by draw size. Scale the canvas so repeated icons share one raster.
        val raster = pitch * (.42f + 12 * .016f)
        val center = Offset(raster / 2f, raster / 2f)
        for (row in 0..(size.height / pitch).toInt() + 1) {
            for (col in 0..(size.width / pitch).toInt() + 1) {
                val seed = row * 37 + col * 17
                val icon = icons[(row * 3 + col * 5 + row / 2) % icons.size]
                val side = pitch * (.42f + (seed % 13) * .016f)
                val x = (col + (row % 2) * .5f) * pitch
                val y = (row + .22f + seed % 5 * .04f) * pitch
                withTransform({
                    translate(x - center.x, y - center.y)
                    rotate((seed * 13 % 67 - 33).toFloat(), center)
                    scale(side / raster, side / raster, center)
                }) {
                    with(icon) { draw(Size(raster, raster), colorFilter = ink) }
                }
            }
        }
    })
}

@Composable
internal fun ChatPatternPicker(selected: ChatPattern, onSelect: (ChatPattern) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(14.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.chat_background), style = MaterialTheme.typography.titleMedium)
        ChatPattern.entries.chunked(3).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                group.forEach { pattern ->
                    val chosen = selected == pattern
                    val shape = RoundedCornerShape(14.dp)
                    Column(Modifier.weight(1f).clip(shape).selectable(chosen, role = Role.RadioButton) {
                        onSelect(pattern)
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(65.dp).clip(shape)
                            .border(if (chosen) 2.dp else 1.dp, if (chosen) colors.primary else colors.outlineVariant, shape)) {
                            ChatWallpaper(pattern, Modifier.matchParentSize(), sample = true)
                            if (chosen) Icon(AppIcons.Confirm, null, Modifier.align(Alignment.Center)
                                .background(colors.primary, CircleShape).padding(4.dp).size(16.dp), colors.onPrimary)
                        }
                        Text(stringResource(pattern.wallpaper.label), Modifier.padding(top = 4.dp),
                            color = if (chosen) colors.primary else colors.onSurface,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
