package com.casa.alacomida

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.HungryBlob
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.StarIcon
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberBob
import com.casa.alacomida.ui.rememberHaptic
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Colores del globo (claro sobre la noche) ----------

private val BubbleBg = Pal.Ink
private val BubbleText = Pal.Dark
private val BubbleMuted = Color(0xFF4F4466)
private val BubbleQuiet = Color(0xFFE4DBF4)
private val BubbleError = Color(0xFFA8241C)

/** Lo que el personaje dice ahora. Se muestra una cosa a la vez. */
private sealed interface Say {
    val key: String

    data class Ringing(val cook: String) : Say { override val key = "ring" }
    data class Failed(val m: Mine) : Say { override val key = "fail-${m.kind}" }
    data class Missed(val id: String, val cook: String, val t: Long) : Say { override val key = "missed" }
    data class Perm(val item: PermItem, val n: Int) : Say { override val key = "perm" }
    data class Question(val a: Ask) : Say { override val key = "ask" }
    data class Rate(val p: PendingRate) : Say { override val key = "rate" }
    data class Replied(val m: Mine) : Say { override val key = "replied" }
    data object Waiting : Say { override val key = "wait" }

    /** Las que piden algo; las demás solo informan. */
    val actionable get() = this !is Replied && this !is Waiting
}

private class Ring(val id: String, val t: Long, val cook: String)

private fun lastRing(p: Prefs): Ring? = p.str("lastRing")?.let {
    runCatching { JSONObject(it).let { o -> Ring(o.getString("id"), o.getLong("t"), o.optString("cook")) } }.getOrNull()
}

/** Un aviso que sonó y nadie contestó: se puede responder hasta una hora después. */
private const val MISSED_MS = 60 * 60_000L

