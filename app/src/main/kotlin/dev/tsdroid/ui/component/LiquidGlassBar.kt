package dev.tsdroid.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.flow.first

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

internal const val TAB_SWITCH_MS = 190

internal class DockColors(primary: Color, night: Boolean) {
    val rail = if (night) Color(0xFF252525) else Color(0xFFF8F8F8)
    val inactiveInk = if (night) Color(0xFFBDBDBD) else Color(0xFF606060)

    // Mix on the neutral rail first so lifting the lens fades only the fill.
    val selection = primary.copy(alpha = if (night) .30f else .24f).compositeOver(rail)
    val selectedInk = if (night) Color.White.copy(alpha = .20f).compositeOver(primary)
        else Color.Black.copy(alpha = .24f).compositeOver(primary)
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
    val pageDragged = pager?.interactionSource?.collectIsDraggedAsState()?.value == true
    val tracking = finger != null || pageDragged
    val activeIndex by rememberUpdatedState(selectedIndex)
    val reduce = prefs.reducedMotion
    val glass = prefs.liquid
    val scope = rememberCoroutineScope()
    val motion = remember(count, glass, reduce) {
        if (glass && !reduce) DockMotion(scope) else null
    }
    DisposableEffect(motion) { onDispose { motion?.reset() } }
    LaunchedEffect(pageDragged) { if (pageDragged) motion?.reset() }
    val goal = finger ?: selectedIndex.coerceAtLeast(0).toFloat()
    val position by animateFloatAsState(
        goal, if (reduce || pager != null) tween(0) else spring(.9f, if (tracking) 2800f else 1600f),
        label = "dockPosition",
    )
    val swipeLift by animateFloatAsState(
        if (pageDragged && motion != null) 1f else 0f,
        tween(if (pageDragged) DOCK_LIFT_MS else DOCK_RELEASE_MS, easing = LinearOutSlowInEasing),
        label = "dockSwipeLift",
    )
    val visible = tracking || selectedIndex in items.indices
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val night = LocalNightMode.current
    val primary = MaterialTheme.colorScheme.primary
    val colors = remember(primary, night) { DockColors(primary, night) }
    val direction = if (rtl) -1f else 1f
    fun pagePosition() = if (pager != null) pager.currentPage + pager.currentPageOffsetFraction else position
    fun preview(index: Int) {
        val from = if (activeIndex in items.indices) pagePosition() else index.toFloat()
        motion?.press(from, index)
    }
    fun finishPreview(index: Int) {
        motion?.release(index) {
            if (pager != null) snapshotFlow { pager.isScrollInProgress }.first { !it }
        }
    }
    // Keep animation reads in draw/layer scopes. Both text passes share exactly the same lens.
    val lens = {
        val previewPosition = motion?.position
        val x = previewPosition ?: pagePosition()
        val lift = if (motion == null) 0f else maxOf(swipeLift, motion.lift)
        val lag = if (previewPosition != null) {
            val fraction = x - kotlin.math.floor(x)
            1.7f * fraction * (1f - fraction) * motion.heading * direction
        } else if (pager != null) {
            val offset = (x - pager.settledPage).coerceIn(-1f, 1f)
            1.7f * offset * (1f - abs(offset)) * direction
        } else (goal - position) * direction
        val strain = if (glass && !reduce) (lag * .38f).coerceIn(-.20f, .20f) else 0f
        DockLens(if (rtl) count - 1 - x else x, lift, strain)
    }
    val optics = rememberDockOptics(glass && !reduce)
    Box(
        modifier.pointerInput(count, rtl, pager, motion) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val slot = (size.width - 8.dp.toPx()).coerceAtLeast(1f) / count
                fun point(x: Float) = ((if (rtl) size.width - x else x) - 4.dp.toPx()) / slot
                val start = point(down.position.x).toInt().coerceIn(items.indices)
                val speed = VelocityTracker()
                speed.addPosition(down.uptimeMillis, down.position)
                down.consume()
                preview(start)
                finger = start.toFloat()
                val original = activeIndex
                var dragged = false
                var committed: Int? = null
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed || event.changes.size > 1) break
                        val delta = point(change.position.x) - point(down.position.x)
                        val raw = start + delta
                        val bound = raw.coerceIn(0f, count - 1f)
                        if (dragged || abs(delta) > .06f) {
                            dragged = true
                            if (pager == null) {
                                finger = bound + (raw - bound).coerceIn(-1f, 1f) * .12f
                            } else {
                                val current = pager.currentPage + pager.currentPageOffsetFraction
                                pager.dispatchRawDelta((bound - current) * pager.layoutInfo.pageSize)
                            }
                            motion?.drag(bound)
                        }
                        speed.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        if (!change.pressed) {
                            if (change.position.y in -size.height * .5f..size.height * 1.5f) {
                                val vx = speed.calculateVelocity().x * if (rtl) -1f else 1f
                                val coast = if (abs(delta) < .12f) 0f else (vx * .065f / slot).coerceIn(-.4f, .4f)
                                val target = (bound + coast).roundToInt().coerceIn(items.indices)
                                committed = target
                                select(target)
                            }
                            break
                        }
                    }
                } finally {
                    finger = null
                    if (dragged && committed == null && original in items.indices) select(original)
                    val destination = committed ?: original
                    if (destination in items.indices) finishPreview(destination) else motion?.reset()
                }
            }
        }.refractDock(optics, count, night, lens),
    ) {
        Box(Modifier.matchParentSize()
            .shadow(if (glass) 4.dp else 1.dp, CircleShape, clip = false)
            .then(if (glass) Modifier.lensRail(count, colors.rail, night, lens) else Modifier.background(colors.rail, CircleShape)))
        if (visible) {
            Box(Modifier.matchParentSize().padding(4.dp)
                .lensSelection(count, colors.selection, glass, night, optics == null, lens))
        }
        // Clip the unmodified ink out of the lens, then draw a magnified copy inside it.
        // Only the first row participates in hit testing and accessibility.
        repeat(if (visible) 2 else 1) { pass ->
            val inside = pass == 1
            val tint = if (inside) colors.selectedInk else colors.inactiveInk
            // Clip both rows once each. Only the canvas fallback needs per-cell deformation.
            val distortCells = inside && optics == null && glass && !reduce
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)
                .then(if (inside) Modifier.clearAndSetSemantics {} else Modifier)
                .then(if (visible) Modifier.clipInk(count, inside, lens) else Modifier)
                .then(if (distortCells) Modifier else Modifier.graphicsLayer())) {
                items.forEachIndexed { i, item ->
                    val physicalIndex = if (rtl) count - 1 - i else i
                    val semantics = if (inside) Modifier else Modifier.semantics(mergeDescendants = true) {
                        role = Role.Tab
                        selected = i == selectedIndex
                        onClick {
                            preview(i)
                            select(i)
                            finishPreview(i)
                            true
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().then(semantics)
                            .then(if (distortCells) Modifier.lensInk(physicalIndex, lens).graphicsLayer() else Modifier),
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
    val glassFillAlpha get() = .85f * (1f - lift.coerceIn(0f, 1f))
    val widthScale get() = 1f + .17f * lift + abs(strain) * .8f
    val heightScale get() = 1f + .30f * lift - abs(strain) * .55f

    /** Physical tab coordinates. The far end stays put as the near end follows the lens. */
    fun rimAt(tab: Float): Float {
        val distance = (tab - position).coerceIn(-1f, 1f)
        val weight = 1f - distance * distance
        return weight * weight * (lift + abs(strain) * 2.5f).coerceIn(0f, 1f)
    }

    // The middle of a glyph travels with the finger. Its ends bend back towards the
    // stationary ink at the rim, so a lens crossing a character visibly stretches it.
    fun displacement(x: Float, center: Float, half: Float, width: Float): Float {
        val u = ((x - center) / half).coerceIn(-1f, 1f)
        val dome = 1f - u * u
        val magnify = (x - width * .5f) * (.16f * lift + abs(strain) * .52f)
        return dome * (magnify + width * (.13f * strain - .065f * u * lift))
    }
}

/** One continuous outline for the fill and the rim. Only the drawing grows,
 * so the hit area and the neighbouring voice controls stay stationary. */
private fun Modifier.lensRail(count: Int, color: Color, night: Boolean, frame: () -> DockLens) = drawWithCache {
    val path = Path()
    val edge = Stroke(1.dp.toPx())
    val rim = Color.White.copy(alpha = if (night) .14f else .85f)
    val w = size.width
    val h = size.height
    val r = minOf(w, h) / 2f
    val inset = 4.dp.toPx()
    val slot = (w - 2f * inset).coerceAtLeast(1f) / count
    val reach = minOf(3.dp.toPx(), h * .05f)
    onDrawBehind {
        val lens = frame()
        val center = (inset + (lens.position + .5f) * slot).coerceIn(r, w - r)
        val left = reach * lens.rimAt((r - inset) / slot - .5f)
        val right = reach * lens.rimAt((w - r - inset) / slot - .5f)
        val peak = reach * lens.rimAt(lens.position)
        val a = (r + center) / 2f
        val b = (center + w - r) / 2f
        path.reset()
        path.moveTo(r, -left)
        path.cubicTo(a, -left, a, -peak, center, -peak)
        path.cubicTo(b, -peak, b, -right, w - r, -right)
        path.arcTo(Rect(w - 2f * r - right, -right, w + right, h + right), -90f, 180f, false)
        path.cubicTo(b, h + right, b, h + peak, center, h + peak)
        path.cubicTo(a, h + peak, a, h + left, r, h + left)
        path.arcTo(Rect(-left, -left, 2f * r + left, h + left), 90f, 180f, false)
        path.close()
        drawPath(path, color)
        drawPath(path, rim, style = edge)
    }
}

/** A uniform resting fill. On older devices the glass edge is drawn here,
 * with the icon magnification handled by lensInk. */
private fun Modifier.lensSelection(
    count: Int,
    color: Color,
    glass: Boolean,
    night: Boolean,
    canvasLens: Boolean,
    frame: () -> DockLens,
) = drawWithCache {
    val slot = size.width / count
    val edge = Stroke(1.dp.toPx())
    val bevel = Stroke(4.dp.toPx())
    val inset = 2.5.dp.toPx()
    val silver = Color(0xFF869FB7)
    val shine = Color.White.copy(alpha = if (night) .8f else 1f)
    val rim = Brush.linearGradient(listOf(shine, silver, shine, silver, shine))
    onDrawBehind {
        val lens = frame()
        val width = slot * lens.widthScale
        val height = size.height * lens.heightScale
        val origin = Offset(slot * (lens.position + .5f) - width / 2f, (size.height - height) / 2f)
        val bounds = Size(width, height)
        val corner = CornerRadius(minOf(width, height) / 2f)
        drawRoundRect(color, origin, bounds, corner, alpha = if (glass) lens.glassFillAlpha else 1f)
        if (canvasLens && glass && lens.lift > 0f && minOf(width, height) > 2f * inset) {
            val inner = origin + Offset(inset, inset)
            val small = Size(width - 2f * inset, height - 2f * inset)
            val radius = CornerRadius(corner.x - inset)
            drawRoundRect(silver, origin, bounds, corner, alpha = .12f * lens.lift)
            drawRoundRect(silver, inner, small, radius, alpha = .23f * lens.lift, style = bevel)
            drawRoundRect(rim, origin, bounds, corner, alpha = lens.lift, style = edge)
            drawRoundRect(shine, inner, small, radius, alpha = .46f * lens.lift, style = edge)
        }
    }
}

private fun Modifier.clipInk(count: Int, inside: Boolean, frame: () -> DockLens) = drawWithCache {
    val path = Path()
    val slot = size.width / count
    val cy = size.height / 2f
    val restRadius = cy - 4.dp.toPx()
    val op = if (inside) ClipOp.Intersect else ClipOp.Difference
    onDrawWithContent {
        val lens = frame()
        val x = (.5f + lens.position) * slot
        val half = slot * lens.widthScale / 2f
        val radius = restRadius * lens.heightScale
        path.reset()
        path.addRoundRect(RoundRect(x - half, cy - radius, x + half, cy + radius, CornerRadius(radius)))
        clipPath(path, op) { this@onDrawWithContent.drawContent() }
    }
}

private fun Modifier.lensInk(index: Int, frame: () -> DockLens) = drawWithCache {
    val w = size.width
    val h = size.height
    onDrawWithContent {
        val lens = frame()
        val x = (.5f + lens.position - index) * w
        val half = w * lens.widthScale / 2f
        val left = x - half
        val right = x + half
        if (right <= 0f || left >= w || w <= 0f || h <= 0f) return@onDrawWithContent
        if (lens.lift < .001f && abs(lens.strain) < .001f) {
            drawContent()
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
                            this@onDrawWithContent.drawContent()
                        }
                    }
                }
            }
        }
    }
}
