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

/** Botón para grabar hasta 5 s de audio que se manda con el próximo llamado. */
@Composable
internal fun VoiceControl(recorder: VoiceRecorder, version: Int, onChange: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var recording by remember { mutableStateOf(false) }
    val hasAudio = remember(version, recording) { recorder.hasAudio }

    fun stop() {
        recording = false
        recorder.stop()
        scope.launch { progress.snapTo(0f) }
        haptic(false)
        onChange()
    }
    fun start() {
        if (recorder.start { scope.launch { stop() } }) {
            recording = true
            haptic(true)
            scope.launch { progress.snapTo(0f); progress.animateTo(1f, tween(VoiceRecorder.MAX_MS, easing = LinearEasing)) }
        }
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() }
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.discard() } }

    val press = remember { MutableInteractionSource() }
    AnimatedContent(
        targetState = when { recording -> 1; hasAudio -> 2; else -> 0 },
        transitionSpec = { (fadeIn(tween(200, easing = EaseOut)) + scaleIn(tween(200, easing = EaseOut), .94f)).togetherWith(fadeOut(tween(100))) },
        label = "voice"
    ) { state ->
        when (state) {
            2 -> Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = .14f)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoundIcon("▶", Pal.Mint) { recorder.play() }
                Text(tr("Tu grito va con el llamado", "Your shout goes with the call"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                RoundIcon("✕", Color.White.copy(alpha = .2f), Color.White) { recorder.discard(); onChange() }
            }
            else -> Box(
                Modifier.fillMaxWidth().height(52.dp).pressScale(press, .96f).clip(CircleShape)
                    .background(if (state == 1) Pal.Coral.copy(alpha = .35f) else Color.White.copy(alpha = .14f))
                    .clickable(press, LocalIndication.current, role = SemRole.Button) {
                        when {
                            recording -> stop()
                            ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> start()
                            else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (state == 1) Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).align(Alignment.CenterStart).background(Pal.Coral))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pulse = rememberPulse(700)
                    Box(
                        Modifier.size(12.dp).graphicsLayer { if (state == 1) { scaleX = .8f + .4f * pulse; scaleY = scaleX } }
                            .clip(CircleShape).background(if (state == 1) Color.White else Pal.Coral)
                    )
                    Text(
                        if (state == 1) tr("Grabando… toca para terminar", "Recording… tap to stop") else tr("Grabar tu grito (5 s)", "Record your shout (5 s)"),
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(glyph: String, bg: Color, fg: Color = Pal.Dark, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Box(
        Modifier.size(40.dp).pressScale(press, .9f).clip(CircleShape).background(bg)
            .clickable(press, LocalIndication.current, role = SemRole.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

// ---------- Cocinero: "falta 10 min" ----------

@Composable
internal fun SoonButton(lastSoon: Long) {
    val ctx = LocalContext.current
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val recent = lastSoon > 0 && System.currentTimeMillis() - lastSoon < 10 * 60_000
    PillButton(
        when { sending -> tr("Avisando…", "Calling…"); failed -> tr("No se pudo. Reintentar", "Failed. Try again"); recent -> tr("Avisado: falta 10 min ✓", "Sent: 10 min to go ✓"); else -> tr("Avisar: falta 10 min", "Send: 10 min to go") },
        Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
        Modifier.fillMaxWidth(), height = 52.dp, fontSize = 17.sp, enabled = !sending
    ) {
        sending = true
        failed = false
        Calls.soon(ctx) { ok -> sending = false; failed = !ok }
    }
}

// ---------- Cocinero: quién viene ----------

/** Lista de respuestas + los de la casa que todavía no respondieron. */
@Composable
internal fun AnswersList(prefs: Prefs, tick: Long, burst: Int) {
    val answers = remember(tick) { prefs.answers }
    val members = remember(tick) { prefs.members.filter { it.role == Role.EATER } }
    val lastCall = remember(tick) { prefs.lastCallTime }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastCall) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }

    val answered = answers.map { it.name }.toSet()
    val waiting = if (lastCall > 0) members.filter { it.name !in answered } else emptyList()
    val late = lastCall > 0 && now - lastCall > Calls.NO_ANSWER_MS
    val palette = listOf(Pal.Lavender, Pal.Teal, Pal.Pink, Pal.Butter)

    when {
        lastCall == 0L && members.isEmpty() -> PersonRow(tr("Todavía no avisaste", "You haven't called yet"), null, Pal.Surface2, Mood.SLEEPY)
        lastCall == 0L -> members.forEachIndexed { i, m -> PersonRow(m.name, tr("En la casa", "In the house") to (Pal.Surface2 to Pal.Muted), palette[i % 4], Mood.SLEEPY) }
        answers.isEmpty() && waiting.isEmpty() -> PersonRow(tr("Esperando respuestas…", "Waiting for answers…"), null, Pal.Lavender, Mood.SLEEPY)
        else -> Box {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                answers.forEachIndexed { i, a ->
                    key(a.name, a.reply) {
                        PersonRow(
                            a.name, a.reply.status to a.reply.colors(), palette[i % 4],
                            if (a.reply == Reply.NO) Mood.SLEEPY else Mood.HAPPY,
                            Modifier.enter(delayMs = 60 * i, bounce = true), jump = a.reply != Reply.NO
                        )
                    }
                }
                waiting.forEachIndexed { i, m ->
                    key("w" + m.id) {
                        PersonRow(
                            m.name,
                            if (late) tr("No responde", "Not answering") to (Color(0xFF4A1E2A) to Color(0xFFFF8A8A)) else tr("Esperando…", "Waiting…") to (Pal.Surface2 to Pal.Muted),
                            palette[(answers.size + i) % 4], Mood.SLEEPY, Modifier.enter(60 * (answers.size + i))
                        )
                    }
                }
            }
            ConfettiBurst(burst, Modifier.matchParentSize(), count = 10, reach = .9f)
        }
    }
}

@Composable
internal fun PersonRow(
    name: String, status: Pair<String, Pair<Color, Color>>?, color: Color, mood: Mood,
    modifier: Modifier = Modifier, jump: Boolean = false,
) {
    val hop = remember { Animatable(if (jump) 1f else 0f) }
    LaunchedEffect(Unit) { if (jump) { delay(140); hop.animateTo(0f, androidx.compose.animation.core.spring(.3f, 260f)) } }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Pal.Surface).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FaceAvatar(color, mood, 46.dp, Modifier.graphicsLayer {
            translationY = -14.dp.toPx() * hop.value
            rotationZ = -18f * hop.value
        })
        Text(name, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        status?.let { (text, c) -> Chip(text, c.first, c.second, dot = c.second) }
    }
}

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