private fun hhmm(ms: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
internal fun EaterHome(prefs: Prefs, tick: Long, resumeTick: Int, permsForTest: List<PermItem>? = null, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tick) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }

    val perms = permsForTest ?: key(resumeTick, tick) { rememberPermItems() }
    val ringing = remember(tick) { AlarmController.isRinging }
    val ringCook = remember(tick) { AlarmController.currentFrom.ifBlank { prefs.lastCallerName } }
    val ask = remember(tick) { Today.pendingAsk(prefs) }
    val rate = remember(tick, now) { prefs.pendingRate?.takeIf { now >= it.dueAt && now - it.dueAt < 12 * 3600_000L } }
    val ack = remember(tick, now) { Mine.get(prefs, Mine.ACK, now) }
    val eat = remember(tick, now) { Mine.get(prefs, Mine.EAT, now)?.takeIf { Today.isToday(it.time) } }
    val rated = remember(tick, now) { Mine.get(prefs, Mine.RATE, now) }
    val ring = remember(tick, now) { lastRing(prefs) }
    val scores = remember(tick) { prefs.cookScores() }

    val says = buildList {
        if (ringing) add(Say.Ringing(ringCook))
        listOfNotNull(ack, eat, rated).filter { it.state == SendState.FAILED }.forEach { add(Say.Failed(it)) }
        if (!ringing && ring != null && now - ring.t < MISSED_MS && (ack == null || ack.time < ring.t)) add(Say.Missed(ring.id, ring.cook, ring.t))
        perms.firstOrNull()?.let { add(Say.Perm(it, perms.size)) }
        ask?.let { add(Say.Question(it)) }
        rate?.let { add(Say.Rate(it)) }
        if (ack != null && ack.state != SendState.FAILED && (ring == null || ack.time >= ring.t)) add(Say.Replied(ack))
        add(Say.Waiting)
    }
    // Tocar un pendiente de "También" lo trae al globo.
    var pick by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = says.firstOrNull { it.key == pick && !ringing } ?: says.first()
    val others = says.filter { it.actionable && it.key != shown.key }

    val bob = rememberBob()
    Column(
        Modifier.fillMaxSize().background(Pal.Night).verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeHeader(prefs, tr("HAMBRIENTO", "HUNGRY"), Pal.Teal, Pal.Lavender, onEdit)

        HungryBlob(
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).width(180.dp)
                .graphicsLayer { translationY = bob }
                .semantics { contentDescription = tr("Personaje con hambre", "Hungry character") }
        )

        Bubble {
            AnimatedContent(
                shown,
                transitionSpec = { fadeIn(tween(220, easing = EaseOut)).togetherWith(fadeOut(tween(120, easing = EaseOut))) },
                contentKey = { it.key },
                label = "say"
            ) { say ->
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (say) {
                        is Say.Ringing -> {
                            Title(tr("¡La comida está lista!", "Dinner's ready!"), live = true)
                            Body(tr("${say.cook} te llama a la mesa.", "${say.cook} is calling you to the table."))
                            Replies { haptic(true); AlarmController.confirm(ctx, it) }
                        }
                        is Say.Missed -> {
                            Title(tr("Te llamaron a comer", "You were called to eat"))
                            Body(tr("${say.cook} avisó a las ${hhmm(say.t)} y no respondiste. Dile si vas.", "${say.cook} called at ${hhmm(say.t)} and you didn't answer. Let them know."))
                            Replies { haptic(true); Calls.answer(ctx, say.id, it) }
                        }
                        is Say.Failed -> {
                            Title(tr("No se pudo enviar", "Couldn't send"), color = BubbleError, live = true)
                            Body(failedText(say.m))
                            Primary(tr("Reintentar", "Try again")) { Mine.retry(ctx, say.m) }
                            Quiet(tr("Descartar", "Dismiss")) { Mine.clear(prefs, say.m.kind); AppEvents.bump() }
                        }
                        is Say.Perm -> {
                            Title(tr("Así no te va a sonar", "It won't ring like this"))
                            Body("${say.item.title}: ${say.item.desc.replaceFirstChar { it.lowercase() }}")
                            Primary(tr("Activar", "Turn on")) { runCatching { say.item.action() } }
                            if (say.n > 1) Body(tr("Faltan ${say.n} permisos. Te los pido de a uno.", "${say.n} permissions missing. One at a time."), muted = true)
                        }
                        is Say.Question -> {
                            Title(tr("¿Comes hoy?", "Eating today?"))
                            Body(tr("${say.a.cookName} quiere saber cuántos platos poner.", "${say.a.cookName} wants to know how many plates to set."))
                            EatButtons { e -> haptic(false); pick = null; Today.answer(ctx, e) }
                        }
                        is Say.Rate -> RateBody(say.p, onSkip = { pick = null; Calls.skipRating(ctx) }) { s, c -> pick = null; Calls.rate(ctx, say.p, s, c) }
                        is Say.Replied -> {
                            Title(tr("Le dijiste “${Reply.of(say.m.code).button}” a ${say.m.cookName}", "You told ${say.m.cookName} “${Reply.of(say.m.code).button}”"))
                            Body(
                                if (say.m.state == SendState.SENDING) tr("Enviando…", "Sending…") else tr("Enviado a las ${hhmm(say.m.time)}.", "Sent at ${hhmm(say.m.time)}."),
                                muted = true, live = true
                            )
                            eat?.let { EatLine(it) }
                        }
                        Say.Waiting -> {
                            Title(tr("Esperando la comida…", "Waiting for dinner…"))
                            Body(tr("Te va a sonar aunque estés en silencio.", "It will ring even on silent."), muted = true)
                            eat?.let { EatLine(it) }
                        }
                    }
                }
            }
        }

        if (others.isNotEmpty()) Column(Modifier.padding(horizontal = 4.dp)) {
            Text(tr("También", "Also"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(start = 10.dp).semantics { heading() })
            others.forEach { s -> Pending(pendingText(s)) { pick = s.key } }
        }

        MenuLine(prefs, tick)
        ScoresCard(scores)
    }
}

// ---------- Globo ----------

@Composable
private fun Bubble(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(28.dp, 14.dp)) {
            val p = Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height + 1); lineTo(0f, size.height + 1); close() }
            drawPath(p, BubbleBg)
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(BubbleBg).padding(22.dp),
            content = content
        )
    }
}

