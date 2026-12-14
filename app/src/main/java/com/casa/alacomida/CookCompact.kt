package com.casa.alacomida

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.ConfettiBurst
import com.casa.alacomida.ui.EaseInOut
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.FaceAvatar
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Mood
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.PotCharacter
import com.casa.alacomida.ui.enter
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import com.casa.alacomida.ui.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.semantics.Role as SemRole

/**
 * Pantalla del chef: la familia arriba (para mirar) y la olla abajo (para el pulgar).
 * Solo la olla tiene color fuerte y solo la olla se mueve.
 */

private data class Person(val name: String, val eat: Eat?, val reply: Reply?) {
    val skip get() = eat == Eat.NO
}

/** Un solo estado por persona: palabra + color del aro. */
private data class Status(val text: String, val color: Color, val dim: Boolean = false) {
    /** El gris del aro (4.7:1) es poco para texto chico: el texto gris va en Muted (8.8:1). */
    val textColor get() = if (color == Waiting) Pal.Muted else color
}

private val Waiting = Color(0xFF8E85A8)
private val Late = Color(0xFFFF8A8A)

private fun Person.status(called: Boolean, late: Boolean, asked: Boolean): Status = when {
    skip -> Status(tr("No viene", "Not coming"), Waiting, dim = true)
    called && reply != null -> when (reply) {
        Reply.GO, Reply.FIVE -> Status(reply.button, reply.colors().second)
        else -> Status(reply.status, reply.colors().second, dim = reply == Reply.NO)
    }
    called && late -> Status(tr("No responde", "No answer"), Late)
    called -> Status(tr("Esperando", "Waiting"), Waiting)
    eat == Eat.LATE -> Status(tr("Llega tarde", "Running late"), Pal.Butter)
    eat == Eat.YES -> Status(tr("Come", "Eating"), Pal.Mint)
    asked -> Status(tr("Sin responder", "No reply"), Waiting)
    else -> Status(tr("Por avisar", "Not called"), Waiting)
}

/** Lo que hace la olla en cada momento. */
private enum class Pot { IDLE, RECORDING, PENDING, SENDING }

/** Segundos para deshacer antes de que el aviso salga. */
private const val UNDO_S = 3

/** Antes de esto, el segundo toque envía sin voz (fue un doble toque, no una grabación). */
private const val MIN_VOICE_MS = 1000L

/** Recién empezada la cuenta, un toque se ignora (venía dirigido a la grabación). */
private const val TAP_GUARD_MS = 400L

