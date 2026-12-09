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
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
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
    private val invite = mutableStateOf<Invite.Data?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        invite.value = Invite.parse(intent?.dataString)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize(), color = Pal.Night) {
                    AppRoot(resumeTick.intValue, invite.value) { invite.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Invite.parse(intent.dataString)?.let { invite.value = it }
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
private fun AppRoot(resumeTick: Int, invite: Invite.Data?, onInviteUsed: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var editing by remember { mutableStateOf(!prefs.isConfigured) }
    val tick by AppEvents.tick.collectAsState()
    LaunchedEffect(invite) { if (invite != null) editing = true }

    if (editing) {
        key(invite) {
            SetupScreen(prefs, canCancel = prefs.isConfigured, invite = invite, onDone = { onInviteUsed(); editing = false })
        }
    } else when (prefs.role) {
        Role.COOK -> CookHome(prefs, tick, resumeTick, onEdit = { editing = true })
        Role.EATER -> EaterHome(prefs, tick, resumeTick, onEdit = { editing = true })
        null -> SetupScreen(prefs, canCancel = false, onDone = { editing = false })
    }
}

// ---------- Elegir rol y configurar ----------

@Composable
internal fun SetupScreen(prefs: Prefs, canCancel: Boolean, invite: Invite.Data? = null, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(prefs.name) }
    var role by remember { mutableStateOf(prefs.role) }
    var code by remember { mutableStateOf(invite?.code ?: prefs.houseCode) }
    var server by remember { mutableStateOf(invite?.server ?: prefs.server) }
    var advanced by remember { mutableStateOf(invite?.server != null || prefs.server != Prefs.DEFAULT_SERVER) }
    var showQr by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(if (invite != null) tr("¡Invitación cargada! Completa tu nombre y rol.", "Invite loaded! Add your name and role.") else null) }
    val codeOk = Prefs.isValidCode(code)
    val serverOk = Prefs.isValidServer(server)
    val canSave = name.isNotBlank() && role != null && codeOk && serverOk
    fun apply(d: Invite.Data?) {
        if (d == null) { notice = tr("No encontré un código válido.", "I couldn't find a valid code."); return }
        code = d.code
        d.server?.let { server = it; advanced = true }
        notice = tr("¡Listo! Código cargado.", "Done! Code loaded.")
    }
    val scan = rememberLauncherForActivityResult(ScanContract()) { r -> if (r.contents != null) apply(Invite.parse(r.contents)) }
    if (showQr) InviteDialog(code, server) { showQr = false }

    Column(
        Modifier.fillMaxSize().background(Pal.Night)
            .glows(Glow(Pal.Pink, .95f, .02f, .8f, .30f), Glow(Pal.Lavender, 0f, .55f, .75f, .25f))
            .verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("¿Qué te toca hoy?", "What's your role today?"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Pal.Ink, lineHeight = 38.sp)
            Text(tr("Lo puedes cambiar cuando quieras", "You can change it anytime"), fontSize = 15.sp, color = Pal.Muted)
        }
        LanguagePicker()

        Row(Modifier.fillMaxWidth().enter(60), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoleCard(
                label = tr("COCINO", "I COOK"), tag = tr("CHEF", "CHEF"), selected = role == Role.COOK,
                brush = Brush.linearGradient(listOf(Pal.Peach, Pal.Coral)), modifier = Modifier.weight(1f),
                onClick = { role = Role.COOK }
            ) { ChefFace(Modifier.width(110.dp)) }
            RoleCard(
                label = tr("COMO", "I EAT"), tag = tr("HAMBRE", "HUNGRY"), selected = role == Role.EATER,
                brush = Brush.linearGradient(listOf(Pal.Mint, Pal.Teal)), modifier = Modifier.weight(1f),
                onClick = { role = Role.EATER }
            ) { HungryFace(Modifier.width(110.dp)) }
        }

        DarkCard {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) },
                label = { Text(tr("Tu nombre", "Your name")) }, singleLine = true,
                colors = fieldColors(), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        DarkCard {
            Text(tr("Código de la casa", "House code"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.Ink)
            Text(tr("Todos usan el mismo. Uno lo genera y se lo pasa a los demás.", "Everyone uses the same one. One person creates it and shares it."), fontSize = 14.sp, color = Pal.Muted)
            OutlinedTextField(
                value = code, onValueChange = { code = it.trim() },
                label = { Text(tr("Código", "Code")) }, singleLine = true,
                isError = code.isNotEmpty() && !codeOk,
                supportingText = { if (code.isNotEmpty() && !codeOk) Text(tr("Mínimo 8: letras, números, - o _", "At least 8: letters, numbers, - or _")) },
                colors = fieldColors(), shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )
            notice?.let { Chip(it, Color(0xFF1F3B33), Pal.Mint) }
            val flat = Brush.linearGradient(listOf(Pal.Surface2, Pal.Surface2))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Generar", "Create"), flat, Pal.Ink, Modifier.weight(1f), height = 48.dp, fontSize = 15.sp) { code = Prefs.newCode(); notice = null }
                PillButton(tr("Escanear QR", "Scan QR"), flat, Pal.Ink, Modifier.weight(1.2f), height = 48.dp, fontSize = 15.sp) {
                    scan.launch(ScanOptions().setPrompt(tr("Apunta al QR de la casa", "Point at the house QR")).setBeepEnabled(false).setOrientationLocked(true))
                }
                PillButton(tr("Pegar", "Paste"), flat, Pal.Ink, Modifier.weight(.9f), height = 48.dp, fontSize = 15.sp) { apply(Invite.fromClipboard(ctx)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Mostrar QR", "Show QR"), Brush.linearGradient(listOf(Pal.Lavender, Pal.Pink)), Pal.Dark,
                    Modifier.weight(1f), height = 48.dp, fontSize = 15.sp, enabled = codeOk && serverOk) { showQr = true }
                PillButton(tr("Compartir", "Share"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
                    Modifier.weight(1f), height = 48.dp, fontSize = 15.sp, enabled = codeOk) { Invite.shareCode(ctx, code) }
            }
            Text(
                if (advanced) tr("Ocultar opciones avanzadas", "Hide advanced options") else tr("Opciones avanzadas", "Advanced options"),
                color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button) { advanced = !advanced }.padding(vertical = 6.dp)
            )
            if (advanced) {
                OutlinedTextField(
                    value = server, onValueChange = { server = it.trim() },
                    label = { Text(tr("Servidor ntfy", "ntfy server")) }, singleLine = true, isError = !serverOk,
                    supportingText = { Text(if (serverOk) tr("Todos en la casa deben usar el mismo servidor", "Everyone in the house must use the same server") else tr("Debe empezar con https://", "Must start with https://")) },
                    colors = fieldColors(), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
                )
            }
        }

        PillButton(
            tr("Listo", "Done"), Brush.linearGradient(listOf(Pal.Peach, Pal.Pink)), Pal.Dark,
            Modifier.fillMaxWidth(), height = 62.dp, enabled = canSave
        ) {
            if (code != prefs.houseCode || Prefs.normalizeServer(server) != prefs.server) {
                prefs.houseCode = code
                prefs.server = server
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
                tr("Cancelar", "Cancel"), color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape)
                    .clickable(role = SemRole.Button, onClick = onDone).padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
    }
}

