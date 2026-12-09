package com.casa.alacomida

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.DarkCard
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Mood
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.enter
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import java.io.File

internal fun Eat.label() = when (this) { Eat.YES -> tr("Come", "Eating"); Eat.LATE -> tr("Llega tarde", "Running late"); Eat.NO -> tr("No come", "Not eating") }
internal fun Eat.colors(): Pair<Color, Color> = when (this) {
    Eat.YES -> Color(0xFF1F3B33) to Pal.Mint
    Eat.LATE -> Color(0xFF3D3420) to Pal.Butter
    Eat.NO -> Color(0xFF45203A) to Color(0xFFFF9EB0)
}

// ---------- Cocinero ----------

/** tr("¿Quién come hoy?", "Who's eating today?") y tr("Menú del día", "Today's menu"). */
@Composable
internal fun CookTodayButtons(prefs: Prefs, tick: Long) {
    val ctx = LocalContext.current
    val asked = remember(tick) { Today.myAsk(prefs) != null }
    var asking by remember { mutableStateOf(false) }
    var editMenu by remember { mutableStateOf(false) }
    val flat = Brush.linearGradient(listOf(Color.White.copy(alpha = .12f), Color.White.copy(alpha = .08f)))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(
            when { asking -> tr("Preguntando…", "Asking…"); asked -> tr("Preguntar de nuevo", "Ask again"); else -> tr("¿Quién come hoy?", "Who's eating today?") },
            flat, Pal.Lavender, Modifier.weight(1f), height = 52.dp, fontSize = 15.sp, enabled = !asking
        ) { asking = true; Today.ask(ctx) { asking = false } }
        PillButton(tr("Menú del día", "Today's menu"), flat, Pal.Peach, Modifier.weight(1f), height = 52.dp, fontSize = 15.sp) { editMenu = true }
    }
    if (editMenu) MenuEditor { editMenu = false }
}

/** Resumen de tr("¿Quién come hoy?", "Who's eating today?") para el cocinero. */
@Composable
internal fun EatSummary(prefs: Prefs, tick: Long) {
    if (remember(tick) { Today.myAsk(prefs) } == null) return
    val answers = remember(tick) { Today.eatAnswers(prefs) }
    DarkCard(Modifier.enter(0)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Hoy comen", "Eating today"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Pal.Ink, modifier = Modifier.weight(1f))
            val plates = answers.count { it.eat != Eat.NO } + 1
            Chip(if (Lang.isEn) "$plates ${if (plates == 1) "plate" else "plates"} (with you)" else "$plates ${if (plates == 1) "plato" else "platos"} (contigo)", Color(0xFF3D2436), Pal.Peach)
        }
        if (answers.isEmpty()) Text(tr("Esperando respuestas…", "Waiting for answers…"), color = Pal.Muted, fontSize = 14.sp)
        answers.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.name, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                val (bg, fg) = a.eat.colors()
                Chip(a.eat.label(), bg, fg, dot = fg)
            }
        }
    }
}

private val emojiPicker = Today.EMOJIS

