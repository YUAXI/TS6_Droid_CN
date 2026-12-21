package dev.tsdroid.ui.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val DOCK_LIFT_MS = 110
internal const val DOCK_RELEASE_MS = 110
private const val TRAVEL_MS = 300
private const val SNAP_MS = 165
private val travelEasing = CubicBezierEasing(.22f, .64f, .30f, 1f)

/** A press previews a tab immediately, independently of when the pager commits it.
 * A null position hands rendering back to ordinary page swipes. */
internal class DockMotion(private val scope: CoroutineScope) {
    var position by mutableStateOf<Float?>(null)
        private set
    var lift by mutableFloatStateOf(0f)
        private set
    var heading by mutableFloatStateOf(1f)
        private set

    private var destination: Int? = null
    private var rise: Job? = null
    private var travel: Job? = null
    private var drop: Job? = null

    fun press(from: Float, target: Int) {
        drop?.cancel()
        rise?.cancel()
        rise = scope.launch {
            animate(lift, 1f, animationSpec = tween(DOCK_LIFT_MS, easing = LinearOutSlowInEasing)) { value, _ ->
                lift = value
            }
        }
        move(position ?: from, target, TRAVEL_MS)
    }

    private fun move(from: Float, target: Int, duration: Int) {
        travel?.cancel()
        destination = target
        position = from
        if (from == target.toFloat()) return
        heading = if (from < target) 1f else -1f
        travel = scope.launch {
            animate(from, target.toFloat(), animationSpec = tween(duration, easing = travelEasing)) { value, _ ->
                position = value
            }
        }
    }

    fun drag(to: Float) {
        travel?.cancel()
        travel = null
        destination = null
        val from = position ?: to
        if (to != from) heading = if (from < to) 1f else -1f
        position = to
    }

    fun release(target: Int, awaitPage: suspend () -> Unit) {
        val from = position ?: return
        if (destination != target) move(from, target, SNAP_MS)
        drop = scope.launch {
            // A quick tap must finish both animations. A long press has already
            // finished them, so the glass can sink immediately on release.
            rise?.join()
            travel?.join()
            animate(lift, 0f, animationSpec = tween(DOCK_RELEASE_MS, easing = LinearOutSlowInEasing)) { value, _ ->
                lift = value
            }
            // The pager may still be coming from the previous tab after a hold.
            // Keep the flat selection at the destination until it catches up.
            awaitPage()
            position = null
        }
    }

    fun reset() {
        drop?.cancel()
        travel?.cancel()
        rise?.cancel()
        position = null
        destination = null
        lift = 0f
    }
}
