package com.casa.alacomida

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.casa.alacomida.ui.ConfettiBurst
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.bouncy
import com.casa.alacomida.ui.enter
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import com.casa.alacomida.ui.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.casa.alacomida.ui.AppTheme
import com.casa.alacomida.ui.ChefFace
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.DarkCard
import com.casa.alacomida.ui.FaceAvatar
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Glow
import com.casa.alacomida.ui.Hero
import com.casa.alacomida.ui.HungryBlob
import com.casa.alacomida.ui.HungryFace
import com.casa.alacomida.ui.Mood
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.PotCharacter
import com.casa.alacomida.ui.Star
import com.casa.alacomida.ui.Tile
import com.casa.alacomida.ui.VSpace
import com.casa.alacomida.ui.glows
import com.casa.alacomida.ui.rememberBob
import com.casa.alacomida.ui.rememberPulse
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import androidx.compose.ui.semantics.Role as SemRole

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize(), color = Pal.Night) { AppRoot(resumeTick.intValue) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Notifs.ensureChannels(this)
        ListenerService.start(this)
        CookWidget.updateAll(this)
        resumeTick.intValue++
    }
}

@Composable
private fun AppRoot(resumeTick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var editing by remember { mutableStateOf(!prefs.isConfigured) }
    val tick by AppEvents.tick.collectAsState()

    if (editing) {
        SetupScreen(prefs, canCancel = prefs.isConfigured, onDone = { editing = false })
    } else when (prefs.role) {
        Role.COOK -> CookHome(prefs, tick, resumeTick, onEdit = { editing = true })
        Role.EATER -> EaterHome(prefs, tick, resumeTick, onEdit = { editing = true })
        null -> SetupScreen(prefs, canCancel = false, onDone = { editing = false })
    }
}

// ---------- Elegir rol y configurar ----------

@Composable
internal fun SetupScreen(prefs: Prefs, canCancel: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(prefs.name) }
    var role by remember { mutableStateOf(prefs.role) }
    var code by remember { mutableStateOf(prefs.houseCode) }
    val codeOk = Prefs.isValidCode(code)
    val canSave = name.isNotBlank() && role != null && codeOk

    Column(
        Modifier.fillMaxSize().background(Pal.Night)
            .glows(Glow(Pal.Pink, .95f, .02f, .8f, .30f), Glow(Pal.Lavender, 0f, .55f, .75f, .25f))
            .verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("¿Qué te toca hoy?", fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Pal.Ink, lineHeight = 38.sp)
            Text("Lo puedes cambiar cuando quieras", fontSize = 15.sp, color = Pal.Muted)
        }

        Row(Modifier.fillMaxWidth().enter(60), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoleCard(
                label = "COCINO", tag = "CHEF", selected = role == Role.COOK,
                brush = Brush.linearGradient(listOf(Pal.Peach, Pal.Coral)), modifier = Modifier.weight(1f),
                onClick = { role = Role.COOK }
            ) { ChefFace(Modifier.width(110.dp)) }
            RoleCard(
                label = "COMO", tag = "HAMBRE", selected = role == Role.EATER,
                brush = Brush.linearGradient(listOf(Pal.Mint, Pal.Teal)), modifier = Modifier.weight(1f),
                onClick = { role = Role.EATER }
            ) { HungryFace(Modifier.width(110.dp)) }
        }

        DarkCard {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) },
                label = { Text("Tu nombre") }, singleLine = true,
                colors = fieldColors(), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        DarkCard {
            Text("Código de la casa", fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.Ink)
            Text("Todos usan el mismo. Uno lo genera y se lo pasa a los demás.", fontSize = 14.sp, color = Pal.Muted)
            OutlinedTextField(
                value = code, onValueChange = { code = it.trim() },
                label = { Text("Código") }, singleLine = true,
                isError = code.isNotEmpty() && !codeOk,
                supportingText = { if (code.isNotEmpty() && !codeOk) Text("Mínimo 8: letras, números, - o _") },
                colors = fieldColors(), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Generar", Brush.linearGradient(listOf(Pal.Surface2, Pal.Surface2)), Pal.Ink,
                    Modifier.weight(1f), height = 48.dp, fontSize = 16.sp) { code = Prefs.newCode() }
                PillButton("Compartir", Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
                    Modifier.weight(1f), height = 48.dp, fontSize = 16.sp, enabled = codeOk) { shareCode(ctx, code) }
            }
        }

        PillButton(
            "Listo", Brush.linearGradient(listOf(Pal.Peach, Pal.Pink)), Pal.Dark,
            Modifier.fillMaxWidth(), height = 62.dp, enabled = canSave
        ) {
            if (code != prefs.houseCode) {
                prefs.houseCode = code
                prefs.lastMessageId = null
                prefs.clearMembers()
                prefs.lastHiTime = 0
            }
            if (prefs.role != role || prefs.name != name.trim()) prefs.lastHiTime = 0
            prefs.name = name.trim()
            prefs.role = role
            ListenerService.start(ctx, restart = true)
            CookWidget.updateAll(ctx)
            onDone()
        }
        if (canCancel) {
            Text(
                "Cancelar", color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                    .clickable(role = SemRole.Button, onClick = onDone).padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Pal.Peach, unfocusedBorderColor = Pal.Surface2,
    focusedLabelColor = Pal.Peach, unfocusedLabelColor = Pal.Muted,
    focusedTextColor = Pal.Ink, unfocusedTextColor = Pal.Ink, cursorColor = Pal.Peach,
)

@Composable
private fun RoleCard(
    label: String, tag: String, selected: Boolean, brush: Brush, modifier: Modifier,
    onClick: () -> Unit, face: @Composable () -> Unit,
) {
    val scale by animateFloatAsState(if (selected) 1.03f else .96f, spring(.45f, 420f), label = "rs")
    val fade by animateFloatAsState(if (selected) 1f else .7f, tween(200, easing = EaseOut), label = "ra")
    val reduce = rememberReduceMotion()
    val hop = remember { Animatable(0f) }
    LaunchedEffect(selected) {
        if (selected && !reduce) { hop.snapTo(1f); hop.animateTo(0f, spring(.28f, 300f)) }
    }
    val press = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    Column(
        modifier.height(270.dp)
            .pressScale(press, .95f)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = fade }
            .clip(RoundedCornerShape(28.dp))
            .background(brush)
            .border(if (selected) 4.dp else 0.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(28.dp))
            .selectable(selected, press, LocalIndication.current, role = SemRole.RadioButton) { haptic(false); onClick() }
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.4.sp, color = Pal.Dark)
        Box(Modifier.graphicsLayer {
            translationY = -22.dp.toPx() * hop.value
            rotationZ = 12f * hop.value
            val k = 1f + .12f * hop.value; scaleX = k; scaleY = k
        }) { face() }
        Text(tag, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Dark)
    }
}