/** Elegir emoji, escribir qué hay y (opcional) sumar una foto. */
@Composable
internal fun MenuEditor(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    val current = remember { Today.menu(Prefs(ctx)) }
    var emoji by remember { mutableStateOf(current?.emoji ?: emojiPicker.first()) }
    var text by remember { mutableStateOf(current?.text ?: "") }
    var photo by remember { mutableStateOf<File?>(null) }
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) photo = Today.shrinkPhoto(ctx, uri)
    }
    val thumb = remember(photo) { photo?.let { BitmapFactory.decodeFile(it.absolutePath)?.asImageBitmap() } }

    Dialog(onDismissRequest = { if (!sending) { photo?.delete(); onClose() } }) {
        Column(
            Modifier.enter(0, bounce = true).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Pal.Surface).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(tr("Menú del día", "Today's menu"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Ink)
            emojiPicker.chunked(8).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { e ->
                        val press = remember { MutableInteractionSource() }
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).pressScale(press, .85f).clip(CircleShape)
                                .background(if (e == emoji) Pal.Peach.copy(alpha = .45f) else Color.Transparent)
                                .clickable(press, LocalIndication.current, role = SemRole.RadioButton) { haptic(false); emoji = e },
                            contentAlignment = Alignment.Center
                        ) { Text(e, fontSize = 22.sp) }
                    }
                }
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it.take(80) },
                placeholder = { Text(tr("¿Qué hay? Ej: fideos con salsa", "What's cooking? e.g. pasta with sauce")) }, singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Pal.Peach, unfocusedBorderColor = Pal.Surface2,
                    focusedTextColor = Pal.Ink, unfocusedTextColor = Pal.Ink, cursorColor = Pal.Peach,
                    unfocusedPlaceholderColor = Pal.Muted, focusedPlaceholderColor = Pal.Muted,
                ),
                shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
            )
            if (thumb != null) {
                Box {
                    Image(thumb, null, Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = .5f))
                            .clickable(role = SemRole.Button) { photo?.delete(); photo = null },
                        contentAlignment = Alignment.Center
                    ) { Text("✕", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            } else {
                PillButton(
                    tr("Agregar foto", "Add photo"), Brush.linearGradient(listOf(Pal.Surface2, Pal.Surface2)), Pal.Ink,
                    Modifier.fillMaxWidth(), height = 50.dp, fontSize = 16.sp
                ) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }
            if (failed) Chip(tr("No se pudo publicar. ¿Hay internet?", "Couldn't post. Are you online?"), Color(0xFF45203A), Color(0xFFFFD9E2))
            PillButton(
                if (sending) tr("Publicando…", "Posting…") else tr("Publicar $emoji", "Post $emoji"), Brush.linearGradient(listOf(Pal.Peach, Pal.Pink)), Pal.Dark,
                Modifier.fillMaxWidth(), height = 56.dp, enabled = !sending
            ) {
                sending = true; failed = false
                Today.publishMenu(ctx, emoji, text, photo) { ok ->
                    sending = false
                    if (ok) { haptic(true); onClose() } else failed = true
                }
            }
        }
    }
}

// ---------- Comensal ----------

@Composable
internal fun AskCard(a: Ask) {
    val ctx = LocalContext.current
    Column(
        Modifier.enter(0, bounce = true).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2E3B5A), Color(0xFF232840)))).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(tr("¿Comes hoy?", "Eating today?"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.Ink)
        Text(tr("${a.cookName} quiere saber cuántos platos poner.", "${a.cookName} wants to know how many plates to set."), color = Pal.Muted, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Eat.YES to tr("Sí", "Yes"), Eat.LATE to tr("Tarde", "Late"), Eat.NO to tr("No", "No")).forEach { (e, label) ->
                val (_, fg) = e.colors()
                PillButton(
                    label, Brush.linearGradient(listOf(Color.White.copy(alpha = .14f), Color.White.copy(alpha = .10f))), fg,
                    Modifier.weight(1f), height = 52.dp, fontSize = 17.sp
                ) { Today.answer(ctx, e) }
            }
        }
    }
}

/** "Hoy hay…" con foto (si hay). Lo ven todos. */
@Composable
internal fun MenuCard(prefs: Prefs, tick: Long) {
    val ctx = LocalContext.current
    val m = remember(tick) { Today.menu(prefs) } ?: return
    val photo = remember(tick, m.time) {
        if (m.hasPhoto) BitmapFactory.decodeFile(Today.menuPhoto(ctx).absolutePath)?.asImageBitmap() else null
    }
    Column(
        Modifier.enter(0).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)))
    ) {
        photo?.let { Image(it, null, Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Crop) }
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = .7f)), contentAlignment = Alignment.Center) {
                Text(m.emoji, fontSize = 30.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(tr("HOY HAY", "TODAY"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.sp, color = Pal.Dark.copy(alpha = .7f))
                Text(m.text.ifBlank { tr("Sorpresa", "Surprise") }, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.Dark, lineHeight = 26.sp)
                Text(tr("Menú de ${m.from}", "Menu by ${m.from}"), color = Pal.Dark.copy(alpha = .7f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