@Composable
private fun Title(text: String, color: Color = BubbleText, live: Boolean = false) = Text(
    text, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, color = color,
    modifier = Modifier.semantics { heading(); if (live) liveRegion = LiveRegionMode.Polite }
)

@Composable
private fun Body(text: String, muted: Boolean = false, live: Boolean = false) = Text(
    text, color = if (muted) BubbleMuted else BubbleText, fontSize = 17.sp, lineHeight = 23.sp,
    fontWeight = if (muted) FontWeight.SemiBold else FontWeight.Medium,
    modifier = if (live) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
)

@Composable
private fun Primary(text: String, modifier: Modifier = Modifier.fillMaxWidth(), height: Int = 60, enabled: Boolean = true, onClick: () -> Unit) =
    PillButton(text, SolidColor(Pal.Peach), Pal.Dark, modifier, height = height.dp, fontSize = 20.sp, enabled = enabled, onClick = onClick)

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) =
    PillButton(text, SolidColor(BubbleQuiet), Pal.Dark, modifier.heightIn(min = 52.dp), height = 52.dp, fontSize = 17.sp, onClick = onClick)

/** "¡Voy!" grande y, debajo, "5 min", "Guárdame" y "No como". */
@Composable
private fun Replies(onReply: (Reply) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Primary(Reply.GO.button, height = 72) { onReply(Reply.GO) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Reply.FIVE, Reply.SAVE, Reply.NO).forEach { r -> Quiet(r.button, Modifier.weight(1f)) { onReply(r) } }
        }
    }
}

@Composable
private fun EatButtons(onEat: (Eat) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Primary(tr("Sí", "Yes"), Modifier.weight(1f), height = 56) { onEat(Eat.YES) }
        Quiet(tr("Tarde", "Late"), Modifier.weight(1f)) { onEat(Eat.LATE) }
        Quiet(tr("No", "No"), Modifier.weight(1f)) { onEat(Eat.NO) }
    }
}

