package com.casa.alacomida.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp

/**
 * Ilustraciones dibujadas a mano con formas vectoriales (sin imágenes):
 * pesan casi nada y se ven nítidas en cualquier pantalla.
 * Las coordenadas vienen de un lienzo virtual (viewBox) y se escalan.
 */
private class Pen(val ds: DrawScope, val s: Float) {
    fun o(x: Number, y: Number) = Offset(x.toFloat() * s, y.toFloat() * s)
    fun z(w: Number, h: Number) = Size(w.toFloat() * s, h.toFloat() * s)
    fun n(v: Number) = v.toFloat() * s

    fun circle(c: Color, cx: Number, cy: Number, r: Number) = ds.drawCircle(c, n(r), o(cx, cy))
    fun circle(b: Brush, cx: Number, cy: Number, r: Number) = ds.drawCircle(b, n(r), o(cx, cy))
    fun oval(c: Color, cx: Number, cy: Number, rx: Number, ry: Number, alpha: Float = 1f) =
        ds.drawOval(c, o(cx.toFloat() - rx.toFloat(), cy.toFloat() - ry.toFloat()), z(rx.toFloat() * 2, ry.toFloat() * 2), alpha)
    fun rrect(c: Color, x: Number, y: Number, w: Number, h: Number, r: Number) =
        ds.drawRoundRect(c, o(x, y), z(w, h), CornerRadius(n(r)))
    fun line(c: Color, x1: Number, y1: Number, x2: Number, y2: Number, w: Number) =
        ds.drawLine(c, o(x1, y1), o(x2, y2), n(w), StrokeCap.Round)
    fun fill(c: Color, b: P.() -> Unit) = ds.drawPath(P(s).apply(b).path, c)
    fun stroke(c: Color, w: Number, b: P.() -> Unit) =
        ds.drawPath(P(s).apply(b).path, c, style = Stroke(n(w), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

class P(private val s: Float) {
    val path = Path()
    private fun f(v: Number) = v.toFloat() * s
    fun m(x: Number, y: Number) = path.moveTo(f(x), f(y))
    fun l(x: Number, y: Number) = path.lineTo(f(x), f(y))
    @Suppress("DEPRECATION")
    fun q(x1: Number, y1: Number, x: Number, y: Number) = path.quadraticBezierTo(f(x1), f(y1), f(x), f(y))
    fun c(x1: Number, y1: Number, x2: Number, y2: Number, x: Number, y: Number) = path.cubicTo(f(x1), f(y1), f(x2), f(y2), f(x), f(y))
    fun z() = path.close()
}

private fun DrawScope.pen(viewW: Float, block: Pen.() -> Unit) = Pen(this, size.width / viewW).block()

private val Ink = Color(0xFF2B2238)

/**
 * Olla feliz con bracitos, vapor y corazón (viewBox 200×190).
 * [lid] 0→1 levanta la tapa y suelta una bocanada de vapor.
 */
@Composable
fun PotCharacter(modifier: Modifier = Modifier, lid: Float = 0f) = Canvas(modifier.aspectRatio(200f / 190f)) {
    pen(200f) {
        val steam = Color.White.copy(alpha = .75f)
        val lift = -n(30) * lid
        ds.translate(0f, lift * 1.6f) {
            stroke(steam, 6) { m(70, 34); c(62, 25, 78, 20, 70, 10) }
            stroke(steam, 6) { m(130, 34); c(122, 25, 138, 20, 130, 10) }
            if (lid > .05f) {
                val puff = Color.White.copy(alpha = .8f * lid)
                stroke(puff, 6) { m(100, 30); c(92, 18, 108, 10, 100, -4) }
                stroke(puff, 5) { m(46, 40); c(40, 30, 52, 24, 44, 14) }
                stroke(puff, 5) { m(154, 40); c(148, 30, 160, 24, 152, 14) }
            }
            fill(Color(0xFFFF6F8E)) { m(92, 22); c(92, 16, 100, 14, 100, 20); c(100, 14, 108, 16, 108, 22); c(108, 29, 100, 33, 100, 33); c(100, 33, 92, 29, 92, 22); z() }
        }
        stroke(Pal.Butter, 16) { m(34, 118); q(10, 110, 10, 80) }
        stroke(Pal.Butter, 16) { m(166, 118); q(190, 110, 190, 80) }
        circle(Pal.Coral, 10, 76, 12); circle(Pal.Coral, 190, 76, 12)
        val body = P(s).apply { path.addRoundRect(androidx.compose.ui.geometry.RoundRect(n(28), n(68), n(172), n(176), CornerRadius(n(48)))) }.path
        ds.drawPath(body, Pal.Butter)
        ds.clipPath(body) { ds.drawRect(Color(0xFFF7C95A), o(28, 148), z(144, 30)) }
        ds.translate(0f, lift) {
            ds.rotate(-9f * lid, o(100, 68)) {
                oval(Pal.Coral, 100, 68, 82, 17)
                oval(Color(0xFFFFA898), 100, 62, 70, 8)
                circle(Pal.Coral, 100, 46, 12); circle(Color(0xFFFFC2B8), 96, 42, 4)
            }
        }
        for (x in listOf(72, 128)) {
            circle(Ink, x, 108, 13); circle(Color.White, x + 4, 103, 5); circle(Color.White, x - 4, 112, 2.2)
        }
        fill(Color(0xFF7A1F2B)) { m(88, 126); q(100, 144, 112, 126); z() }
        oval(Color(0xFFFF6F7E), 100, 134, 6, 3.5)
        oval(Color(0xFFFF8A9A), 50, 128, 11, 7); oval(Color(0xFFFF8A9A), 150, 128, 11, 7)
    }
}

/** Comensal hambriento con tenedor, cuchillo, babero y baba (viewBox 260×240). */
@Composable
fun HungryBlob(modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(260f / 240f)) {
    pen(260f) {
        stroke(Pal.Cream, 7) { m(44, 30); l(44, 60); c(44, 73, 64, 73, 64, 60); l(64, 30) }
        stroke(Pal.Cream, 7) { m(54, 30); l(54, 54) }
        stroke(Pal.Cream, 7) { m(54, 70); l(54, 140) }
        fill(Pal.Cream) { m(204, 26); c(226, 34, 230, 72, 214, 86); l(204, 86); z() }
        stroke(Pal.Cream, 8) { m(206, 86); l(206, 140) }
        circle(Pal.Lavender, 54, 140, 13); circle(Pal.Lavender, 206, 140, 13)
        circle(Brush.radialGradient(listOf(Color(0xFFE2D9FF), Color(0xFFA48BFF)), o(105, 108), n(130)), 130, 140, 92)
        fill(Color.White) { m(96, 196); l(164, 196); l(130, 226); z() }
        circle(Pal.Pink, 118, 206, 3); circle(Pal.Pink, 142, 206, 3); circle(Pal.Pink, 130, 216, 3)
        for ((ex, px) in listOf(98 to 101, 162 to 165)) {
            oval(Color.White, ex, 128, 22, 24)
            circle(Ink, px, 120, 13); circle(Color.White, px + 4, 114, 5); circle(Color.White, px - 5, 125, 2.2)
        }
        oval(Pal.Pink, 72, 160, 13, 8, .7f); oval(Pal.Pink, 188, 160, 13, 8, .7f)
        oval(Color(0xFF3B2A85), 130, 168, 14, 12)
        oval(Color(0xFFFF7A9A), 130, 174, 8, 4)
        fill(Pal.Sky) { m(142, 172); q(148, 186, 143, 194); c(140, 198, 133, 197, 133, 191); q(136, 183, 137, 175); z() }
    }
}

/** Mamá chef gritando con cuchara de palo (viewBox 340×360). [happy] = ya confirmaste: sonríe. */
@Composable
fun MamaChef(modifier: Modifier = Modifier, happy: Boolean = false, fury: Int = 0) = Canvas(modifier.aspectRatio(340f / 360f)) {
    pen(340f) {
        val angry = !happy && fury >= 2
        if (happy) {
            fill(Color(0xFFFF6F8E)) { m(42, 120); c(42, 104, 60, 100, 60, 114); c(60, 100, 78, 104, 78, 120); c(78, 136, 60, 146, 60, 146); c(60, 146, 42, 136, 42, 120); z() }
        } else {
            val anger = Pal.Butter
            stroke(anger, 8) { m(38, 104); q(50, 108, 54, 120) }
            stroke(anger, 8) { m(80, 104); q(68, 108, 64, 120) }
            stroke(anger, 8) { m(38, 146); q(50, 142, 54, 130) }
            stroke(anger, 8) { m(80, 146); q(68, 142, 64, 130) }
            if (fury >= 1) {
                stroke(anger, 7) { m(22, 226); q(32, 229, 35, 240) }
                stroke(anger, 7) { m(58, 226); q(48, 229, 45, 240) }
                stroke(anger, 7) { m(22, 262); q(32, 259, 35, 248) }
                stroke(anger, 7) { m(58, 262); q(48, 259, 45, 248) }
            }
        }
        ds.rotate(16f, o(292, 110)) {
            rrect(Color(0xFFB8702F), 286, 40, 13, 150, 6.5)
            oval(Color(0xFFE39A52), 292, 34, 23, 31)
            oval(Color(0xFFF2B77A), 286, 26, 8, 12)
        }
        stroke(Color(0xFFFFB48A), 28) { m(238, 254); c(272, 236, 290, 206, 293, 172) }
        circle(Color(0xFFFFB48A), 294, 164, 21)
        fill(Color.White) { m(66, 360); c(66, 292, 108, 268, 165, 268); c(222, 268, 264, 292, 264, 360); z() }
        fill(Pal.Pink) { m(122, 360); l(128, 298); l(202, 298); l(208, 360); z() }
        circle(Color(0xFF5A2E1E), 80, 178, 27); circle(Color(0xFF5A2E1E), 250, 178, 27)
        val skin = if (angry) listOf(Color(0xFFFFB8A0), Color(0xFFF2604F)) else listOf(Color(0xFFFFE0C8), Color(0xFFFFA97E))
        circle(Brush.radialGradient(skin, o(136, 150), n(150)), 165, 190, 92)
        circle(Color.White, 120, 72, 36); circle(Color.White, 165, 50, 45); circle(Color.White, 210, 72, 36)
        rrect(Color.White, 103, 90, 124, 38, 14)
        rrect(Color(0xFFEDE6F7), 103, 112, 124, 16, 8)
        if (happy) {
            stroke(Ink, 9) { m(122, 202); q(136, 184, 150, 202) }
            stroke(Ink, 9) { m(180, 202); q(194, 184, 208, 202) }
            oval(Color(0xFFFF6B7A), 104, 226, 18, 11, .7f); oval(Color(0xFFFF6B7A), 226, 226, 18, 11, .7f)
            fill(Color(0xFF4A1626)) { m(126, 228); q(165, 236, 204, 228); q(198, 274, 165, 276); q(132, 274, 126, 228); z() }
            oval(Color(0xFFFF6B6B), 165, 260, 20, 9)
        } else {
            line(Ink, 110, 158, 150, 176, 12); line(Ink, 220, 158, 180, 176, 12)
            oval(Color.White, 136, 196, 17, 14); circle(Ink, 141, 199, 8)
            oval(Color.White, 194, 196, 17, 14); circle(Ink, 189, 199, 8)
            oval(Color(0xFFFF6B7A), 104, 226, 16, 10, .5f); oval(Color(0xFFFF6B7A), 226, 226, 16, 10, .5f)
            fill(Color(0xFF4A1626)) { m(128, 226); q(165, 212, 202, 226); q(198, 278, 165, 280); q(132, 278, 128, 226); z() }
            oval(Color(0xFFFF6B6B), 165, 264, 21, 10)
            stroke(Color.White, 7) { m(136, 230); q(165, 221, 194, 230) }
        }
    }
}

/** Carita de chef para la carta de rol (viewBox 120×140). */
@Composable
fun ChefFace(modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(120f / 140f)) {
    pen(120f) {
        circle(Color.White, 40, 38, 18); circle(Color.White, 60, 28, 22); circle(Color.White, 80, 38, 18)
        rrect(Color.White, 36, 42, 48, 18, 7)
        circle(Color(0xFFFFC9A3), 60, 92, 40)
        stroke(Pal.Dark, 3.5) { m(44, 84); q(49, 78, 54, 84) }
        stroke(Pal.Dark, 3.5) { m(66, 84); q(71, 78, 76, 84) }
        fill(Color(0xFF7A1F2B)) { m(50, 98); q(60, 112, 70, 98); z() }
        oval(Color(0xFFFF6F7E), 38, 100, 7, 4, .7f); oval(Color(0xFFFF6F7E), 82, 100, 7, 4, .7f)
    }
}

/** Carita hambrienta para la carta de rol (viewBox 120×140). */
@Composable
fun HungryFace(modifier: Modifier = Modifier) = Canvas(modifier.aspectRatio(120f / 140f)) {
    pen(120f) {
        stroke(Color.White, 5) { m(18, 40); l(18, 62); c(18, 71, 32, 71, 32, 62); l(32, 40) }
        stroke(Color.White, 5) { m(25, 40); l(25, 58) }
        stroke(Color.White, 5) { m(25, 69); l(25, 119) }
        circle(Color(0xFFE2FFF7), 66, 88, 40)
        oval(Color.White, 52, 82, 9, 10); circle(Pal.Dark, 54, 80, 5)
        oval(Color.White, 80, 82, 9, 10); circle(Pal.Dark, 82, 80, 5)
        oval(Pal.Dark, 66, 106, 11, 8)
        fill(Pal.Sky) { m(74, 110); q(77, 120, 73, 126); c(71, 129, 67, 128, 67, 124); q(69, 118, 70, 112); z() }
    }
}

enum class Mood { HAPPY, SLEEPY, CHEF }

/** Avatar redondo con carita. */
@Composable
fun FaceAvatar(color: Color, mood: Mood, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) {
    pen(48f) {
        circle(color, 24, 24, 24)
        when (mood) {
            Mood.HAPPY, Mood.CHEF -> {
                stroke(Ink, 2.6) { m(14, 22); q(18, 18, 22, 22) }
                stroke(Ink, 2.6) { m(26, 22); q(30, 18, 34, 22) }
                fill(Ink) { m(18, 29); q(24, 36, 30, 29); z() }
                oval(Color(0xFFFF6F8E), 13, 29, 4, 2.5, .6f); oval(Color(0xFFFF6F8E), 35, 29, 4, 2.5, .6f)
            }
            Mood.SLEEPY -> {
                line(Ink, 14, 23, 22, 23, 2.6); line(Ink, 26, 23, 34, 23, 2.6)
                oval(Ink, 24, 31, 3.5, 3)
                stroke(Ink, 1.8) { m(36, 10); l(41, 10); l(36, 15); l(41, 15) }
            }
        }
    }
}
