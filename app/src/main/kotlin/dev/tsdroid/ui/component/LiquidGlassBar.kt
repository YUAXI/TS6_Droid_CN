package dev.tsdroid.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tsdroid.ui.theme.LocalAppearance
import dev.tsdroid.ui.theme.LocalNightMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One entry of [LiquidGlassNavBar].
 */
data class LiquidGlassNavItem(
    val icon: ImageVector,
    val label: String,
    val unread: Int = 0,
)

@Composable
fun AppPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    elevation: Dp = 8.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    content: @Composable BoxScope.(Color) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.shadow(elevation, shape).background(colors.surfaceContainer, shape)
        .clip(shape).padding(contentPadding)) {
        content(colors.onSurface)
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LocalAppearance.current.radius.dp),
    elevation: Dp = 2.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    AppPanel(modifier, shape, elevation, contentPadding) { ink ->
        CompositionLocalProvider(LocalContentColor provides ink) { content() }
    }
}

@Composable
fun LiquidGlassNavBar(
    items: List<LiquidGlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = 64.dp,
    /** Width given to each item. The capsule hugs the items instead of filling the window. */
    itemWidth: Dp = 92.dp,
    horizontalMargin: Dp = 16.dp,
    topMargin: Dp = 8.dp,
    bottomMargin: Dp = 12.dp,
    pager: PagerState? = null,
) {
    if (items.isEmpty()) return
    BoxWithConstraints(
        modifier.fillMaxWidth().navigationBarsPadding()
            .padding(horizontal = horizontalMargin).padding(top = topMargin, bottom = bottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        LiquidTabs(
            items, selectedIndex, onSelect,
            Modifier.width(minOf(itemWidth * items.size, maxWidth)).height(barHeight),
            pager = pager,
        )
    }
}

/** Selection is committed only on release. A cancelled drag always returns to the active page. */
@Composable
fun LiquidTabs(
    items: List<LiquidGlassNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pager: PagerState? = null,
) {
    if (items.isEmpty()) return
    val prefs = LocalAppearance.current
    val select by rememberUpdatedState(onSelect)
    val count = items.size
    var finger by remember { mutableStateOf<Float?>(null) }
    val tracking = finger != null || pager?.isScrollInProgress == true
    val activeIndex by rememberUpdatedState(selectedIndex)
    var raised by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(0) }
    LaunchedEffect(tracking, touch) {
        if (tracking || raised || touch > 0) {
            raised = true
            if (!tracking) {
                kotlinx.coroutines.delay(75)
                raised = false
            }
        }
    }
    val reduce = prefs.reducedMotion
    val goal = finger ?: selectedIndex.coerceAtLeast(0).toFloat()
    val position by animateFloatAsState(
        goal, if (reduce || pager != null) tween(0) else spring(if (tracking) .93f else .68f, if (tracking) 2800f else 620f),
        label = "dockPosition",
    )
    val lift by animateFloatAsState(
        if (prefs.liquid && raised && !reduce) 1f else 0f, spring(.68f, 850f), label = "dockLift",
    )
    val visible = tracking || selectedIndex in items.indices
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    BoxWithConstraints(
        modifier.graphicsLayer {
            scaleX = 1f + lift * .025f
            scaleY = 1f + lift * .035f
        }.pointerInput(count, rtl, pager) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val slot = (size.width - 8.dp.toPx()).coerceAtLeast(1f) / count
                fun point(x: Float) = ((if (rtl) size.width - x else x) - 4.dp.toPx()) / slot
                val start = point(down.position.x).toInt().coerceIn(items.indices)
                val speed = VelocityTracker()
                speed.addPosition(down.uptimeMillis, down.position)
                down.consume()
                touch++
                finger = start.toFloat()
                val original = activeIndex
                var dragged = false
                var committed = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed || event.changes.size > 1) break
                        val delta = point(change.position.x) - point(down.position.x)
                        val raw = start + delta
                        val bound = raw.coerceIn(0f, count - 1f)
                        if (pager == null) {
                            finger = bound + (raw - bound).coerceIn(-1f, 1f) * .12f
                        } else if (dragged || abs(delta) > .06f) {
                            dragged = true
                            val current = pager.currentPage + pager.currentPageOffsetFraction
                            pager.dispatchRawDelta((bound - current) * pager.layoutInfo.pageSize)
                        }
                        speed.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        if (!change.pressed) {
                            if (change.position.y in -size.height * .5f..size.height * 1.5f) {
                                val vx = speed.calculateVelocity().x * if (rtl) -1f else 1f
                                val coast = if (abs(delta) < .12f) 0f else (vx * .065f / slot).coerceIn(-.4f, .4f)
                                committed = true
                                select((bound + coast).roundToInt().coerceIn(items.indices))
                            }
                            break
                        }
                    }
                } finally {
                    finger = null
                    if (dragged && !committed && original in items.indices) select(original)
                }
            }
        },
    ) {
        val colors = MaterialTheme.colorScheme
        val glass = prefs.liquid
        val night = LocalNightMode.current
        val slot = (maxWidth - 8.dp).coerceAtLeast(0.dp) / count
        val direction = if (rtl) -1f else 1f
        // Keep animation reads in draw/layer scopes. Both text passes share exactly the same lens.
        val lens = {
            // Read pager offsets during drawing only. A second spring here would trail the page.
            val x = if (pager != null) pager.currentPage + pager.currentPageOffsetFraction else position
            val lag = if (pager != null) {
                val offset = (x - pager.settledPage).coerceIn(-1f, 1f)
                1.7f * offset * (1f - abs(offset)) * direction
            } else (goal - position) * direction
            val strain = if (glass && !reduce) (lag * .38f).coerceIn(-.20f, .20f) else 0f
            DockLens(if (rtl) count - 1 - x else x, lift, strain)
        }
        Box(Modifier.matchParentSize().shadow(if (glass) 6.dp else 1.dp, CircleShape)
            .background(colors.surfaceContainer, CircleShape)
            .then(if (glass) Modifier.border(1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = if (night) .28f else .95f),
                    colors.outlineVariant.copy(alpha = .35f))), CircleShape) else Modifier))
        if (visible) {
            Box(
                Modifier.padding(4.dp).width(slot).fillMaxHeight()
                    .graphicsLayer {
                        val frame = lens()
                        translationX = (if (rtl) count - 1 - frame.position else frame.position) * size.width * direction
                        scaleX = frame.widthScale
                        scaleY = frame.heightScale
                        shape = CircleShape
                        shadowElevation = frame.lift * 7.dp.toPx()
                    }
                    .background(colors.primaryContainer, CircleShape)
                    .then(if (glass) Modifier.background(
                        Brush.linearGradient(listOf(Color.White.copy(alpha = if (night) .15f else .46f),
                            Color.Transparent, colors.primary.copy(alpha = .10f))), CircleShape)
                        .border(1.dp, Brush.verticalGradient(listOf(
                            Color.White.copy(alpha = if (night) .48f else .95f),
                            Color.Transparent, colors.primary.copy(alpha = .25f))), CircleShape)
                    else Modifier),
            )
        }
        // Clip the unmodified ink out of the lens, then draw a magnified, tinted copy inside it.
        // Only the first row participates in hit testing and accessibility.
        repeat(if (visible) 2 else 1) { pass ->
            val inside = pass == 1
            val tint = if (inside) colors.primary else colors.onSurfaceVariant
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)
                .then(if (inside) Modifier.clearAndSetSemantics {} else Modifier)) {
                items.forEachIndexed { i, item ->
                    val physicalIndex = if (rtl) count - 1 - i else i
                    val semantics = if (inside) Modifier else Modifier.semantics(mergeDescendants = true) {
                        role = Role.Tab
                        selected = i == selectedIndex
                        onClick { select(i); true }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().then(semantics)
                            .then(if (visible) Modifier.lensInk(physicalIndex, inside, lens) else Modifier)
                            .graphicsLayer(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box {
                            Icon(item.icon, null, Modifier.size(21.dp), tint)
                            if (item.unread > 0) {
                                androidx.compose.material3.Badge(Modifier.align(Alignment.TopEnd).offset(10.dp, (-3).dp)) {
                                    Text(if (item.unread > 99) "99+" else item.unread.toString())
                                }
                            }
                        }
                        Text(item.label, color = tint, style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

internal data class DockLens(val position: Float, val lift: Float, val strain: Float) {
    val widthScale get() = 1f + .17f * lift + abs(strain)
    val heightScale get() = 1f + .28f * lift - abs(strain) * .72f

    // The middle of a glyph travels with the finger. Its ends bend back towards the
    // stationary ink at the rim, so a lens crossing a character visibly stretches it.
    fun displacement(x: Float, center: Float, half: Float, width: Float): Float {
        val u = ((x - center) / half).coerceIn(-1f, 1f)
        val dome = 1f - u * u
        val magnify = (x - width * .5f) * (.16f * lift + abs(strain) * .52f)
        return dome * (magnify + width * (.13f * strain - .065f * u * lift))
    }
}

private fun Modifier.lensInk(index: Int, inside: Boolean, frame: () -> DockLens) = drawWithContent {
    val lens = frame()
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@drawWithContent
    val x = (.5f + lens.position - index) * w
    val half = w * lens.widthScale / 2f
    val radius = (h / 2f - 4.dp.toPx()) * lens.heightScale
    val left = x - half
    val right = x + half
    if (right <= 0f || left >= w) {
        if (!inside) drawContent()
        return@drawWithContent
    }
    val path = Path().apply {
        addRoundRect(RoundRect(left, h / 2 - radius, right, h / 2 + radius, CornerRadius(radius)))
    }
    if (!inside) {
        clipPath(path, ClipOp.Difference) { this@drawWithContent.drawContent() }
        return@drawWithContent
    }
    clipPath(path) {
        if (lens.lift < .001f && abs(lens.strain) < .001f) {
            this@drawWithContent.drawContent()
        } else {
            // Reuse the single recorded icon + label layer. Integer strip boundaries
            // avoid seams and work on Android 10 without a bitmap readback or AGSL.
            val step = (w / 16).roundToInt().coerceAtLeast(1)
            val start = left.toInt().coerceAtLeast(0)
            val end = kotlin.math.ceil(right).toInt().coerceAtMost(w.toInt())
            for (a in start until end step step) {
                val b = minOf(a + step, end)
                val from = a - lens.displacement(a.toFloat(), x, half, w)
                val to = b - lens.displacement(b.toFloat(), x, half, w)
                val sx = (b - a) / (to - from)
                clipRect(a.toFloat(), 0f, b.toFloat(), h) {
                    translate(a - from * sx, 0f) {
                        scale(sx, 1f + .16f * lens.lift, Offset(0f, h / 2f)) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            }
        }
    }
}
