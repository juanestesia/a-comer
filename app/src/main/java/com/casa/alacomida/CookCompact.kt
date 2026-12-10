package com.casa.alacomida

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.casa.alacomida.ui.ConfettiBurst
import com.casa.alacomida.ui.enter
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.Dp
import com.casa.alacomida.ui.EaseInOut
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.rememberReduceMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.FaceAvatar
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Glow
import com.casa.alacomida.ui.Mood
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PotCharacter
import com.casa.alacomida.ui.glows
import com.casa.alacomida.ui.rememberBob
import com.casa.alacomida.ui.rememberPulse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla del chef y sus piezas.
 */

private data class Person(val name: String, val eat: Eat?, val reply: Reply?, val called: Boolean) {
    val skip get() = eat == Eat.NO
}

/**
 * Pantalla del chef, compacta: todo cabe sin deslizar.
 * Solo la lista de respuestas se desliza si crece.
 */
@Composable
internal fun CookHome(prefs: Prefs, tick: Long, resumeTick: Int, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    val reduce = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    var justSent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(justSent) { if (justSent) { delay(2600); justSent = false } }

    val members = remember(tick) { prefs.members.map { it.name } } // todos, también los otros chefs
    val answerList = remember(tick, sending) { prefs.answers }
    val answers = answerList.associate { it.name to it.reply }
    val eats = remember(tick) { Today.eatAnswers(prefs).associate { it.name to it.eat } }
    val asked = remember(tick) { Today.myAsk(prefs) != null }
    val lastCall = remember(tick, sending) { prefs.lastCallTime }
    val lastSoon = remember(tick) { prefs.lastSoonTime }
    val menu = remember(tick) { Today.menu(prefs) }
    val score = remember(tick) { prefs.scoreOf(prefs.deviceId) }
    val others = remember(tick) { prefs.cookScores().filter { it.cookId != prefs.deviceId } }
    val perms = key(resumeTick, tick) { rememberPermItems() }
    val people = (members + answers.keys + eats.keys).distinct().map { Person(it, eats[it], answers[it], lastCall > 0) }
    val eating = people.count { !it.skip }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastCall) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    val late = lastCall > 0 && now - lastCall > Calls.NO_ANSWER_MS

    // Nueva confirmación → confites + vibración
    val coming = answerList.count { it.reply != Reply.NO }
    var burst by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(coming) }
    LaunchedEffect(coming) { if (coming > seen) { burst++; haptic(true) }; seen = coming }

    // Grito
    val recorder = remember { VoiceRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    val recProgress = remember { Animatable(0f) }
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.discard() } }

    val lid = remember { Animatable(0f) }
    fun send() {
        haptic(true)
        if (!reduce) scope.launch { lid.snapTo(0f); lid.animateTo(1f, tween(170, easing = EaseOut)); lid.animateTo(0f, spring(.3f, 420f)) }
        sending = true; justSent = false; error = null
        val audio = recorder.file.takeIf { recorder.hasAudio }
        Calls.call(ctx, audio) { ok, audioOk ->
            sending = false
            justSent = ok
            error = when {
                !ok -> tr("No se pudo enviar. ¿Hay internet?", "Couldn't send. Are you online?")
                !audioOk -> tr("Salió el aviso, pero sin tu grito.", "Sent, but without your shout.")
                else -> null
            }
        }
    }
    fun stopRec() {
        if (!recording) return
        recording = false
        recorder.stop()
        scope.launch { recProgress.snapTo(0f) }
        if (recorder.hasAudio) send()
    }
    fun startRec() {
        if (recorder.start { scope.launch { stopRec() } }) {
            recording = true
            haptic(true)
            scope.launch { recProgress.snapTo(0f); recProgress.animateTo(1f, tween(VoiceRecorder.MAX_MS, easing = LinearEasing)) }
        }
    }
    fun cancelRec() {
        if (!recording) return
        Analytics.tap("cancelar_grito")
        recording = false
        recorder.discard()
        scope.launch { recProgress.snapTo(0f) }
        haptic(false)
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) startRec() }
    BackHandler(recording) { cancelRec() }

    var soonSending by remember { mutableStateOf(false) }
    var soonFailed by remember { mutableStateOf(false) }
    val soonRecent = lastSoon > 0 && now - lastSoon < 10 * 60_000
    var asking by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showStars by remember { mutableStateOf(false) }
    var showPerms by remember { mutableStateOf(false) }
    var showWidget by remember { mutableStateOf(false) }

    // Si hoy cocina otro: este chef también recibe el llamado, la pregunta y las estrellas.
    val ringing = remember(tick) { AlarmController.currentCallId }
    val pendingAsk = remember(tick) { Today.pendingAsk(prefs) }
    val rate = remember(tick, now) { prefs.pendingRate?.takeIf { now >= it.dueAt && now - it.dueAt < 12 * 3600_000L } }
    var dismissed by remember { mutableStateOf(setOf<String>()) }
    fun hidden(key: String) = key in dismissed
    when {
        ringing != null && !hidden("c$ringing") -> SheetDialog({ dismissed = dismissed + "c$ringing" }) {
            Text(tr("¡La comida está lista!", "Dinner's ready!"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Ink)
            Text(tr("${AlarmController.currentFrom} te está llamando", "${AlarmController.currentFrom} is calling you"), color = Pal.Muted, fontSize = 15.sp)
            ReplyButtons { haptic(true); AlarmController.confirm(ctx, it) }
        }
        pendingAsk != null && !hidden("a" + pendingAsk.id) -> SheetDialog({ dismissed = dismissed + ("a" + pendingAsk.id) }) { key(pendingAsk.id) { AskCard(pendingAsk) } }
        rate != null && !hidden("r" + rate.callId) -> SheetDialog({ dismissed = dismissed + ("r" + rate.callId) }) {
            key(rate.callId) { RateCard(rate, onSend = { s, c -> Calls.rate(ctx, rate, s, c) }, onSkip = { Calls.skipRating(ctx) }) }
        }
    }

    if (showMenu) MenuEditor { showMenu = false }
    if (showStars) SheetDialog({ showStars = false }) {
        MyScoreCard(score, tick)
        ScoresCard(others, tr("Otros cocineros", "Other cooks"))
    }
    if (showPerms) SheetDialog({ showPerms = false }) { PermissionsCard(perms) }
    if (showWidget) SheetDialog({ showWidget = false }) {
        Text(tr("Widget en la pantalla de inicio", "Home screen widget"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.Ink)
        Text(
            tr("Mantén presionada la pantalla de inicio → Widgets → ¡A comer!. Así avisas sin abrir la app.", "Long-press your home screen → Widgets → ¡A comer!. Call everyone without opening the app."),
            color = Pal.Muted, fontSize = 15.sp, lineHeight = 20.sp
        )
    }
    LaunchedEffect(perms.isEmpty()) { if (perms.isEmpty()) showPerms = false }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().background(Pal.Night)
            .glows(Glow(Pal.Coral, .95f, .0f, .7f, .35f), Glow(Pal.Pink, 0f, .35f, .6f, .22f))
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HomeHeader(prefs, tr("CHEF", "CHEF"), Pal.Butter, Pal.Peach, onEdit, onWidget = { Analytics.tap("widget"); showWidget = true }) {
            HeaderPill("★ " + (score?.let { fmtAvg(it.avg) } ?: "–"), Color.White.copy(alpha = .12f), Pal.Butter) { Analytics.tap("estrellas"); showStars = true }
            if (perms.isNotEmpty()) HeaderPill("! ${perms.size}", Color(0xFF4A1E2A), Color(0xFFFF8A8A)) { Analytics.tap("permisos"); showPerms = true }
        }

        // Olla
        PotHero(
            lastCall, lid.value, enabled = !sending && !recording,
            title = when { sending -> tr("Avisando…", "Calling…"); justSent -> tr("¡Avisado!", "Called!"); else -> tr("¡Está lista\nla comida!", "Dinner's\nready!") },
            subtitle = error, onClick = { Analytics.tap("olla"); send() }
        )

        // Acciones
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTile(
                "🎙", if (recording) tr("Grabando…", "Recording…") else tr("Grita\ny avisa", "Shout\n& call"),
                Color(0xFFFFB3A7), Pal.Coral, Color(0xFFB8505A), 0, Modifier.weight(1f),
                progress = if (recording) recProgress.value else null, enabled = !sending
            ) {
                Analytics.tap("grito")
                when {
                    recording -> stopRec()
                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> startRec()
                    else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            ActionTile(
                if (soonRecent && !soonFailed) "✓" else "⏰",
                when { soonSending -> tr("Avisando…", "Sending…"); soonFailed -> tr("Reintentar", "Try again"); soonRecent -> tr("Avisado\n10 min", "Sent\n10 min"); else -> tr("Falta\n10 min", "10 min\nto go") },
                Color(0xFFFFF0B8), Pal.Butter, Color(0xFFC79A3A), 1, Modifier.weight(1f), enabled = !soonSending
            ) { Analytics.tap("falta_10"); haptic(false); soonSending = true; soonFailed = false; Calls.soon(ctx) { ok -> soonSending = false; soonFailed = !ok } }
            ActionTile(
                "🙋", if (asking) tr("Preguntando…", "Asking…") else tr("¿Quién\ncome hoy?", "Who's\neating?"),
                Color(0xFFE3D6FF), Pal.Lavender, Color(0xFF7D64C2), 2, Modifier.weight(1f), enabled = !asking
            ) { Analytics.tap("quien_come"); haptic(false); asking = true; Today.ask(ctx) { asking = false } }
            ActionTile(
                "🍽", tr("Menú\ndel día", "Today's\nmenu"),
                Color(0xFFFFD9BF), Pal.Peach, Color(0xFFC07450), 3, Modifier.weight(1f)
            ) { Analytics.tap("menu_del_dia"); haptic(false); showMenu = true }
        }

        // Menú en una línea
        menu?.let { m -> MenuStrip(m) }

        // Respuestas: lo único que se desliza
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Column(
                Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(Pal.Surface).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Respuestas", "Answers"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.Ink, modifier = Modifier.weight(1f))
                    if (people.isNotEmpty()) Chip(tr("Comen $eating de ${people.size}", "$eating of ${people.size} eating"), Color(0xFF3D2436), Pal.Peach)
                    if (lastCall > 0) Chip(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastCall)), Color.White.copy(alpha = .08f), Pal.Muted)
                }
                if (people.isEmpty()) Text(tr("Invita a tu casa para ver quién viene.", "Invite your house to see who's coming."), color = Pal.Muted, fontSize = 14.sp)
                else Text(tr("Toca el estado para cambiarlo. A los que no vienen no les llega el aviso.", "Tap a status to change it. People not coming won't get the call."), color = Pal.Muted, fontSize = 12.sp, lineHeight = 15.sp)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(people, key = { _, p -> p.name }) { i, p -> PersonLine(p, i, late, asked) { Analytics.tap("estado_persona"); haptic(false); Today.toggle(prefs, p.name) } }
                }
            }
            ConfettiBurst(burst, Modifier.matchParentSize(), count = 10, reach = .9f)
        }
    }
    RecordingOverlay(recording, recProgress.value, onCancel = { cancelRec() })
    }
}

