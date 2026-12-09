package com.casa.alacomida.ui

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------- Curvas ----------

/** Arranque rápido y frenada larga: para lo que entra o responde a un toque. */
val EaseOut = CubicBezierEasing(.23f, 1f, .32f, 1f)
/** Suave en ambos extremos: para lo que se mueve en pantalla. */
val EaseInOut = CubicBezierEasing(.77f, 0f, .175f, 1f)
/** Tipo seno: para flotar y latir en bucle sin tirones. */
val EaseSine = CubicBezierEasing(.37f, 0f, .63f, 1f)

/** Rebote juguetón (para premios). */
fun <T> bouncy() = spring<T>(dampingRatio = .38f, stiffness = 380f)

// ---------- Accesibilidad ----------

/** true si el usuario desactivó las animaciones en Android (Opciones de accesibilidad). */
@Composable
fun rememberReduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

// ---------- Vibración ----------

/** Devuelve una función que hace vibrar: fuerte = confirmación, suave = tic. */
@Composable
fun rememberHaptic(): (Boolean) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { strong: Boolean ->
            val k = when {
                strong && Build.VERSION.SDK_INT >= 30 -> HapticFeedbackConstants.CONFIRM
                strong -> HapticFeedbackConstants.LONG_PRESS
                Build.VERSION.SDK_INT >= 27 -> HapticFeedbackConstants.KEYBOARD_PRESS
                else -> HapticFeedbackConstants.VIRTUAL_KEY
            }
            view.performHapticFeedback(k)
        }
    }
}

// ---------- Modificadores ----------

/** Se aplasta al presionar (rápido) y rebota al soltar (resorte). */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = .95f): Modifier = composed {
    val isPressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (isPressed) pressed else 1f,
        if (isPressed) tween(110, easing = EaseOut) else spring(dampingRatio = .42f, stiffness = 520f),
        label = "press"
    )
    graphicsLayer { scaleX = s; scaleY = s }
}

/** Entrada: desde un poco más chico, transparente y abajo. bounce = con rebote. */
fun Modifier.enter(delayMs: Int = 0, bounce: Boolean = false): Modifier = composed {
    val reduce = rememberReduceMotion()
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (a.value < 1f) {
            delay(delayMs.toLong())
            a.animateTo(1f, if (bounce) bouncy() else tween(360, easing = EaseOut))
        }
    }
    graphicsLayer {
        val v = a.value
        alpha = v.coerceIn(0f, 1f)
        val s = .9f + .1f * v
        scaleX = s; scaleY = s
        translationY = (1f - v) * 18.dp.toPx()
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())

// ---------- Confites ----------

private class Bit(val angle: Float, val speed: Float, val color: Color, val spin: Float, val w: Float)

/** Explosión corta de confites. Cambia [trigger] (>0) para dispararla. */
@Composable
fun ConfettiBurst(trigger: Int, modifier: Modifier = Modifier, count: Int = 8, reach: Float = .45f) {
    val reduce = rememberReduceMotion()
    val t = remember { Animatable(1f) }
    val colors = listOf(Pal.Butter, Pal.Pink, Pal.Mint, Pal.Sky, Pal.Peach, Pal.Lavender)
    val bits = remember(trigger) {
        val r = Random(trigger)
        List(count) { i ->
            Bit(
                angle = (i * 360f / count + r.nextInt(-18, 18) - 90f) * (Math.PI / 180).toFloat(),
                speed = .65f + r.nextFloat() * .35f,
                color = colors[(i + trigger) % colors.size],
                spin = r.nextInt(-280, 280).toFloat(),
                w = if (i % 3 == 0) 1f else 1.8f,
            )
        }
    }
    LaunchedEffect(trigger) {
        if (trigger > 0 && !reduce) { t.snapTo(0f); t.animateTo(1f, tween(950, easing = LinearEasing)) }
    }
    Canvas(modifier) {
        val v = t.value
        if (v >= 1f) return@Canvas
        val e = EaseOut.transform(v)
        val c = Offset(size.width / 2, size.height / 2)
        val unit = 5.dp.toPx()
        bits.forEach { b ->
            val d = size.minDimension * reach * b.speed * e
            val p = Offset(c.x + cos(b.angle) * d, c.y + sin(b.angle) * d + v * v * 40.dp.toPx())
            rotate(b.spin * v, p) {
                drawRoundRect(
                    b.color.copy(alpha = 1f - v * v), Offset(p.x - unit * b.w / 2, p.y - unit / 2),
                    Size(unit * b.w, unit), CornerRadius(unit / 2)
                )
            }
        }
    }
}