@Composable
internal fun CookHome(prefs: Prefs, tick: Long, resumeTick: Int, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val haptic = rememberHaptic()
    val reduce = rememberReduceMotion()
    val scope = rememberCoroutineScope()

    var pot by remember { mutableStateOf(Pot.IDLE) }
    var justSent by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(justSent) { if (justSent) { delay(2600); justSent = false } }

    val members = remember(tick) { prefs.members.map { it.name } } // todos, también los otros chefs
    val answerList = remember(tick, pot) { prefs.answers }
    val answers = answerList.associate { it.name to it.reply }
    val eats = remember(tick) { Today.eatAnswers(prefs).associate { it.name to it.eat } }
    val asked = remember(tick) { Today.myAsk(prefs) != null }
    val lastCall = remember(tick, pot) { prefs.lastCallTime }
    val lastSoon = remember(tick) { prefs.lastSoonTime }
    val menu = remember(tick) { Today.menu(prefs) }
    val score = remember(tick) { prefs.scoreOf(prefs.deviceId) }
    val others = remember(tick) { prefs.cookScores().filter { it.cookId != prefs.deviceId } }
    val perms = key(resumeTick, tick) { rememberPermItems() }
    val people = (members + answers.keys + eats.keys).distinct().map { Person(it, eats[it], answers[it]) }
    val called = lastCall > 0

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lastCall) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    val late = called && now - lastCall > Calls.NO_ANSWER_MS

    // Nueva confirmación → confites + vibración
    val coming = answerList.count { it.reply == Reply.GO || it.reply == Reply.FIVE }
    var burst by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(coming) }
    LaunchedEffect(coming) { if (coming > seen) { burst++; haptic(true) }; seen = coming }

    // ---------- Olla: tocar graba, tocar otra vez envía; 3 s para deshacer ----------
    val recorder = remember { VoiceRecorder(ctx) }
    val recProgress = remember { Animatable(0f) }
    var recStart by remember { mutableLongStateOf(0L) }
    var undoLeft by remember { mutableIntStateOf(UNDO_S) }
    var withVoice by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.discard() } }
    val lid = remember { Animatable(0f) }
    fun hasMic() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var micDenied by remember(resumeTick) { mutableStateOf(prefs.str("micPedido") != null && !hasMic()) }
    var pendingSince by remember { mutableLongStateOf(0L) }

    fun queue(voice: Boolean) {
        withVoice = voice
        if (!voice) recorder.discard()
        error = null; justSent = false
        undoLeft = UNDO_S
        pendingSince = System.currentTimeMillis()
        pot = Pot.PENDING
        haptic(true)
    }
    fun send() {
        if (!reduce) scope.launch { lid.snapTo(0f); lid.animateTo(1f, tween(170, easing = EaseOut)); lid.animateTo(0f, spring(.3f, 420f)) }
        pot = Pot.SENDING
        val audio = recorder.file.takeIf { withVoice && recorder.hasAudio }
        Calls.call(ctx, audio) { ok, audioOk ->
            pot = Pot.IDLE
            justSent = ok
            error = when {
                !ok -> tr("No se pudo enviar. ¿Hay internet? Toca para reintentar.", "Couldn't send. Are you online? Tap to retry.")
                !audioOk -> tr("Salió el aviso, pero sin tu voz.", "Sent, but without your voice.")
                else -> null
            }
        }
    }
    fun undo() {
        if (pot != Pot.PENDING) return
        Analytics.tap("deshacer")
        recorder.discard()
        pot = Pot.IDLE
        haptic(false)
    }
    fun stopRec() {
        if (pot != Pot.RECORDING) return
        val quick = System.currentTimeMillis() - recStart < MIN_VOICE_MS
        recorder.stop()
        scope.launch { recProgress.snapTo(0f) }
        queue(voice = !quick && recorder.hasAudio)
    }
    fun startRec() {
        if (recorder.start { scope.launch { stopRec() } }) {
            pot = Pot.RECORDING
            recStart = System.currentTimeMillis()
            error = null; justSent = false
            haptic(true)
            scope.launch { recProgress.snapTo(0f); recProgress.animateTo(1f, tween(VoiceRecorder.MAX_MS, easing = LinearEasing)) }
        } else queue(voice = false)
    }
    fun cancelRec() {
        if (pot != Pot.RECORDING) return
        Analytics.tap("cancelar_grito")
        recorder.discard()
        pot = Pot.IDLE
        scope.launch { recProgress.snapTo(0f) }
        haptic(false)
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        micDenied = !ok
        if (ok) startRec() else queue(voice = false)
    }
    fun tapPot() {
        when (pot) {
            Pot.IDLE -> {
                Analytics.tap("olla")
                // Si el permiso fue negado para siempre, Android responde al instante sin mostrar nada.
                if (hasMic()) startRec() else { prefs.put("micPedido", "1"); mic.launch(Manifest.permission.RECORD_AUDIO) }
            }
            Pot.RECORDING -> { Analytics.tap("olla_enviar"); stopRec() }
            Pot.PENDING -> if (System.currentTimeMillis() - pendingSince > TAP_GUARD_MS) { Analytics.tap("olla_enviar_ya"); send() }
            Pot.SENDING -> Unit
        }
    }
    LaunchedEffect(pot) {
        if (pot == Pot.PENDING) {
            for (s in UNDO_S downTo 1) { undoLeft = s; delay(1000) }
            if (pot == Pot.PENDING) send()
        }
    }
    // La persona sale de la app (inicio, otra app o pantalla apagada) con un aviso a medias.
    fun leaveApp() {
        when (pot) {
            // Ya pidió avisar (la cuenta corría): sale ahora, no cuando vuelva.
            Pot.PENDING -> send()
            // Aún no lo confirmó y en segundo plano no hay micrófono: no suena nada, y se le dice.
            Pot.RECORDING -> {
                cancelRec()
                error = tr("No se avisó: saliste mientras grababas. Toca para avisar.", "Not sent: you left while recording. Tap to call.")
            }
            else -> Unit
        }
    }
    val onLeave by rememberUpdatedState(::leaveApp)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) onLeave() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    BackHandler(pot == Pot.RECORDING) { cancelRec() }
    BackHandler(pot == Pot.PENDING) { undo() }

    // ---------- Otras acciones ----------
    var soonSending by remember { mutableStateOf(false) }
    var soonFailed by remember { mutableStateOf(false) }
    val soonRecent = lastSoon > 0 && now - lastSoon < 10 * 60_000
    var asking by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showStars by remember { mutableStateOf(false) }
    var showPerms by remember { mutableStateOf(false) }
    var showWidget by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }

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
    if (showInvite) InviteDialog(prefs.houseCode, prefs.server) { showInvite = false }
    if (showStars) SheetDialog({ showStars = false }) {
        MyScoreCard(score, tick)
        ScoresCard(others, tr("Otros cocineros", "Other cooks"))
    }
    if (showPerms) SheetDialog({ showPerms = false }) { PermissionsCard(perms) }
    if (showWidget) SheetDialog({ showWidget = false }) {
        Text(tr("Widget en la pantalla de inicio", "Home screen widget"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Pal.Ink)
        Text(
            tr("Mantén presionada la pantalla de inicio → Widgets → ¡A comer!. Así avisas sin abrir la app.", "Long-press your home screen → Widgets → ¡A comer!. Call everyone without opening the app."),
            color = Pal.Muted, fontSize = 16.sp, lineHeight = 22.sp
        )
    }
    LaunchedEffect(perms.isEmpty()) { if (perms.isEmpty()) showPerms = false }

    Column(
        Modifier.fillMaxSize().background(Pal.Night)
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HomeHeader(prefs, tr("CHEF", "CHEF"), Pal.Butter, Pal.Peach, onEdit, alert = perms.isNotEmpty(), enabled = pot == Pot.IDLE) { close ->
            CasaItem("★", tr("Tus estrellas", "Your stars"), score?.let { tr("${fmtAvg(it.avg)} de 5 · ${it.count} comidas", "${fmtAvg(it.avg)} of 5 · ${it.count} meals") } ?: tr("Aún no tienes", "None yet")) {
                close(); Analytics.tap("estrellas"); showStars = true
            }
            CasaItem("🧩", tr("Widget", "Widget"), tr("Avisa sin abrir la app", "Call without opening the app")) {
                close(); Analytics.tap("widget"); showWidget = true
            }
            if (perms.isNotEmpty()) CasaItem(
                "!", tr("Permisos", "Permissions"),
                if (perms.size == 1) tr("Falta 1 permiso", "1 permission missing") else tr("Faltan ${perms.size} permisos", "${perms.size} permissions missing"),
                alert = true
            ) { close(); Analytics.tap("permisos"); showPerms = true }
        }

        FamilyCard(
            people, called, late, asked, lastCall, burst, Modifier.weight(1f),
            onInvite = { Analytics.tap("invitar"); showInvite = true },
        ) { p -> Analytics.tap("estado_persona"); haptic(false); Today.toggle(prefs, p.name) }

        // Fila del medio: acciones de antes de cocinar; mientras graba o espera, "Cancelar" o "Deshacer".
        AnimatedContent(
            pot,
            transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(120, easing = EaseOut))) },
            contentKey = { if (it == Pot.RECORDING || it == Pot.PENDING) it else Pot.IDLE },
            label = "slot"
        ) { state ->
            when (state) {
                Pot.RECORDING -> QuietButton(tr("Cancelar", "Cancel"), null, Modifier.fillMaxWidth()) { cancelRec() }
                Pot.PENDING -> UndoBar(undoLeft, withVoice) { undo() }
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuietButton(
                        when { soonSending -> tr("Avisando…", "Sending…"); soonFailed -> tr("Reintentar", "Try again"); soonRecent -> tr("Avisado", "Sent"); else -> tr("Falta 10 min", "10 min left") },
                        if (soonRecent && !soonFailed) "✓" else "⏰", Modifier.weight(1f), enabled = !soonSending
                    ) { Analytics.tap("falta_10"); haptic(false); soonSending = true; soonFailed = false; Calls.soon(ctx) { ok -> soonSending = false; soonFailed = !ok } }
                    QuietButton(
                        if (asking) tr("Preguntando…", "Asking…") else tr("¿Quién come?", "Who's eating?"), "🙋",
                        Modifier.weight(1f), enabled = !asking
                    ) { Analytics.tap("quien_come"); haptic(false); asking = true; Today.ask(ctx) { asking = false } }
                    QuietButton(
                        menu?.text?.takeIf { it.isNotBlank() } ?: tr("Menú", "Menu"), menu?.emoji ?: "🍽", Modifier.weight(1f)
                    ) { Analytics.tap("menu_del_dia"); haptic(false); showMenu = true }
                }
            }
        }

        PotCard(
            pot, recProgress.value, lid.value, justSent, error, micDenied, lastCall,
            onClick = { tapPot() }
        )
    }
}