/**
 * Mientras se graba: el fondo se oscurece y aparece una tarjeta grande con el micrófono latiendo,
 * y la cuenta regresiva. A los 5 s se envía solo. Solo se puede cancelar; tocar fuera no hace nada.
 */
@Composable
internal fun RecordingOverlay(visible: Boolean, progress: Float, onCancel: () -> Unit) {
    val reduce = rememberReduceMotion()
    AnimatedVisibility(visible, enter = fadeIn(tween(200, easing = EaseOut)), exit = fadeOut(tween(150, easing = EaseOut))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .72f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { },
            contentAlignment = Alignment.Center
        ) {
            val pop = remember { Animatable(if (reduce) 1f else .88f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, spring(.55f, 500f)) }
            val loop = rememberInfiniteTransition(label = "rec")
            val ring by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = EaseOut)), label = "ring")
            val beat by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(550, easing = EaseInOut), RepeatMode.Reverse), label = "beat")
            val left = kotlin.math.ceil(VoiceRecorder.MAX_MS / 1000f * (1f - progress)).toInt().coerceIn(1, VoiceRecorder.MAX_MS / 1000)

            Column(
                Modifier.padding(28.dp).fillMaxWidth().graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .clip(RoundedCornerShape(34.dp)).background(Pal.Surface).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(Modifier.size(170.dp), contentAlignment = Alignment.Center) {
                    // Ondas de sonido que salen del micrófono
                    if (!reduce) Canvas(Modifier.matchParentSize()) {
                        val r = size.minDimension / 2 * (.55f + .45f * ring)
                        drawCircle(Pal.Coral.copy(alpha = .5f * (1f - ring)), r, style = Stroke(5.dp.toPx() * (1f - ring) + 1f))
                    }
                    // Anillo de tiempo
                    Canvas(Modifier.size(132.dp)) {
                        val w = 7.dp.toPx()
                        drawArc(Color.White.copy(alpha = .1f), 0f, 360f, false, style = Stroke(w))
                        drawArc(Pal.Coral, -90f, 360f * progress, false, style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Box(
                        Modifier.size(100.dp).graphicsLayer { val k = 1f + (if (reduce) 0f else .06f * beat); scaleX = k; scaleY = k }
                            .clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFFF8A8A), Pal.Coral))),
                        contentAlignment = Alignment.Center
                    ) { Text("🎙", fontSize = 44.sp) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).graphicsLayer { alpha = .4f + .6f * beat }.clip(CircleShape).background(Color(0xFFFF5A5A)))
                    Text(tr("Grabando…", "Recording…"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Pal.Ink)
                }
                Text(
                    tr("¡Grita! Se envía solo en $left s", "Shout! Sends by itself in $left s"),
                    color = Pal.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                )
                Text(
                    tr("Cancelar", "Cancel"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button, onClick = onCancel)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun HeaderPill(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Text(
        text, color = fg, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
        modifier = Modifier.pressScale(press, .92f).clip(CircleShape).background(bg)
            .clickable(press, LocalIndication.current, role = SemRole.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/**
 * Encabezado igual para chef y hambriento: quién eres arriba y, debajo, "Invitar" y "Cambiar".
 * El chef suma sus estrellas, los permisos que falten y el widget.
 */
@Composable
internal fun HomeHeader(
    prefs: Prefs, tag: String, tagColor: Color, avatarColor: Color, onEdit: () -> Unit,
    onWidget: (() -> Unit)? = null, extras: @Composable () -> Unit = {},
) {
    val connected by AppEvents.connected.collectAsState()
    var showQr by remember { mutableStateOf(false) }
    if (showQr) InviteDialog(prefs.houseCode, prefs.server) { showQr = false }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val status = if (connected) tr("Conectado", "Connected") else tr("Conectando…", "Connecting…")
            Box(Modifier.semantics { contentDescription = status }) {
                FaceAvatar(avatarColor, Mood.HAPPY, 36.dp)
                Box(Modifier.align(Alignment.BottomEnd).size(11.dp).clip(CircleShape).background(Pal.Night).padding(2.dp)
                    .clip(CircleShape).background(if (connected) Pal.Mint else Pal.Butter))
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    prefs.name, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = Pal.Ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                Chip(tag, tagColor, Pal.Dark, spaced = true)
            }
            extras()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HeaderButton("📲", tr("Invitar", "Invite"), Pal.Butter, Color(0xFFC79A3A), Modifier.weight(1f)) { Analytics.tap("invitar"); showQr = true }
            HeaderButton("✏️", tr("Cambiar", "Change"), Pal.Lavender, Color(0xFF7D64C2), Modifier.weight(1f)) { Analytics.tap("cambiar"); onEdit() }
            onWidget?.let { HeaderButton("🧩", "Widget", Pal.Peach, Color(0xFFC07450), Modifier.weight(1f), it) }
        }
    }
}

@Composable
private fun HeaderButton(icon: String, label: String, face: Color, lip: Color, modifier: Modifier, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Raised(SolidColor(face), lip, RoundedCornerShape(18.dp), modifier.height(48.dp), depth = 4.dp, onClick = { haptic(false); onClick() }) {
        Text("$icon  $label", color = Pal.Dark, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
    }
}

/** Ventana simple para estrellas, permisos o ayuda. */
@Composable
private fun SheetDialog(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onDismissRequest = onClose) {
    Column(
        Modifier.enter(0, bounce = true).fillMaxWidth().heightIn(max = 620.dp).clip(RoundedCornerShape(32.dp)).background(Pal.Night)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        content()
        Text(
            tr("Cerrar", "Close"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable(role = SemRole.Button, onClick = onClose)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun MenuStrip(m: Menu) {
    val ctx = LocalContext.current
    val thumb = remember(m.time, m.hasPhoto) {
        if (m.hasPhoto) BitmapFactory.decodeFile(Today.menuPhoto(ctx).absolutePath)?.asImageBitmap() else null
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = .7f)), contentAlignment = Alignment.Center) { Text(m.emoji, fontSize = 20.sp) }
        Column(Modifier.weight(1f)) {
            Text(tr("HOY HAY", "TODAY"), fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, color = Pal.Dark.copy(alpha = .65f))
            Text(m.text.ifBlank { tr("Sorpresa", "Surprise") }, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.Dark, maxLines = 1)
        }
        thumb?.let { Image(it, null, Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
    }
}

/** Botón con "labio" de color debajo: se ve en relieve y se hunde al apretar. */
@Composable
internal fun Raised(
    face: Brush, lip: Color, shape: Shape, modifier: Modifier = Modifier, depth: Dp = 5.dp,
    label: String? = null, enabled: Boolean = true, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, if (pressed) tween(60) else spring(.45f, 700f), label = "sink")
    Box(modifier.padding(bottom = depth)) {
        Box(Modifier.matchParentSize().graphicsLayer { translationY = depth.toPx() }.clip(shape).background(lip))
        Box(
            Modifier.matchParentSize().graphicsLayer { translationY = depth.toPx() * sink }.clip(shape).background(face)
                .clickable(press, LocalIndication.current, enabled = enabled, role = SemRole.Button, onClickLabel = label, onClick = onClick)
                .semantics { if (label != null) contentDescription = label },
            contentAlignment = Alignment.Center, content = content
        )
    }
}

/**
 * Olla con invitación a tocar. Un solo ciclo de 2,4 s coordina todo:
 * el dedito aprieta (rápido, ease-out), la olla cede un poco y el halo "late" en ese mismo instante.
 * Mientras envía o graba, el dedito se esconde y el halo solo respira.
 */
@Composable
private fun PotHero(lastCall: Long, lid: Float, enabled: Boolean, title: String, subtitle: String?, onClick: () -> Unit) {
    val reduce = rememberReduceMotion()
    val invite = enabled   // siempre invita a tocar, salvo mientras envía o graba
    val bob = rememberBob(6f)
    val loop = rememberInfiniteTransition(label = "invite")
    // 0 = reposo, 1 = dedo abajo. Baja en 140 ms, sostiene 80 ms, suelta en 280 ms.
    val press by loop.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 2400
        0f at 0; 0f at 1200; 1f at 1340 using EaseOut; 1f at 1420; 0f at 1700 using EaseInOut; 0f at 2400
    }), label = "press")
    // Latido del halo: sube junto con el toque y se apaga despacio.
    val beat by loop.animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 2400
        0f at 0; 0f at 1300; 1f at 1420 using EaseOut; 0f at 2300 using EaseInOut; 0f at 2400
    }), label = "beat")
    val breath = rememberPulse(2600)
    val p = if (reduce || !invite) 0f else press
    val h = when { reduce -> 0f; invite -> beat; else -> breath * .4f }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF4A2348), Color(0xFF2A1F3D))))
            .glows(Glow(Pal.Coral, .2f, .5f, .55f, .45f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(156.dp), contentAlignment = Alignment.Center) {
            // Halo blanco en dos capas: late con el toque
            Box(Modifier.size(146.dp).graphicsLayer { val k = 1f + .07f * h; scaleX = k; scaleY = k; alpha = .55f + .45f * h }
                .clip(CircleShape).background(Color.White.copy(alpha = .07f)))
            Box(Modifier.size(136.dp).graphicsLayer { val k = 1f + .04f * h; scaleX = k; scaleY = k }
                .clip(CircleShape).background(Color.White.copy(alpha = .09f + .05f * h)))
            Raised(
                Brush.linearGradient(listOf(Pal.Peach, Pal.Pink)), Color(0xFFC9566F), CircleShape,
                Modifier.size(122.dp).graphicsLayer { val k = 1f - .035f * p; scaleX = k; scaleY = k },
                depth = 7.dp, label = tr("Avisar que la comida está lista", "Tell everyone dinner is ready"), enabled = enabled, onClick = onClick
            ) { PotCharacter(Modifier.width(86.dp).graphicsLayer { translationY = bob }, lid = lid) }
            // Dedito fijo en la esquina: solo hace el gesto de apretar
            if (invite) Text(
                "👆", fontSize = 30.sp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 2.dp).graphicsLayer {
                    rotationZ = -22f
                    translationX = -3.dp.toPx() * p
                    translationY = -4.dp.toPx() * p
                    val k = 1f - .1f * p; scaleX = k; scaleY = k
                }
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AnimatedContent(
                title,
                transitionSpec = {
                    (fadeIn(tween(220, easing = EaseOut)) + scaleIn(tween(220, easing = EaseOut), initialScale = .9f))
                        .togetherWith(fadeOut(tween(120, easing = EaseOut)))
                },
                label = "title"
            ) { t -> Text(t, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 27.sp, color = Color.White) }
            Text(
                subtitle ?: tr("Toca la olla y les suena a los que vienen", "Tap the pot to ring everyone coming"),
                fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold,
                color = if (subtitle != null) Color(0xFFFFB3C1) else Color.White.copy(alpha = .8f)
            )
        }
    }
}

