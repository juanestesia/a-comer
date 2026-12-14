package com.casa.alacomida

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role as SemRole
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casa.alacomida.ui.ChefFace
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.HungryFace
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.pressScale
import com.casa.alacomida.ui.rememberHaptic
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * "¿Qué te toca hoy?" Tiene dos estados:
 * - Diario: dos tarjetas grandes; tocar una entra con ese rol.
 * - Configuración: nombre, casa (crear o unirse), idioma y opciones avanzadas.
 *   Sale la primera vez, al llegar una invitación o con "Cambiar nombre, casa o idioma".
 */
@Composable
internal fun SetupScreen(prefs: Prefs, canCancel: Boolean, invite: Invite.Data? = null, onDone: () -> Unit) {
    val hasHouse = prefs.name.isNotBlank() && Prefs.isValidCode(prefs.houseCode)
    var editing by rememberSaveable { mutableStateOf(!hasHouse || invite != null) }
    if (editing) SetupForm(prefs, invite, canGoBack = hasHouse) { editing = false }
    else RolePicker(prefs, canCancel, onEdit = { Analytics.tap("cambiar_datos"); editing = true }, onDone = onDone)
}

// ---------- Diario: elegir rol con un toque ----------

@Composable
private fun RolePicker(prefs: Prefs, canCancel: Boolean, onEdit: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler(canCancel) { onDone() }
    fun enter(role: Role) {
        if (prefs.role != role) prefs.lastHiTime = 0
        prefs.role = role
        Push.sync(ctx)
        CookWidget.updateAll(ctx)
        onDone()
    }
    Column(
        Modifier.fillMaxSize().background(Pal.Night).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(tr("Hola, ${prefs.name}", "Hi, ${prefs.name}"), fontSize = 18.sp, color = Pal.Muted, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tr("¿Qué te toca hoy?", "What's your role today?"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp, color = Pal.Ink)
        // Estado de la casa: confirma que estás conectado antes de elegir.
        val connected by AppEvents.connected.collectAsState()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (connected) Pal.Mint else Pal.Butter))
            Text(
                (if (connected) tr("Conectado a tu casa", "Connected to your house") else tr("Conectando con tu casa…", "Connecting to your house…")) + " · …" + prefs.houseCode.takeLast(4),
                color = Pal.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            RoleCard(
                tr("Cocino", "I cook"), tr("Aviso cuando la comida está lista", "I call everyone when dinner's ready"),
                Brush.linearGradient(listOf(Pal.Peach, Pal.Coral)),
                onClick = { Analytics.tap("yo_cocino"); enter(Role.COOK) }
            ) { ChefFace(Modifier.width(84.dp)) }
            RoleCard(
                tr("Como", "I eat"), tr("Me avisan cuando está lista", "I get called when it's ready"),
                Brush.linearGradient(listOf(Pal.Mint, Pal.Teal)),
                onClick = { Analytics.tap("yo_como"); enter(Role.EATER) }
            ) { HungryFace(Modifier.width(84.dp)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            if (canCancel) TextAction(tr("Volver", "Back"), onClick = onDone)
            TextAction(tr("Cambiar nombre, casa o idioma", "Change name, house or language"), onClick = onEdit)
        }
    }
}

@Composable
private fun RoleCard(title: String, sub: String, brush: Brush, onClick: () -> Unit, face: @Composable () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 148.dp).pressScale(press, .97f).clip(RoundedCornerShape(30.dp)).background(brush)
            .clickable(press, LocalIndication.current, role = SemRole.Button) { haptic(true); onClick() }
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        face()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 34.sp, color = Pal.Dark)
            Text(sub, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, color = Pal.Dark.copy(alpha = .85f))
        }
    }
}

// ---------- Configuración: nombre, casa e idioma ----------

private enum class HouseMode { KEEP, CREATE, JOIN }