// ---------- Familia ----------

@Composable
private fun FamilyCard(
    people: List<Person>, called: Boolean, late: Boolean, asked: Boolean, lastCall: Long, burst: Int,
    modifier: Modifier, onInvite: () -> Unit, onToggle: (Person) -> Unit,
) {
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(Pal.Surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val going = people.filterNot { it.skip }
            val title = when {
                people.isEmpty() -> tr("Tu familia", "Your family")
                called -> tr("Vienen ${going.count { it.reply == Reply.GO || it.reply == Reply.FIVE }} de ${going.size}", "${going.count { it.reply == Reply.GO || it.reply == Reply.FIVE }} of ${going.size} coming")
                else -> tr("Comen ${going.size} de ${people.size}", "${going.size} of ${people.size} eating")
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Ink, modifier = Modifier.weight(1f))
                if (called) Text(
                    tr("Avisaste ", "Called at ") + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastCall)),
                    color = Pal.Muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                )
            }
            if (people.isEmpty()) {
                Text(
                    tr("Aún no hay nadie en tu casa. Invítalos para ver quién viene a comer.", "No one in your house yet. Invite them to see who's coming."),
                    color = Pal.Muted, fontSize = 16.sp, lineHeight = 22.sp
                )
                Box(Modifier.height(6.dp))
                PillButton(tr("Invitar a mi familia", "Invite my family"), SolidColor(Pal.Surface2), Pal.Ink, Modifier.fillMaxWidth(), height = 56.dp, onClick = onInvite)
            } else {
                Text(
                    tr("Toca a alguien si hoy no viene: no le sonará.", "Tap someone who isn't coming today: it won't ring for them."),
                    color = Pal.Muted, fontSize = 14.sp, lineHeight = 18.sp
                )
                // Pocas personas → caras grandes; muchas → más columnas.
                val cols = when { people.size <= 4 -> 2; people.size <= 9 -> 3; else -> 4 }
                val face = when (cols) { 2 -> 92.dp; 3 -> 76.dp; else -> 60.dp }
                LazyVerticalGrid(
                    GridCells.Fixed(cols), Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(people, key = { it.name }) { p -> FaceCell(p, p.status(called, late, asked), face) { onToggle(p) } }
                }
            }
        }
        ConfettiBurst(burst, Modifier.matchParentSize(), count = 10, reach = .9f)
    }
}