@Composable
private fun ActionTile(
    icon: String, label: String, top: Color, bottom: Color, lip: Color, index: Int, modifier: Modifier,
    progress: Float? = null, enabled: Boolean = true, onClick: () -> Unit,
) {
    val reduce = rememberReduceMotion()
    // Saltito por turnos: cada botón se mueve un momento, uno después del otro
    val hop by rememberInfiniteTransition(label = "hop").animateFloat(0f, 0f, infiniteRepeatable(keyframes {
        durationMillis = 6000
        val t = 2400 + index * 180
        0f at 0; 0f at t; -1f at t + 140 using EaseOut; 0f at t + 420 using EaseInOut; 0f at 6000
    }), label = "h")
    Raised(
        Brush.verticalGradient(listOf(top, bottom)), lip, RoundedCornerShape(22.dp),
        modifier.height(90.dp).graphicsLayer { if (!reduce && progress == null) translationY = 5.dp.toPx() * hop },
        label = label.replace("\n", " "), enabled = enabled, onClick = onClick
    ) {
        // Grabando: se llena de abajo hacia arriba en 5 s
        progress?.let { Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(it).background(lip.copy(alpha = .45f))) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = .65f)), contentAlignment = Alignment.Center) { Text(icon, fontSize = 18.sp) }
            Text(label, fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.ExtraBold, color = Pal.Dark, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun PersonLine(p: Person, i: Int, late: Boolean, asked: Boolean, onToggle: () -> Unit) {
    val palette = listOf(Pal.Lavender, Pal.Teal, Pal.Pink, Pal.Butter)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Pal.Surface2.copy(alpha = .55f)).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FaceAvatar(palette[i % 4], if (p.reply == Reply.NO || p.skip) Mood.SLEEPY else Mood.HAPPY, 32.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1)
            // Debajo del nombre: qué pasó con el último aviso
            val (sub, color) = when {
                !p.called -> null to Pal.Muted
                p.skip && p.reply == null -> tr("No se le avisó", "Not called") to Pal.Muted
                p.reply != null -> p.reply.status to p.reply.colors().second
                late -> tr("No responde", "Not answering") to Color(0xFFFF8A8A)
                else -> tr("Esperando…", "Waiting…") to Pal.Muted
            }
            sub?.let { Text(it, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
        // Estado de hoy: se toca para alternar "Viene" ⇄ "No viene"
        val (label, bg, fg) = when {
            p.eat != null -> Triple(if (p.eat == Eat.NO) tr("No viene", "Not coming") else if (p.eat == Eat.LATE) p.eat.label() else tr("Viene", "Coming"), p.eat.colors().first, p.eat.colors().second)
            asked -> Triple(tr("Sin responder", "No answer"), Pal.Surface2, Pal.Muted)
            else -> Triple(tr("Viene", "Coming"), Eat.YES.colors().first, Eat.YES.colors().second)
        }
        Chip(
            label, bg, fg, dot = fg,
            modifier = Modifier.clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = tr("Cambiar", "Change"), onClick = onToggle)
        )
    }
}