@Composable
private fun SetupForm(prefs: Prefs, invite: Invite.Data?, canGoBack: Boolean, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val hadHouse = Prefs.isValidCode(prefs.houseCode)
    var name by rememberSaveable { mutableStateOf(prefs.name) }
    var mode by rememberSaveable {
        mutableStateOf(when { invite != null -> HouseMode.JOIN; hadHouse -> HouseMode.KEEP; else -> HouseMode.CREATE })
    }
    var newCode by rememberSaveable { mutableStateOf(Prefs.newCode()) }
    var joinCode by rememberSaveable { mutableStateOf(invite?.code ?: "") }
    var server by rememberSaveable { mutableStateOf(invite?.server ?: prefs.server) }
    var advanced by rememberSaveable { mutableStateOf(invite?.server != null || prefs.server != Prefs.DEFAULT_SERVER) }
    var createdAt by rememberSaveable { mutableLongStateOf(0L) }
    var how by rememberSaveable { mutableStateOf(if (invite != null) "enlace" else "escrito") }
    var shareData by remember { mutableStateOf(Analytics.accepted == true) }
    var notice by remember { mutableStateOf(if (invite != null) tr("Invitación cargada.", "Invite loaded.") else null) }
    BackHandler(canGoBack) { onSaved() }

    val code = when (mode) { HouseMode.KEEP -> prefs.houseCode; HouseMode.CREATE -> newCode; HouseMode.JOIN -> joinCode }
    val codeOk = Prefs.isValidCode(code)
    val serverOk = Prefs.isValidServer(server)
    val canSave = name.isNotBlank() && codeOk && serverOk
    fun load(d: Invite.Data?) {
        if (d == null) { notice = tr("No encontré una invitación válida.", "I couldn't find a valid invite."); return }
        joinCode = d.code
        d.server?.let { server = it; advanced = true }
        notice = tr("Invitación cargada.", "Invite loaded.")
    }
    val scan = rememberLauncherForActivityResultCompat { r -> if (r != null) { how = "qr"; load(Invite.parse(r)) } }

    Column(
        Modifier.fillMaxSize().background(Pal.Night).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            if (canGoBack) tr("Tus datos", "Your details") else tr("Empecemos", "Let's start"),
            fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Pal.Ink
        )

        Section(tr("Tu nombre", "Your name")) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(30) }, singleLine = true,
                placeholder = { Text(tr("Ej: Mamá", "e.g. Mom")) },
                supportingText = { Text(tr("Así te verá tu familia", "This is how your family sees you"), fontSize = 14.sp) },
                colors = fieldColors(), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
            )
        }

        Section(tr("Tu casa", "Your house")) {
            if (mode == HouseMode.KEEP) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.Surface).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Casa ", "House ") + "…" + prefs.houseCode.takeLast(4), color = Pal.Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    TextAction(tr("Cambiar de casa", "Change house")) { mode = HouseMode.JOIN }
                }
            } else {
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HouseOption(tr("Crear una casa", "Create a house"), tr("Soy el primero", "I'm the first one"), mode == HouseMode.CREATE, Modifier.weight(1f)) {
                        Analytics.tap("nuevo_codigo"); mode = HouseMode.CREATE; createdAt = System.currentTimeMillis(); how = "escrito"
                    }
                    HouseOption(tr("Unirme", "Join"), tr("Alguien ya la creó", "Someone already made it"), mode == HouseMode.JOIN, Modifier.weight(1f)) {
                        mode = HouseMode.JOIN
                    }
                }
                when (mode) {
                    HouseMode.CREATE -> Hint(tr("Se crea una casa nueva. Después invitas a tu familia desde Casa → Invitar.", "A new house is created. Then invite your family from House → Invite."))
                    else -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            QuietPill(tr("Escanear QR", "Scan QR"), Modifier.weight(1f)) {
                                Analytics.tap("escanear_qr")
                                scan(ScanOptions().setPrompt(tr("Apunta al QR de la casa", "Point at the house QR")).setBeepEnabled(false).setOrientationLocked(true))
                            }
                            QuietPill(tr("Pegar invitación", "Paste invite"), Modifier.weight(1f)) {
                                Analytics.tap("pegar_codigo"); how = "pegado"; load(Invite.fromClipboard(ctx))
                            }
                        }
                        OutlinedTextField(
                            value = joinCode, onValueChange = { joinCode = it.trim(); how = "escrito"; notice = null }, singleLine = true,
                            label = { Text(tr("O escribe el código", "Or type the code")) },
                            isError = joinCode.isNotEmpty() && !Prefs.isValidCode(joinCode),
                            supportingText = if (joinCode.isNotEmpty() && !Prefs.isValidCode(joinCode)) { { Text(tr("Mínimo 8: letras, números, - o _", "At least 8: letters, numbers, - or _"), fontSize = 14.sp) } } else null,
                            colors = fieldColors(), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
                        )
                        notice?.let { Hint(it, Pal.Mint) }
                    }
                }
                if (hadHouse) {
                    Hint(tr("Al guardar dejas tu casa actual y no te llegarán sus avisos.", "When you save, you leave your current house and stop getting its calls."), Color(0xFFFF8A8A))
                    TextAction(tr("Quedarme en mi casa", "Keep my house")) { mode = HouseMode.KEEP; notice = null }
                }
            }
        }

        Section(tr("Idioma", "Language")) { LanguagePicker() }

        TextAction(if (advanced) tr("Ocultar opciones avanzadas", "Hide advanced options") else tr("Opciones avanzadas", "Advanced options")) { advanced = !advanced }
        if (advanced) {
            OutlinedTextField(
                value = server, onValueChange = { server = it.trim() },
                label = { Text(tr("Servidor ntfy", "ntfy server")) }, singleLine = true, isError = !serverOk,
                supportingText = { Text(if (serverOk) tr("Todos en la casa deben usar el mismo servidor", "Everyone in the house must use the same server") else tr("Debe empezar con https://", "Must start with https://"), fontSize = 14.sp) },
                colors = fieldColors(), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = SemRole.Switch) { shareData = !shareData; Analytics.setAccepted(shareData) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Datos de uso anónimos", "Anonymous usage data"), color = Pal.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(tr("Ayudan a mejorar la app. Nunca nombres ni mensajes.", "They help improve the app. Never names or messages."), color = Pal.Muted, fontSize = 14.sp)
                }
                Switch(
                    shareData, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = Pal.Peach, checkedThumbColor = Pal.Dark, uncheckedTrackColor = Pal.Surface2, uncheckedThumbColor = Pal.Muted, uncheckedBorderColor = Pal.Surface2)
                )
            }
        }

        PillButton(
            if (canGoBack) tr("Guardar", "Save") else tr("Continuar", "Continue"),
            SolidColor(Pal.Peach), Pal.Dark, Modifier.fillMaxWidth(), height = 60.dp, enabled = canSave
        ) {
            Analytics.tap("entrar")
            if (code != prefs.houseCode || Prefs.normalizeServer(server) != prefs.server) {
                if (code != prefs.houseCode) Analytics.houseSet(prefs, if (mode == HouseMode.CREATE) createdAt.takeIf { it > 0 } ?: System.currentTimeMillis() else 0L, how)
                prefs.houseCode = code
                prefs.server = server
                prefs.clearMembers()
                prefs.lastHiTime = 0
            }
            if (prefs.name != name.trim()) prefs.lastHiTime = 0
            prefs.name = name.trim()
            Push.sync(ctx)
            CookWidget.updateAll(ctx)
            onSaved()
        }
        if (canGoBack) TextAction(tr("Cancelar", "Cancel"), Modifier.align(Alignment.CenterHorizontally), onClick = onSaved)
    }
}