@Composable
private fun FaceCell(p: Person, s: Status, size: Dp, onToggle: () -> Unit) {
    val ring by animateFloatAsState(if (s.dim) .35f else 1f, tween(200, easing = EaseOut), label = "dim")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .clickable(role = SemRole.Button, onClickLabel = if (p.skip) tr("Marcar que viene", "Mark as coming") else tr("Marcar que no viene", "Mark as not coming"), onClick = onToggle)
            .semantics(mergeDescendants = true) { contentDescription = "${p.name}: ${s.text}" }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier.size(size).border(if (size > 70.dp) 4.dp else 3.dp, s.color.copy(alpha = ring), CircleShape).padding(size / 12),
            contentAlignment = Alignment.Center
        ) {
            FaceAvatar(Pal.Lavender, if (s.dim) Mood.SLEEPY else Mood.HAPPY, size * 5 / 6, Modifier.graphicsLayer { alpha = if (s.dim) .45f else 1f })
        }
        Text(p.name, color = if (s.dim) Pal.Muted else Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = if (size > 70.dp) 18.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.text, color = s.textColor, fontWeight = FontWeight.Bold, fontSize = if (size > 70.dp) 16.sp else 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------- Fila del medio ----------

/** Botón secundario neutro: no compite con la olla. */
@Composable
private fun QuietButton(label: String, icon: String?, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Column(
        modifier.heightIn(min = 68.dp).pressScale(press, .96f).clip(RoundedCornerShape(20.dp)).background(Pal.Surface)
            .clickable(press, LocalIndication.current, enabled = enabled, role = SemRole.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        icon?.let { Text(it, fontSize = 18.sp, color = Pal.Ink) }
        Text(
            label, color = if (enabled) Pal.Ink else Pal.Muted, fontWeight = FontWeight.Bold,
            fontSize = if (icon == null) 18.sp else 16.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
        )
    }
}

/** "Avisando en 3 s · Deshacer": el aviso todavía no sale. */
@Composable
private fun UndoBar(left: Int, voice: Boolean, onUndo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(Pal.Surface2).padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(tr("Sale en $left s", "Sending in $left s"), color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Text(if (voice) tr("Con tu voz", "With your voice") else tr("Sin voz", "No voice"), color = Pal.Muted, fontSize = 14.sp)
        }
        Text(
            tr("Deshacer", "Undo"), color = Pal.Butter, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp,
            modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = SemRole.Button, onClick = onUndo)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        )
    }
}