/** Auto / Español / English. Al cambiar, se redibuja la pantalla. */
@Composable
private fun LanguagePicker() {
    val ctx = LocalContext.current
    val current = remember { Lang.current(ctx) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("Idioma", "Language"), color = Pal.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        listOf(Lang.AUTO to tr("Auto", "Auto"), "es" to "Español", "en" to "English").forEach { (code, label) ->
            val on = code == current
            Text(
                label, color = if (on) Pal.Dark else Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).background(if (on) Pal.Butter else Pal.Surface2)
                    .clickable(role = SemRole.RadioButton) {
                        if (!on) { Lang.set(ctx, code); (ctx as? android.app.Activity)?.recreate() }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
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


// ---------- Encabezado común ----------

@Composable
private fun Header(name: String, tag: String, tagColor: Color, avatarColor: Color, onEdit: () -> Unit) {
    val connected by AppEvents.connected.collectAsState()
    val ctx = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    if (showQr) { val p = remember { Prefs(ctx) }; InviteDialog(p.houseCode, p.server) { showQr = false } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FaceAvatar(avatarColor, Mood.HAPPY, 46.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(tr("Hola, $name", "Hi, $name"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Color.White, maxLines = 1)
            Chip(tag, tagColor, Pal.Dark, spaced = true)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(
                if (connected) tr("Conectado", "Connected") else tr("Conectando…", "Connecting…"), Color.White.copy(alpha = .14f),
                if (connected) Pal.Mint else Pal.Butter, dot = if (connected) Pal.Mint else Pal.Butter
            )
            Row {
                Text(
                    tr("Invitar", "Invite"), color = Pal.Butter, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button) { showQr = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Text(
                    tr("Cambiar", "Change"), color = Color.White.copy(alpha = .85f), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).clickable(role = SemRole.Button, onClick = onEdit)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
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
                !ok -> tr("No se pudo enviar. ¿Hay internet?", "Couldn't send. Are you online?")
                !audioOk -> tr("El llamado salió, pero sin tu audio.", "The call went out, but without your audio.")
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
            Header(prefs.name, tr("CHEF", "CHEF"), Pal.Butter, Pal.Peach, onEdit)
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
                        .semantics { contentDescription = tr("Avisar que la comida está lista", "Tell everyone dinner is ready") },
                    contentAlignment = Alignment.Center
                ) {
                    PotCharacter(Modifier.width(190.dp).graphicsLayer { translationY = bob }, lid = lid.value)
                }
            }
            VSpace(18)
            AnimatedContent(
                targetState = when { sending -> tr("Avisando…", "Calling…"); justSent -> tr("¡Avisado!", "Called!"); else -> tr("¡Está lista la comida!", "Dinner's ready!") },
                transitionSpec = {
                    (fadeIn(tween(240, easing = EaseOut)) + scaleIn(tween(240, easing = EaseOut), initialScale = .88f))
                        .togetherWith(fadeOut(tween(120, easing = EaseOut)) + scaleOut(tween(120), targetScale = 1.06f))
                },
                label = "title"
            ) { t ->
                Text(t, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.White, textAlign = TextAlign.Center)
            }
            Text(tr("Toca la olla y a todos les suena", "Tap the pot and everyone's phone rings"), fontSize = 15.sp, color = Color.White.copy(alpha = .85f), fontWeight = FontWeight.SemiBold)
        }

        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            error?.let { Chip(it, Color(0xFF45203A), Color(0xFFFFD9E2)) }
            VoiceControl(recorder, voiceVersion) { voiceVersion++ }
            SoonButton(lastSoon)
            CookTodayButtons(prefs, tick)
            MenuCard(prefs, tick)
            EatSummary(prefs, tick)
            key(resumeTick, tick) { PermissionsSection(Role.COOK) }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("¿Quién viene?", "Who's coming?"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, color = Pal.Ink, modifier = Modifier.weight(1f))
                if (lastCall > 0) Chip(tr("Aviso ${formatTime(lastCall)}", "Called ${formatTime(lastCall)}"), Color(0xFF3D2436), Pal.Peach)
            }
            AnswersList(prefs, tick, burst)
            VSpace(4)
            MyScoreCard(myScore, tick)
            ScoresCard(otherScores, tr("Otros cocineros", "Other cooks"))

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Pal.Butter, Pal.Peach))).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Pal.Dark), contentAlignment = Alignment.Center) {
                    Text("+", color = Pal.Butter, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                }
                Text(
                    tr("Suma el widget: mantén presionada la pantalla de inicio → Widgets → ¡A comer!", "Add the widget: long-press your home screen → Widgets → ¡A comer!"),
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
            Header(prefs.name, tr("HAMBRE", "HUNGRY"), Pal.Teal, Pal.Lavender, onEdit)
            VSpace(22)
            HungryBlob(Modifier.width(280.dp).graphicsLayer { translationY = bob })
            VSpace(14)
            Text(
                if (ringing) tr("¡La comida está lista!", "Dinner's ready!") else tr("Esperando la comida…", "Waiting for dinner…"),
                fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.White, textAlign = TextAlign.Center
            )
            Text(
                tr("Te va a sonar aunque estés en silencio", "It will ring even on silent"), fontSize = 15.sp,
                color = Color.White.copy(alpha = .85f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
        }

        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ringing) ReplyButtons { haptic(true); AlarmController.confirm(ctx, it) }
            remember(tick) { Today.pendingAsk(prefs) }?.let { a -> key(a.id) { AskCard(a) } }
            MenuCard(prefs, tick)
            rate?.let { p ->
                key(p.callId) {
                    RateCard(p, onSend = { s, c -> Calls.rate(ctx, p, s, c) }, onSkip = { Calls.skipRating(ctx) })
                }
            }
            key(resumeTick, tick) { PermissionsSection(Role.EATER) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(tr("Suena en silencio y No molestar", "Rings on silent and Do Not Disturb"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark, Modifier.weight(1f)) {
                    Text("!", color = Color(0xFFC93A1E), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                }
                Tile(tr("Para hasta que digas “¡Voy!”", "Stops when you say “Coming!”"), Brush.linearGradient(listOf(Pal.Mint, Pal.Teal)), Pal.Dark, Modifier.weight(1f)) {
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
        ) add(PermItem(tr("Notificaciones", "Notifications"), tr("Para poder avisarte.", "So we can alert you.")) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })

        if (!pm.isIgnoringBatteryOptimizations(pkg)) add(
            PermItem(tr("Batería sin restricciones", "Unrestricted battery"), tr("Para que siga escuchando con la pantalla apagada.", "So it keeps listening with the screen off.")) {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
            }
        )
        if (role == Role.EATER && Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) add(
            PermItem(tr("Pantalla completa", "Full screen"), tr("Para mostrar la alarma con el teléfono bloqueado.", "To show the alarm on the lock screen.")) {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg")))
            }
        )
        if (role == Role.EATER && !nm.isNotificationPolicyAccessGranted) add(
            PermItem(tr("Acceso a No molestar", "Do Not Disturb access"), tr("Para sonar con No molestar activado. Busca \"¡A comer!\" y actívalo.", "To ring with Do Not Disturb on. Find \"¡A comer!\" and turn it on.")) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        )
    }
    if (items.isEmpty()) return

    DarkCard(color = Color(0xFF3A2034)) {
        Text(tr("Falta activar ${items.size} cosa(s)", "${items.size} thing(s) left to turn on"), fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Pal.Pink)
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, fontWeight = FontWeight.ExtraBold, color = Pal.Ink, fontSize = 15.sp)
                    Text(item.desc, color = Pal.Muted, fontSize = 13.sp, lineHeight = 17.sp)
                }
                PillButton(
                    tr("Activar", "Turn on"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark,
                    height = 44.dp, fontSize = 15.sp, modifier = Modifier.width(96.dp)
                ) { runCatching { item.action() } }
            }
        }
    }
}