private fun shareCode(ctx: Context, code: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code)
    ctx.startActivity(Intent.createChooser(send, "Compartir código"))
}

// ---------- Encabezado común ----------

@Composable
private fun Header(name: String, tag: String, tagColor: Color, avatarColor: Color, onEdit: () -> Unit) {
    val connected by AppEvents.connected.collectAsState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FaceAvatar(avatarColor, Mood.HAPPY, 46.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Hola, $name", fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Color.White, maxLines = 1)
            Chip(tag, tagColor, Pal.Dark, spaced = true)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(
                if (connected) "Conectado" else "Conectando…", Color.White.copy(alpha = .14f),
                if (connected) Pal.Mint else Pal.Butter, dot = if (connected) Pal.Mint else Pal.Butter
            )
            Text(
                "Cambiar", color = Color.White.copy(alpha = .85f), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button, onClick = onEdit)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

private val cookStars = listOf(
    Star(.1f, .3f, 11f, Pal.Butter), Star(.9f, .4f, 8f, Pal.Butter), Star(.86f, .8f, 10f, Pal.Pink),
    Star(.16f, .72f, 4f, Pal.Peach, dot = true), Star(.82f, .22f, 3f, Pal.Pink, dot = true), Star(.06f, .5f, 3f, Pal.Butter, dot = true),
)
private val eaterStars = listOf(
    Star(.12f, .28f, 11f, Pal.Butter), Star(.9f, .48f, 8f, Pal.Butter), Star(.14f, .78f, 8f, Pal.Sky),
    Star(.22f, .56f, 4f, Pal.Lavender, dot = true), Star(.78f, .34f, 3f, Pal.Lavender, dot = true), Star(.9f, .7f, 4f, Pal.Sky, dot = true),
)

// ---------- Cocinero ----------

@Composable
internal fun CookHome(prefs: Prefs, tick: Long, resumeTick: Int, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val answers = remember(tick, sending) { prefs.answers }
    val confirmations = answers.filter { it.reply != Reply.NO }
    val recorder = remember { VoiceRecorder(ctx) }
    var voiceVersion by remember { mutableIntStateOf(0) }
    val lastSoon = remember(tick) { prefs.lastSoonTime }
    val myScore = remember(tick) { prefs.scoreOf(prefs.deviceId) }
    val otherScores = remember(tick) { prefs.cookScores().filter { it.cookId != prefs.deviceId } }
    val lastCall = remember(tick, sending) { prefs.lastCallTime }
    val bob = rememberBob()
    val pulse = rememberPulse()
    val reduce = rememberReduceMotion()
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val potPress = remember { MutableInteractionSource() }
    val kick = remember { Animatable(0f) }   // rebote extra al soltar
    val lid = remember { Animatable(0f) }    // tapa que salta
    val wave = remember { Animatable(1f) }   // onda de color
    var justSent by remember { mutableStateOf(false) }
    LaunchedEffect(justSent) { if (justSent) { delay(2600); justSent = false } }

    // Nueva confirmación → confites + vibración
    var burst by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(confirmations.size) }
    LaunchedEffect(confirmations.size) {
        if (confirmations.size > seen) { burst++; haptic(true) }
        seen = confirmations.size
    }

    fun send() {
        haptic(true)
        if (!reduce) {
            scope.launch { kick.snapTo(0f); kick.animateTo(1f, tween(130, easing = EaseOut)); kick.animateTo(0f, bouncy()) }
            scope.launch { lid.snapTo(0f); lid.animateTo(1f, tween(170, easing = EaseOut)); lid.animateTo(0f, spring(.3f, 420f)) }
            scope.launch { wave.snapTo(0f); wave.animateTo(1f, tween(800, easing = EaseOut)) }
        }
        sending = true
        justSent = false
        error = null
        val audio = recorder.file.takeIf { recorder.hasAudio }
        Calls.call(ctx, audio) { ok, audioOk ->
            sending = false
            justSent = ok
            voiceVersion++
            error = when {
                !ok -> "No se pudo enviar. ¿Hay internet?"
                !audioOk -> "El llamado salió, pero sin tu audio."
                else -> null
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Pal.Night).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Hero(
            height = 560.dp,
            base = Brush.verticalGradient(listOf(Color(0xFF3B2142), Color(0xFF231B35))),
            glows = arrayOf(Glow(Pal.Coral, .9f, .05f, .75f, .55f), Glow(Pal.Pink, .05f, .8f, .65f, .40f), Glow(Pal.Peach, .5f, .55f, .55f, .22f)),
            stars = cookStars
        ) {
            Header(prefs.name, "CHEF", Pal.Butter, Pal.Peach, onEdit)
            VSpace(28)
            Box(Modifier.size(310.dp), contentAlignment = Alignment.Center) {
                // Onda que se expande hasta el borde al tocar
                Canvas(Modifier.matchParentSize()) {
                    val v = wave.value
                    if (v < 1f) {
                        val r = 130.dp.toPx() * (1f + 2.2f * v)
                        drawCircle(Pal.Pink.copy(alpha = .55f * (1f - v)), r, style = Stroke((14.dp.toPx() * (1f - v)).coerceAtLeast(1f)))
                        drawCircle(Pal.Peach.copy(alpha = .18f * (1f - v)), r)
                    }
                }
                Box(Modifier.size(260.dp).graphicsLayer { scaleX = 1.07f + .06f * pulse; scaleY = scaleX }.clip(CircleShape).background(Color.White.copy(alpha = .06f)))
                Box(Modifier.size(260.dp).graphicsLayer { scaleX = 1.03f + .03f * pulse; scaleY = scaleX }.clip(CircleShape).background(Color.White.copy(alpha = .10f)))
                Box(
                    Modifier.size(260.dp)
                        .pressScale(potPress, .9f)
                        .graphicsLayer { val k = 1f + .14f * kick.value; scaleX = k; scaleY = k }
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Pal.Peach, Pal.Pink), start = Offset(0f, 0f), end = Offset(700f, 700f)))
                        .clickable(potPress, LocalIndication.current, enabled = !sending, role = SemRole.Button) { send() }
                        .semantics { contentDescription = "Avisar que la comida está lista" },
                    contentAlignment = Alignment.Center
                ) {
                    PotCharacter(Modifier.width(190.dp).graphicsLayer { translationY = bob }, lid = lid.value)
                }
            }
            VSpace(18)
            AnimatedContent(
                targetState = when { sending -> "Avisando…"; justSent -> "¡Avisado!"; else -> "¡Está lista la comida!" },
                transitionSpec = {
                    (fadeIn(tween(240, easing = EaseOut)) + scaleIn(tween(240, easing = EaseOut), initialScale = .88f))
                        .togetherWith(fadeOut(tween(120, easing = EaseOut)) + scaleOut(tween(120), targetScale = 1.06f))
                },
                label = "title"
            ) { t ->
                Text(t, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.White, textAlign = TextAlign.Center)
            }
            Text("Toca la olla y a todos les suena", fontSize = 15.sp, color = Color.White.copy(alpha = .85f), fontWeight = FontWeight.SemiBold)
        }

        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            error?.let { Chip(it, Color(0xFF45203A), Color(0xFFFFD9E2)) }
            VoiceControl(recorder, voiceVersion) { voiceVersion++ }
            SoonButton(lastSoon)
            key(resumeTick, tick) { PermissionsSection(Role.COOK) }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("¿Quién viene?", fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Pal.Ink, modifier = Modifier.weight(1f))
                if (lastCall > 0) Chip("Aviso ${formatTime(lastCall)}", Color(0xFF3D2436), Pal.Peach)
            }
            AnswersList(prefs, tick, burst)
            VSpace(4)
            MyScoreCard(myScore, tick)
            ScoresCard(otherScores, "Otros cocineros")

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Pal.Butter, Pal.Peach))).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Pal.Dark), contentAlignment = Alignment.Center) {
                    Text("+", color = Pal.Butter, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                }
                Text(
                    "Suma el widget: mantén presionada la pantalla de inicio → Widgets → ¡A comer!",
                    color = Pal.Dark, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp
                )
            }
        }
    }
}