/** "Le dijiste a Mamá que llegas tarde" con "Cambiar". */
@Composable
private fun EatLine(m: Mine) {
    val ctx = LocalContext.current
    val what = when (Eat.of(m.code)) {
        Eat.YES -> tr("que comes", "you're eating")
        Eat.LATE -> tr("que llegas tarde", "you'll be late")
        Eat.NO -> tr("que hoy no comes", "you're not eating")
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BubbleQuiet).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(tr("Le dijiste a ${m.cookName} $what.", "You told ${m.cookName} $what."), color = BubbleText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
        Box(
            Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = SemRole.Button) { Today.reopen(ctx, m) }.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) { Text(tr("Cambiar", "Change"), color = BubbleText, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
    }
}

private fun starLabel(n: Int) = listOf(tr("Toca una estrella", "Tap a star"), tr("Mala", "Bad"), tr("Regular", "Okay"), tr("Buena", "Good"), tr("Muy rica", "Delicious"), tr("¡Espectacular!", "Amazing!"))[n]

@Composable
private fun ColumnScope.RateBody(p: PendingRate, onSkip: () -> Unit, onSend: (Int, String) -> Unit) {
    val haptic = rememberHaptic()
    var stars by rememberSaveable(p.callId) { mutableIntStateOf(0) }
    var comment by rememberSaveable(p.callId) { mutableStateOf("") }
    Title(tr("¿Cómo estuvo la comida de ${p.cookName}?", "How was ${p.cookName}'s cooking?"))
    Row(
        Modifier.fillMaxWidth().semantics { stateDescription = starLabel(stars) },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        for (i in 1..5) {
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier.size(52.dp).pressScale(press, .85f)
                    .clickable(press, null, role = SemRole.Button) { haptic(i == 5); stars = i }
                    .semantics { contentDescription = tr("$i de 5", "$i of 5") },
                contentAlignment = Alignment.Center
            ) { StarIcon(i <= stars, 44.dp, empty = BubbleText.copy(alpha = .35f)) }
        }
    }
    Text(starLabel(stars), color = if (stars == 0) BubbleMuted else BubbleText, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    if (stars > 0) {
        OutlinedTextField(
            value = comment, onValueChange = { comment = it.take(140) },
            placeholder = { Text(tr("Un comentario (opcional)", "A comment (optional)")) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BubbleText, unfocusedBorderColor = BubbleMuted.copy(alpha = .5f),
                focusedTextColor = BubbleText, unfocusedTextColor = BubbleText, cursorColor = BubbleText,
                unfocusedPlaceholderColor = BubbleMuted, focusedPlaceholderColor = BubbleMuted,
            ),
            shape = RoundedCornerShape(18.dp), maxLines = 3, modifier = Modifier.fillMaxWidth()
        )
        Primary(tr("Enviar", "Send")) { haptic(true); onSend(stars, comment) }
    }
    Box(
        Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp).clip(CircleShape).clickable(role = SemRole.Button, onClick = onSkip).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(tr("Ahora no", "Not now"), color = BubbleMuted, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

private fun failedText(m: Mine) = when (m.kind) {
    Mine.ACK -> tr("Tu “${Reply.of(m.code).button}” no le llegó a ${m.cookName}. Revisa tu conexión.", "Your “${Reply.of(m.code).button}” didn't reach ${m.cookName}. Check your connection.")
    Mine.EAT -> tr("Tu respuesta a “¿Comes hoy?” no le llegó a ${m.cookName}. Revisa tu conexión.", "Your answer to “Eating today?” didn't reach ${m.cookName}. Check your connection.")
    else -> tr("Tus estrellas para ${m.cookName} no salieron. Revisa tu conexión.", "Your stars for ${m.cookName} weren't sent. Check your connection.")
}

private fun pendingText(s: Say) = when (s) {
    is Say.Failed -> tr("Reintentar un envío", "Retry a message")
    is Say.Missed -> tr("Responderle a ${s.cook}", "Answer ${s.cook}")
    is Say.Perm -> if (s.n == 1) tr("Activar 1 permiso", "Turn on 1 permission") else tr("Activar ${s.n} permisos", "Turn on ${s.n} permissions")
    is Say.Question -> tr("Decir si comes hoy", "Say if you're eating")
    is Say.Rate -> tr("Dar estrellas a ${s.p.cookName}", "Rate ${s.p.cookName}'s cooking")
    else -> ""
}

@Composable
private fun Pending(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = SemRole.Button, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Pal.Peach))
        Text(text, color = Pal.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Canvas(Modifier.size(10.dp, 16.dp)) {
            val w = 2.4.dp.toPx()
            drawLine(Pal.Muted, androidx.compose.ui.geometry.Offset(w, w), androidx.compose.ui.geometry.Offset(size.width - w, size.height / 2), w, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(Pal.Muted, androidx.compose.ui.geometry.Offset(size.width - w, size.height / 2), androidx.compose.ui.geometry.Offset(w, size.height - w), w, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

// ---------- Menú en una línea ----------

@Composable
private fun MenuLine(prefs: Prefs, tick: Long) {
    val ctx = LocalContext.current
    val m = remember(tick) { Today.menu(prefs) } ?: return
    val photo = remember(tick, m.time) {
        if (m.hasPhoto) BitmapFactory.decodeFile(Today.menuPhoto(ctx).absolutePath)?.asImageBitmap() else null
    }
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Pal.Surface)
            .then(if (photo != null) Modifier.clickable(role = SemRole.Button, onClickLabel = tr("Ver foto", "See photo")) { open = !open } else Modifier)
    ) {
        if (open && photo != null) Image(photo, tr("Foto del menú", "Menu photo"), Modifier.fillMaxWidth().height(200.dp), contentScale = ContentScale.Crop)
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Pal.Surface2), contentAlignment = Alignment.Center) {
                Text(m.emoji, fontSize = 28.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(m.text.ifBlank { tr("Sorpresa", "Surprise") }, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 25.sp, color = Pal.Ink)
                Text(tr("Hoy cocina ${m.from}", "${m.from} is cooking today"), color = Pal.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            if (photo != null) Text(if (open) tr("Ocultar", "Hide") else tr("Foto", "Photo"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}