/** Abre el lector de QR y devuelve el texto leído (o null si se canceló). */
@Composable
private fun rememberLauncherForActivityResultCompat(onResult: (String?) -> Unit): (ScanOptions) -> Unit {
    val l = androidx.activity.compose.rememberLauncherForActivityResult(ScanContract()) { r -> onResult(r.contents) }
    return { l.launch(it) }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Pal.Ink)
        content()
    }
}

@Composable
private fun HouseOption(title: String, sub: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 76.dp).clip(RoundedCornerShape(20.dp)).background(if (selected) Pal.Surface2 else Pal.Surface)
            .border(2.dp, if (selected) Pal.Peach else Color.Transparent, RoundedCornerShape(20.dp))
            .selectable(selected, role = SemRole.RadioButton, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, color = Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
        Text(sub, color = Pal.Muted, fontSize = 14.sp)
    }
}

@Composable
private fun QuietPill(label: String, modifier: Modifier, onClick: () -> Unit) =
    PillButton(label, SolidColor(Pal.Surface2), Pal.Ink, modifier, height = 52.dp, fontSize = 16.sp, onClick = onClick)

@Composable
private fun Hint(text: String, color: Color = Pal.Muted) =
    Text(text, color = color, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = SemRole.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Pal.Muted, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

/** Auto / Español / English. Al cambiar, se redibuja la pantalla. */
@Composable
private fun LanguagePicker() {
    val ctx = LocalContext.current
    val current = remember { Lang.current(ctx) }
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Lang.AUTO to tr("Auto", "Auto"), "es" to "Español", "en" to "English").forEach { (code, label) ->
            val on = code == current
            Box(
                Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) Pal.Ink else Pal.Surface)
                    .selectable(on, role = SemRole.RadioButton) { if (!on) { Lang.set(ctx, code); (ctx as? android.app.Activity)?.recreate() } }
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, color = if (on) Pal.Dark else Pal.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Pal.Peach, unfocusedBorderColor = Pal.Surface2,
    focusedLabelColor = Pal.Peach, unfocusedLabelColor = Pal.Muted,
    focusedTextColor = Pal.Ink, unfocusedTextColor = Pal.Ink, cursorColor = Pal.Peach,
    unfocusedPlaceholderColor = Pal.Muted, focusedPlaceholderColor = Pal.Muted,
    unfocusedSupportingTextColor = Pal.Muted, focusedSupportingTextColor = Pal.Muted,
)
