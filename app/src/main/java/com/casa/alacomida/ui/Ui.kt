package com.casa.alacomida.ui

import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------- Fondos con brillos pastel ----------

data class Glow(val color: Color, val x: Float, val y: Float, val r: Float, val alpha: Float = .45f)

fun Modifier.glows(vararg g: Glow) = drawBehind {
    g.forEach {
        val c = Offset(size.width * it.x, size.height * it.y)
        val r = size.width * it.r
        drawCircle(Brush.radialGradient(listOf(it.color.copy(alpha = it.alpha), Color.Transparent), c, r), r, c)
    }
}

data class Star(val x: Float, val y: Float, val size: Float, val color: Color, val dot: Boolean = false)

/** Destellos de 4 puntas y puntitos que titilan. */
@Composable
fun Sparkles(stars: List<Star>, modifier: Modifier = Modifier, moon: Offset? = null) {
    val reduce = rememberReduceMotion()
    val tw by rememberInfiniteTransition(label = "tw").animateFloat(
        1f, .4f, infiniteRepeatable(tween(1800, easing = EaseSine), RepeatMode.Reverse), label = "a"
    )
    val a = if (reduce) 1f else tw
    Canvas(modifier) {
        stars.forEachIndexed { i, st ->
            val c = Offset(size.width * st.x, size.height * st.y)
            val r = st.size.dp.toPx()
            val alpha = if (i % 2 == 0) a else 1f
            if (st.dot) {
                drawCircle(st.color.copy(alpha = st.color.alpha * alpha), r, c)
            } else {
                val k = r * .28f
                val p = Path().apply {
                    moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
                    lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
                }
                drawPath(p, st.color.copy(alpha = st.color.alpha * alpha))
            }
        }
        moon?.let {
            val c = Offset(size.width * it.x, size.height * it.y)
            val r = 26.dp.toPx()
            val full = Path().apply { addOval(Rect(c, r)) }
            val bite = Path().apply { addOval(Rect(Offset(c.x - r * .45f, c.y - r * .3f), r * .9f)) }
            drawPath(Path.combine(PathOperation.Difference, full, bite), Pal.Butter)
        }
    }
}

/** Bloque superior de color con esquinas inferiores redondeadas. */
@Composable
fun Hero(height: Dp, base: Brush, glows: Array<Glow>, stars: List<Star>, moon: Offset? = null, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(height)
            .clip(RoundedCornerShape(bottomStart = 56.dp, bottomEnd = 56.dp))
            .background(base).glows(*glows)
    ) {
        Sparkles(stars, Modifier.matchParentSize(), moon)
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

// ---------- Animaciones en bucle (calmas, para que las acciones destaquen) ----------

/** Flotar suave arriba/abajo (en px). */
@Composable
fun rememberBob(amplitudePx: Float = 12f, periodMs: Int = 2200): Float {
    val reduce = rememberReduceMotion()
    val v by rememberInfiniteTransition(label = "bob").animateFloat(
        0f, -amplitudePx, infiniteRepeatable(tween(periodMs, easing = EaseSine), RepeatMode.Reverse), label = "y"
    )
    return if (reduce) 0f else v
}

/** 0→1→0 para latidos lentos. */
@Composable
fun rememberPulse(periodMs: Int = 2000): Float {
    val reduce = rememberReduceMotion()
    val v by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(periodMs, easing = EaseSine), RepeatMode.Reverse), label = "p"
    )
    return if (reduce) .5f else v
}

/** Temblor de enojo en ráfagas: tiembla medio segundo, pausa y repite (grados). */
@Composable
fun rememberWiggle(): Float {
    val reduce = rememberReduceMotion()
    val v by rememberInfiniteTransition(label = "wig").animateFloat(
        0f, 0f,
        infiniteRepeatable(keyframes {
            durationMillis = 1400
            0f at 0; -4.5f at 60; 4.5f at 130; -4f at 200; 4f at 270; -3f at 340; 3f at 410; -1.5f at 470; 0f at 530
            0f at 1400
        }),
        label = "r"
    )
    return if (reduce) 0f else v
}

// ---------- Componentes ----------

@Composable
fun PillButton(
    text: String,
    brush: Brush,
    textColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 60.dp,
    fontSize: TextUnit = 20.sp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    Box(
        modifier.height(height).pressScale(interaction, .96f).alpha(if (enabled) 1f else .45f).clip(CircleShape).background(brush)
            .clickable(interaction, LocalIndication.current, enabled = enabled, role = Role.Button) { haptic(false); onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = fontSize, color = textColor, textAlign = TextAlign.Center)
    }
}

@Composable
fun Chip(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, dot: Color? = null, spaced: Boolean = false) {
    Row(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        dot?.let { Box(Modifier.size(8.dp).clip(CircleShape).background(it)) }
        Text(
            text, color = fg, fontSize = if (spaced) 12.sp else 13.sp, fontWeight = FontWeight.ExtraBold,
            fontFamily = if (spaced) Fredoka else Nunito,
            letterSpacing = if (spaced) 1.8.sp else 0.sp
        )
    }
}

@Composable
fun DarkCard(modifier: Modifier = Modifier, color: Color = Pal.Surface, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(color).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun Tile(title: String, bg: Brush, fg: Color, modifier: Modifier = Modifier, icon: @Composable BoxScope.() -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(26.dp)).background(bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = .75f)), contentAlignment = Alignment.Center, content = icon)
        Text(title, color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp)
    }
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

/** Estrella redondeadita de 5 puntas. */
@Composable
fun StarIcon(filled: Boolean, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    val c = Offset(this.size.width / 2, this.size.height / 2 + this.size.height * .04f)
    val ro = this.size.minDimension / 2
    val ri = ro * .48f
    val p = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) ro else ri
        val a = Math.toRadians((-90 + i * 36).toDouble())
        val x = c.x + (r * kotlin.math.cos(a)).toFloat()
        val y = c.y + (r * kotlin.math.sin(a)).toFloat()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    val style = androidx.compose.ui.graphics.drawscope.Stroke(
        ro * .16f, join = androidx.compose.ui.graphics.StrokeJoin.Round
    )
    if (filled) {
        drawPath(p, Pal.Butter)
        drawPath(p, Pal.Butter, style = style)
    } else {
        drawPath(p, Color.White.copy(alpha = .18f), style = style)
    }
}

/** Fila de estrellas para mostrar un promedio (redondeado). */
@Composable
fun StarsRow(value: Float, size: Dp = 16.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(5) { StarIcon(it < kotlin.math.round(value).toInt(), size) }
    }
}
