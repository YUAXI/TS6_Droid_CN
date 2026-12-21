package dev.tsdroid.ui.component

import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val overscan = 16.dp

internal fun interface DockOptics {
    fun effect(frame: DockLens, size: Size, density: Float, count: Int, night: Boolean): RenderEffect
}

@Composable
internal fun rememberDockOptics(enabled: Boolean): DockOptics? {
    if (!enabled || Build.VERSION.SDK_INT < 33 || !LocalView.current.isHardwareAccelerated) return null
    // Draw the canvas lens immediately while the driver prepares the shader.
    return produceState<DockOptics?>(null) {
        value = withContext(Dispatchers.Default) {
            try {
                RefractingDock()
            } catch (error: IllegalArgumentException) {
                Log.w("DockOptics", "Glass shader unavailable, using canvas lens", error)
                null
            }
        }
    }.value
}

/** Give the offscreen buffer room for the glass and its shadow. The measured
 * bar, pager coordinates and hit targets keep their original bounds. */
internal fun Modifier.refractDock(
    optics: DockOptics?,
    count: Int,
    night: Boolean,
    frame: () -> DockLens,
): Modifier {
    if (optics == null) return this
    return layout { measurable, constraints ->
        val pad = overscan.roundToPx()
        val layer = measurable.measure(constraints.offset(2 * pad, 2 * pad))
        layout(layer.width - 2 * pad, layer.height - 2 * pad) { layer.place(-pad, -pad) }
    }.graphicsLayer {
        val lens = frame()
        renderEffect = if (lens.lift > .001f && size.width > 0f && size.height > 0f) {
            optics.effect(lens, size, density, count, night)
        } else null
    }.padding(overscan)
}

@RequiresApi(33)
private class RefractingDock : DockOptics {
    private val shader = RuntimeShader(DOCK_GLASS)

    override fun effect(frame: DockLens, size: Size, density: Float, count: Int, night: Boolean): RenderEffect {
        val inset = (overscan.value + 4f) * density
        val slot = (size.width - inset * 2f) / count
        val center = inset + slot * (frame.position + .5f)
        val width = slot * frame.widthScale
        val height = (size.height - inset * 2f) * frame.heightScale
        shader.setFloatUniform("lens", center, size.height * .5f, width * .5f, height * .5f)
        shader.setFloatUniform("motion", density, frame.lift, frame.strain, if (night) 1f else 0f)
        shader.setFloatUniform("track", inset, slot, frame.position / (count - 1).coerceAtLeast(1))
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "scene").asComposeRenderEffect()
    }
}

// The input is the live rail, including its deforming outline, labels, badges
// and glyphs. Work in dp to keep the bevel the same size at every density.
private const val DOCK_GLASS = """
uniform shader scene;
uniform float4 lens;
uniform float4 motion;
uniform float3 track;

float capsule(float2 p, float2 axis, float radius) {
    return length(p - clamp(p, -axis, axis)) - radius;
}

float3 readPane(float2 uv, float3 ground) {
    float4 s = scene.eval(uv);
    return s.rgb + ground * (1.0 - s.a);
}

half4 main(float2 xy) {
    float scale = motion.x;
    float lift = clamp(motion.y, 0.0, 1.0);
    float night = motion.w;
    float2 p = (xy - lens.xy) / scale;
    float2 halfSize = lens.zw / scale;
    float radius = min(halfSize.x, halfSize.y);
    float2 axis = halfSize - radius;
    float2 radial = p - clamp(p, -axis, axis);
    float d = length(radial) - radius;
    float2 normal = radial / max(length(radial), 0.001);
    float4 base = scene.eval(xy);
    float aa = 0.65 / scale;
    float inside = 1.0 - smoothstep(-aa, aa, d);

    // Contact shadow is confined to the outside, including the transparent
    // margin beyond the moving rail. Keep the result premultiplied.
    float gap = max(capsule(p - float2(0.0, 3.4), axis, radius), 0.0);
    float shade = (1.0 - inside) * lift * (0.088 + 0.14 * night) * exp(-gap * gap / 31.0);
    float4 behind = mix(base, float4(0.035, 0.045, 0.065, 1.0), shade);
    if (inside <= 0.0) return half4(behind);

    // A rounded, thick edge reads outwards. The clear face magnifies about
    // each glyph's own cell so the label does not slide away from its icon.
    float depth = max(-d, 0.0);
    float bevel = min(5.5, radius * 0.40);
    float bend = smoothstep(0.0, bevel, depth) * (1.0 - smoothstep(bevel, min(radius, 14.0), depth));
    float cellX = mod(xy.x - track.x, track.y) - track.y * 0.5;
    float2 focus = float2(cellX, xy.y - lens.y);
    float2 uv = xy + lift * (normal * (2.65 * scale * bend)
        - focus * 0.138 * smoothstep(0.5, 9.0, depth));

    // Wavelengths separate only along the bevel, never through the label center.
    float edge = 1.0 - smoothstep(0.0, 7.0, depth);
    float2 split = normal.yx * (0.65 * scale * lift * edge);
    float3 ground = mix(float3(0.973), float3(0.145), night);
    float3 rgb = readPane(uv, ground);
    if (edge > 0.001) {
        rgb.r = mix(rgb.r, readPane(uv + split, ground).r, 0.38);
        rgb.b = mix(rgb.b, readPane(uv - split, ground).b, 0.38);
    }

    // A travelling reflection and its opposite caustic reveal thickness even
    // when the backing is a nearly uniform white or dark surface.
    float steer = (track.z - 0.5) * 0.78 + motion.z * 1.6;
    float2 light = normalize(float2(-0.64 + steer, -1.0));
    float facing = dot(normal, light);
    float specular = pow(abs(facing), 7.0);
    float streak = ((p.x + p.y * 0.46) / halfSize.x - steer + 0.15) * 3.8;
    float glint = exp(-streak * streak);
    float polished = exp(-abs(depth - 0.95) * 1.65);
    float lip = exp(-abs(depth - 3.1) * 0.52);
    float hairline = 1.0 - smoothstep(0.0, 0.65, depth);
    float3 surface = rgb * (1.0 + 0.24 * night);
    float3 cool = float3(0.49, 0.59, 0.70);
    surface = mix(surface, cool, 0.055 + lip * 0.42 * (1.0 - 0.6 * specular));
    float shine = polished * (0.52 + 0.58 * specular)
        + edge * (0.44 * specular + 0.24 * glint)
        + 0.13 * glint * (1.0 - smoothstep(0.0, 14.0, depth));
    float clear = 1.0 - smoothstep(0.06, 0.45, abs(rgb.g - ground.g));
    shine += glint * clear * (0.27 - night * 0.17);
    surface = mix(surface, float3(1.0), clamp(shine * (1.0 - night * 0.42), 0.0, 1.0));
    surface *= 1.0 - hairline * (0.23 - 0.14 * specular);
    return half4(mix(behind, float4(clamp(surface, 0.0, 1.0), 1.0), inside * lift));
}
"""