// ---------- Olla ----------

/** Tarjeta de la olla, toda tocable, en la zona del pulgar. */
@Composable
private fun PotCard(
    pot: Pot, progress: Float, lid: Float, justSent: Boolean, error: String?, micDenied: Boolean, lastCall: Long,
    onClick: () -> Unit,
) {
    val reduce = rememberReduceMotion()
    val connected by AppEvents.connected.collectAsState()
    val title = when (pot) {
        Pot.RECORDING -> tr("Grabando…", "Recording…")
        Pot.PENDING -> tr("Ya sale…", "Get ready…")
        Pot.SENDING -> tr("Avisando…", "Calling…")
        Pot.IDLE -> if (justSent) tr("¡Avisado!", "Called!") else tr("¡A comer!", "Dinner!")
    }
    val sub = when (pot) {
        Pot.RECORDING -> tr("Habla y toca para enviar", "Talk, then tap to send")
        Pot.PENDING -> tr("Toca para enviar ya", "Tap to send now")
        Pot.SENDING -> tr("Un momento", "One moment")
        Pot.IDLE -> error ?: when {
            justSent -> tr("Les está sonando", "It's ringing for them")
            !connected -> tr("Sin conexión: el aviso puede tardar", "Offline: the call may be late")
            micDenied -> tr("Toca para avisar (sin voz: falta el micrófono)", "Tap to call (no voice: mic is off)")
            lastCall > 0 -> tr("Toca y habla para volver a avisar", "Tap and talk to call again")
            else -> tr("Toca y habla: se avisa con tu voz", "Tap and talk: they hear your voice")
        }
    }
    Raised(
        Brush.linearGradient(listOf(Pal.Coral, Pal.Peach)), Color(0xFFC9566F), RoundedCornerShape(32.dp),
        Modifier.fillMaxWidth().heightIn(min = 196.dp), depth = 6.dp,
        label = "$title $sub", enabled = pot != Pot.SENDING, onClick = onClick
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 196.dp).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                if (pot == Pot.RECORDING) {
                    val beat = if (reduce) 0f else rememberInfiniteTransition(label = "rec")
                        .animateFloat(0f, 1f, infiniteRepeatable(tween(700, easing = EaseInOut), RepeatMode.Reverse), label = "b").value
                    Canvas(Modifier.matchParentSize().graphicsLayer { val k = 1f + .04f * beat; scaleX = k; scaleY = k }) {
                        val w = 6.dp.toPx()
                        drawCircle(Color.White.copy(alpha = .35f), size.minDimension / 2 - w / 2)
                        drawArc(Pal.Dark.copy(alpha = .15f), 0f, 360f, false, style = Stroke(w))
                        drawArc(Pal.Dark, -90f, 360f * progress, false, style = Stroke(w, cap = StrokeCap.Round))
                    }
                }
                PotCharacter(Modifier.width(100.dp), lid = lid)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AnimatedContent(
                    title,
                    transitionSpec = { fadeIn(tween(180, easing = EaseOut)).togetherWith(fadeOut(tween(120, easing = EaseOut))) },
                    label = "title"
                ) { t -> Text(t, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp, color = Pal.Dark) }
                Text(sub, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = Pal.Dark.copy(alpha = .9f))
            }
        }
    }
}

// ---------- Encabezado y "Casa" ----------