// ---------- Comensal ----------

@Composable
internal fun EaterHome(prefs: Prefs, tick: Long, resumeTick: Int, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val ringing = remember(tick) { AlarmController.isRinging }
    val scores = remember(tick) { prefs.cookScores() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tick) { while (true) { now = System.currentTimeMillis(); delay(30_000) } }
    val rate = remember(tick, now) { prefs.pendingRate?.takeIf { now >= it.dueAt && now - it.dueAt < 12 * 3600_000L } }
    val bob = rememberBob()
    val haptic = rememberHaptic()

    Column(Modifier.fillMaxSize().background(Pal.Night).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Hero(
            height = 500.dp,
            base = Brush.verticalGradient(listOf(Color(0xFF2B2156), Color(0xFF1C1830))),
            glows = arrayOf(Glow(Pal.Lavender, .1f, .05f, .75f, .50f), Glow(Pal.Sky, .95f, .7f, .6f, .35f), Glow(Pal.Pink, .5f, .5f, .5f, .18f)),
            stars = eaterStars, moon = Offset(.86f, .3f)
        ) {
            Header(prefs.name, "HAMBRE", Pal.Teal, Pal.Lavender, onEdit)
            VSpace(22)
            HungryBlob(Modifier.width(280.dp).graphicsLayer { translationY = bob })
            VSpace(14)
            Text(
                if (ringing) "¡La comida está lista!" else "Esperando la comida…",
                fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.White, textAlign = TextAlign.Center
            )
            Text(
                "Te va a sonar aunque estés en silencio", fontSize = 15.sp,
                color = Color.White.copy(alpha = .85f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
        }

        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ringing) ReplyButtons { haptic(true); AlarmController.confirm(ctx, it) }
            rate?.let { p ->
                key(p.callId) {
                    RateCard(p, onSend = { s, c -> Calls.rate(ctx, p, s, c) }, onSkip = { Calls.skipRating(ctx) })
                }
            }
            key(resumeTick, tick) { PermissionsSection(Role.EATER) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("Suena en silencio y No molestar", Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark, Modifier.weight(1f)) {
                    Text("!", color = Color(0xFFC93A1E), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                }
                Tile("Para hasta que digas “¡Voy!”", Brush.linearGradient(listOf(Pal.Mint, Pal.Teal)), Pal.Dark, Modifier.weight(1f)) {
                    Text("✓", color = Color(0xFF17804B), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                }
            }
            ScoresCard(scores)
        }
    }
}

private fun formatTime(ms: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

// ---------- Permisos ----------

private class PermItem(val title: String, val desc: String, val action: () -> Unit)

@Composable
private fun PermissionsSection(role: Role) {
    val ctx = LocalContext.current
    val pkg = ctx.packageName
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val pm = ctx.getSystemService(PowerManager::class.java)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { AppEvents.bump() }

    val items = buildList {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) add(PermItem("Notificaciones", "Para poder avisarte.") { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })

        if (!pm.isIgnoringBatteryOptimizations(pkg)) add(
            PermItem("Batería sin restricciones", "Para que siga escuchando con la pantalla apagada.") {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
            }
        )
        if (role == Role.EATER && Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) add(
            PermItem("Pantalla completa", "Para mostrar la alarma con el celu bloqueado.") {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg")))
            }
        )
        if (role == Role.EATER && !nm.isNotificationPolicyAccessGranted) add(
            PermItem("Acceso a No molestar", "Para sonar con No molestar activado. Busca \"¡A comer!\" y actívalo.") {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        )
    }
    if (items.isEmpty()) return

    DarkCard(color = Color(0xFF3A2034)) {
        Text("Falta activar ${items.size} cosa(s)", fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.Pink)
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.ExtraBold, color = Pal.Ink, fontSize = 15.sp)
                    Text(item.desc, color = Pal.Muted, fontSize = 13.sp, lineHeight = 17.sp)
                }
                PillButton(
                    "Activar", Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
                    height = 44.dp, fontSize = 15.sp, modifier = Modifier.width(96.dp)
                ) { runCatching { item.action() } }
            }
        }
    }
}
