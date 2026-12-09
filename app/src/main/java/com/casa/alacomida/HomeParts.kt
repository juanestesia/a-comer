package com.casa.alacomida

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.ConfettiBurst
import com.casa.alacomida.ui.DarkCard
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.FaceAvatar
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Mood
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.StarIcon
import com.casa.alacomida.ui.StarsRow
import com.casa.alacomida.ui.bouncy
import com.casa.alacomida.ui.enter
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import com.casa.alacomida.ui.rememberPulse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

// ---------- Colores por respuesta ----------

internal fun Reply.colors(): Pair<Color, Color> = when (this) {
    Reply.GO -> Color(0xFF1F3B33) to Pal.Mint
    Reply.FIVE -> Color(0xFF3D3420) to Pal.Butter
    Reply.SAVE -> Color(0xFF1E3346) to Pal.Sky
    Reply.NO -> Color(0xFF45203A) to Color(0xFFFF9EB0)
}

// ---------- Cocinero: grabar el grito ----------

// ---------- Cocinero: "falta 10 min" ----------

// ---------- Cocinero: quién viene ----------

// ---------- Estrellas ----------

internal fun fmtAvg(v: Float) = String.format(Lang.locale, "%.1f", v)

/** Puntaje grande del cocinero con sus últimos comentarios. */
@Composable
internal fun MyScoreCard(score: CookScore?, tick: Long) {
    var burst by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(score?.count ?: 0) }
    LaunchedEffect(score?.count) { if ((score?.count ?: 0) > seen) burst++; seen = score?.count ?: 0 }
    Box {
        DarkCard {
            Text(tr("Tu cocina", "Your cooking"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Pal.Ink)
            if (score == null) {
                Text(tr("Todavía no tienes estrellas. Llegan después de cada comida.", "No stars yet. They come after each meal."), color = Pal.Muted, fontSize = 14.sp)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(fmtAvg(score.avg), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 46.sp, color = Pal.Butter)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StarsRow(score.avg, 20.dp)
                        Text("${score.count} ${if (score.count == 1) tr("comida puntuada", "meal rated") else tr("comidas puntuadas", "meals rated")}", color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                score.latest.forEach { CommentRow(it) }
            }
        }
        ConfettiBurst(burst, Modifier.matchParentSize(), count = 12, reach = .7f)
    }
}

@Composable
private fun CommentRow(r: Rating) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.Surface2).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(r.byName, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            StarsRow(r.stars.toFloat(), 13.dp)
        }
        if (r.comment.isNotBlank()) Text("“${r.comment}”", color = Pal.Muted, fontSize = 14.sp)
    }
}

/** Promedio de cada cocinero de la casa (lo ven todos). */
@Composable
internal fun ScoresCard(scores: List<CookScore>, title: String = tr("Cocineros de la casa", "House cooks")) {
    if (scores.isEmpty()) return
    DarkCard {
        Text(title, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Pal.Ink)
        scores.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FaceAvatar(listOf(Pal.Peach, Pal.Pink, Pal.Butter, Pal.Lavender)[i % 4], Mood.CHEF, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(s.cookName, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    Text("${s.count} ${if (s.count == 1) tr("comida", "meal") else tr("comidas", "meals")}", color = Pal.Muted, fontSize = 12.sp)
                }
                Text(fmtAvg(s.avg), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.Butter)
                StarIcon(true, 20.dp)
            }
            s.latest.firstOrNull { it.comment.isNotBlank() }?.let {
                Text("“${it.comment}” — ${it.byName}", color = Pal.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 52.dp))
            }
        }
    }
}

private fun starLabels() = listOf(tr("Toca una estrella", "Tap a star"), tr("Mala", "Bad"), tr("Regular", "Okay"), tr("Buena", "Good"), tr("Muy rica", "Delicious"), tr("¡Espectacular!", "Amazing!"))

/** "¿Cómo estuvo la comida de X?": estrellas + comentario. */
@Composable
internal fun RateCard(p: PendingRate, onSend: (Int, String) -> Unit, onSkip: () -> Unit) {
    val haptic = rememberHaptic()
    var stars by remember { mutableIntStateOf(0) }
    var comment by remember { mutableStateOf("") }
    var burst by remember { mutableIntStateOf(0) }
    var sent by remember { mutableStateOf(false) }
    LaunchedEffect(sent) { if (sent) { delay(1100); onSend(stars, comment) } }

    Box(Modifier.enter(0, bounce = true)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF3A2A55), Color(0xFF2A2140)))).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (sent) tr("¡Gracias!", "Thanks!") else tr("¿Cómo estuvo la comida de ${p.cookName}?", "How was ${p.cookName}'s cooking?"),
                fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.Ink, textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 1..5) {
                    val pop = remember { Animatable(0f) }
                    LaunchedEffect(stars) {
                        if (i <= stars) { delay(40L * (i - 1)); pop.snapTo(1f); pop.animateTo(0f, bouncy()) }
                    }
                    val press = remember { MutableInteractionSource() }
                    Box(
                        Modifier.size(52.dp).pressScale(press, .85f)
                            .graphicsLayer { val k = 1f + .35f * pop.value; scaleX = k; scaleY = k; rotationZ = -14f * pop.value }
                            .clickable(press, null, enabled = !sent, role = SemRole.Button) { haptic(i == 5); stars = i },
                        contentAlignment = Alignment.Center
                    ) { StarIcon(i <= stars, 44.dp) }
                }
            }
            Text(starLabels()[stars], color = if (stars == 0) Pal.Muted else Pal.Butter, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            OutlinedTextField(
                value = comment, onValueChange = { comment = it.take(140) },
                placeholder = { Text(tr("Un comentario (opcional)", "A comment (optional)")) }, enabled = !sent,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Pal.Butter, unfocusedBorderColor = Pal.Surface2,
                    focusedTextColor = Pal.Ink, unfocusedTextColor = Pal.Ink, cursorColor = Pal.Butter,
                    unfocusedPlaceholderColor = Pal.Muted, focusedPlaceholderColor = Pal.Muted,
                ),
                shape = RoundedCornerShape(18.dp), maxLines = 3, modifier = Modifier.fillMaxWidth()
            )
            PillButton(
                tr("Enviar", "Send"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
                Modifier.fillMaxWidth(), height = 56.dp, enabled = stars > 0 && !sent
            ) { haptic(true); burst++; sent = true }
            if (!sent) Text(
                tr("Ahora no", "Not now"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button, onClick = onSkip).padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        ConfettiBurst(burst, Modifier.matchParentSize(), count = 16, reach = .7f)
    }
}

// ---------- Comensal: respuestas rápidas ----------

/** "¡Voy!" grande y, debajo, "5 min", "Guárdame" y "No como". */
@Composable
internal fun ReplyButtons(onReply: (Reply) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(
            Reply.GO.button, Brush.linearGradient(listOf(Pal.Mint, Color(0xFFC6F7A8))), Pal.Dark,
            Modifier.fillMaxWidth(), height = 72.dp, fontSize = 26.sp
        ) { onReply(Reply.GO) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Reply.FIVE, Reply.SAVE, Reply.NO).forEach { r ->
                val (_, fg) = r.colors()
                PillButton(
                    r.button, Brush.linearGradient(listOf(Color.White.copy(alpha = .14f), Color.White.copy(alpha = .10f))), fg,
                    Modifier.weight(1f), height = 50.dp, fontSize = if (Lang.isEn) 14.sp else 16.sp
                ) { onReply(r) }
            }
        }
    }
}