/**
 * Encabezado igual para chef y hambriento: quién eres y el botón "Casa".
 * "Casa" junta lo que se usa poco: invitar, cambiar y (en el chef) estrellas, widget y permisos.
 */
@Composable
internal fun HomeHeader(
    prefs: Prefs, tag: String, tagColor: Color, avatarColor: Color, onEdit: () -> Unit,
    alert: Boolean = false, enabled: Boolean = true, casaItems: @Composable ColumnScope.(close: () -> Unit) -> Unit = {},
) {
    val connected by AppEvents.connected.collectAsState()
    var showQr by remember { mutableStateOf(false) }
    var showCasa by remember { mutableStateOf(false) }
    if (showQr) InviteDialog(prefs.houseCode, prefs.server) { showQr = false }
    if (showCasa) SheetDialog({ showCasa = false }) {
        Text(tr("Casa", "House"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Ink, modifier = Modifier.padding(start = 4.dp))
        CasaItem("📲", tr("Invitar", "Invite"), tr("Suma a alguien con el código o el QR", "Add someone with the code or QR")) {
            showCasa = false; Analytics.tap("invitar"); showQr = true
        }
        CasaItem("✏️", tr("Cambiar", "Change"), tr("Tu nombre, tu rol o la casa", "Your name, role or house")) {
            showCasa = false; Analytics.tap("cambiar"); onEdit()
        }
        casaItems { showCasa = false }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val status = if (connected) tr("Conectado", "Connected") else tr("Conectando…", "Connecting…")
        Box(Modifier.semantics { contentDescription = status }) {
            FaceAvatar(avatarColor, Mood.HAPPY, 40.dp)
            Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(Pal.Night).padding(2.dp)
                .clip(CircleShape).background(if (connected) Pal.Mint else Pal.Butter))
        }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                prefs.name, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Pal.Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            Chip(tag, tagColor, Pal.Dark, spaced = true)
        }
        CasaButton(alert, enabled) { Analytics.tap("casa"); showCasa = true }
    }
}

@Composable
private fun CasaButton(alert: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val label = tr("Casa", "House")
    Box(Modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }) {
        Row(
            Modifier.height(48.dp).pressScale(press, .95f).clip(CircleShape).background(Pal.Surface2)
                .clickable(press, LocalIndication.current, enabled = enabled, role = SemRole.Button, onClick = onClick)
                .semantics { contentDescription = if (alert) tr("$label, falta algo por activar", "$label, something needs attention") else label }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Con letra grande se quita el dibujo para que el nombre no se corte.
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.15f) Text("🏠", fontSize = 18.sp)
            Text(label, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
        if (alert) Box(Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape).background(Pal.Night).padding(2.dp).clip(CircleShape).background(Pal.Coral))
    }
}

/** Una fila dentro de "Casa". */
@Composable
internal fun CasaItem(icon: String, title: String, sub: String?, alert: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(20.dp)).background(Pal.Surface)
            .clickable(role = SemRole.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (alert) Color(0xFF4A1E2A) else Pal.Surface2),
            contentAlignment = Alignment.Center
        ) { Text(icon, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = if (alert) Late else Pal.Butter) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            sub?.let { Text(it, color = if (alert) Late else Pal.Muted, fontSize = 14.sp, lineHeight = 18.sp) }
        }
        Text("›", color = Pal.Muted, fontSize = 24.sp)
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

/** Botón con "labio" de color debajo: se ve en relieve y se hunde al apretar. */
@Composable
internal fun Raised(
    face: Brush, lip: Color, shape: Shape, modifier: Modifier = Modifier, depth: Dp = 5.dp,
    label: String? = null, enabled: Boolean = true, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, if (pressed) tween(60) else spring(.45f, 700f), label = "sink")
    Box(modifier.padding(bottom = depth), propagateMinConstraints = true) {
        Box(Modifier.matchParentSize().graphicsLayer { translationY = depth.toPx() }.clip(shape).background(lip))
        Box(
            // La cara manda el tamaño: así crece con la letra grande (el labio la sigue).
            Modifier.graphicsLayer { translationY = depth.toPx() * sink }.clip(shape).background(face)
                .clickable(press, LocalIndication.current, enabled = enabled, role = SemRole.Button, onClickLabel = label, onClick = onClick)
                .semantics { if (label != null) contentDescription = label },
            contentAlignment = Alignment.Center, content = content
        )
    }
}
