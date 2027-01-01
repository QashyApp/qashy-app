package com.qashyapp.qashy.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.shadow.Shadow as DropShadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.qashyapp.qashy.theme.Glass
import com.qashyapp.qashy.theme.Qashy
import com.qashyapp.qashy.theme.lit

/** What [rememberBlurOn] says, asked once for all of the app. */
internal val LocalBlurOn = compositionLocalOf { true }

/**
 * False while the phone saves its battery: glass is then nearly solid. Android's own blur switch is not
 * asked. It is about blurring behind windows, which many phones, Galaxy ones among them, never have,
 * while this blur is the app's own drawing and works on all of them.
 */
@Composable
internal fun rememberBlurOn(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context, power) {
        if (power == null) return@DisposableEffect onDispose { }
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                saving = power.isPowerSaveMode
            }
        }
        val changes = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        context.registerReceiver(listener, changes, Context.RECEIVER_NOT_EXPORTED)
        saving = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(listener) }
    }
    return !saving
}

/**
 * A shape a layer reads as state, so that the layer keeps up with a corner that moves. A layer asks
 * for its shape again only when the shape it reads changes.
 */
@Composable
internal fun rememberLiveShape(shape: () -> Shape): () -> Shape {
    val live = rememberUpdatedState(shape())
    return remember { { live.value } }
}

/**
 * A floating piece of glass, bending and blurring what [behind] holds. It must not be inside what
 * [behind] captures: glass that looks at itself crashes.
 */
@Composable
internal fun Modifier.frosted(
    behind: Backdrop,
    glass: Glass,
    shape: () -> Shape,
    tint: Color = glass.tint,
    /** Words sit on it, so what shows through is held back. */
    words: Boolean = true,
    /** How wide the bent edge is, how far it bends, and whether it bends as a lens does. */
    edge: Dp = glass.edge,
    bend: Dp = glass.bend,
    deep: Boolean = glass.deep,
    blur: Dp = glass.blur,
    /** Where to leave a picture of this glass, for glass above it to look through. */
    into: LayerBackdrop? = null,
): Modifier {
    if (!LocalBlurOn.current) {
        val solid = tint.compositeOver(Qashy.colors.sheet).copy(alpha = 0.97f)
        val shadow = DropShadow(radius = 20.dp, color = glass.shade, offset = DpOffset(0.dp, 8.dp))
        return dropShadow(shape(), shadow).background(solid, shape()).lit(shape(), glass)
    }
    val dark = Qashy.colors.isDark
    val liveShape = rememberLiveShape(shape)
    return drawBackdrop(
        backdrop = behind,
        shape = liveShape,
        effects = {
            colorControls(saturation = 1.8f)
            blur(blur.toPx())
            if (words) {
                runtimeShaderEffect("hold", HOLD, "content") {
                    setFloatUniform("limit", glass.limit)
                    setFloatUniform("dark", if (dark) 1f else 0f)
                }
            }
            lens(edge.toPx(), bend.toPx(), depthEffect = deep)
        },
        highlight = { Highlight.Default.copy(alpha = glass.shine) },
        shadow = { Shadow(radius = 20.dp, offset = DpOffset(0.dp, 8.dp), color = glass.shade) },
        exportedBackdrop = into,
        onDrawSurface = { drawRect(tint) },
    )
}

/** Holds what shows through to no brighter than the limit on the dark theme, no darker on the light. */
private const val HOLD = """
uniform shader content;
uniform float limit;
uniform float dark;

half4 main(float2 coord) {
    half4 c = content.eval(coord);
    float l = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
    if (dark > 0.5) {
        float knee = limit * 0.7;
        if (l > knee) {
            c.rgb *= (knee + (limit - knee) * (l - knee) / (1.0 - knee)) / l;
        }
    } else {
        float knee = 1.0 - (1.0 - limit) * 0.7;
        if (l < knee) {
            float target = limit + (knee - limit) * (l / knee);
            c.rgb = mix(c.rgb, half3(c.a), half((target - l) / max(1.0 - l, 0.001)));
        }
    }
    return c;
}
"""
