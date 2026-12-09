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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Orange = Color(0xFFE65100)

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFFFFB74D))
            else lightColorScheme(primary = Orange)
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize()) { AppRoot(resumeTick.intValue) }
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
    } else {
        HomeScreen(prefs, resumeTick, tick, onEdit = { editing = true })
    }
}

// ---------- Configuración ----------

@Composable
private fun SetupScreen(prefs: Prefs, canCancel: Boolean, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(prefs.name) }
    var role by remember { mutableStateOf(prefs.role) }
    var code by remember { mutableStateOf(prefs.houseCode) }
    val codeOk = Prefs.isValidCode(code)

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("¡A comer! 🍽️", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = name, onValueChange = { name = it.take(30) },
            label = { Text("Tu nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )

        Text("¿Qué hacés?", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoleCard("👩‍🍳", "Cocino", "Aviso cuando está lista", role == Role.COOK, Modifier.weight(1f)) { role = Role.COOK }
            RoleCard("🍽️", "Como", "Me suena la alarma", role == Role.EATER, Modifier.weight(1f)) { role = Role.EATER }
        }

        Text("Código de la casa", style = MaterialTheme.typography.titleMedium)
        Text(
            "Todos tienen que usar el mismo código. Una persona lo genera y se lo comparte a los demás (por WhatsApp, por ejemplo).",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = code, onValueChange = { code = it.trim() },
            label = { Text("Código") }, singleLine = true,
            isError = code.isNotEmpty() && !codeOk,
            supportingText = { if (code.isNotEmpty() && !codeOk) Text("Mínimo 8 caracteres: letras, números, - o _") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { code = Prefs.newCode() }) { Text("Generar código") }
            OutlinedButton(onClick = { shareCode(ctx, code) }, enabled = codeOk) { Text("Compartir") }
        }

        Button(
            onClick = {
                if (code != prefs.houseCode) {
                    prefs.houseCode = code
                    prefs.lastMessageId = null
                }
                prefs.name = name.trim()
                prefs.role = role
                ListenerService.start(ctx, restart = true)
                CookWidget.updateAll(ctx)
                onDone()
            },
            enabled = name.isNotBlank() && role != null && codeOk,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text("Guardar", fontSize = 18.sp) }

        if (canCancel) TextButton(onClick = onDone) { Text("Cancelar") }
    }
}

@Composable
private fun RoleCard(emoji: String, title: String, subtitle: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 40.sp)
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

private fun shareCode(ctx: Context, code: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, code)
    ctx.startActivity(Intent.createChooser(send, "Compartir código"))
}

// ---------- Pantalla principal ----------

@Composable
private fun HomeScreen(prefs: Prefs, resumeTick: Int, tick: Long, onEdit: () -> Unit) {
    val connected by AppEvents.connected.collectAsState()
    val role = prefs.role ?: return

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hola, ${prefs.name}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(if (role == Role.COOK) "Cocinás vos 👩‍🍳" else "Comés vos 🍽️")
            }
            TextButton(onClick = onEdit) { Text("Cambiar") }
        }
        Text(if (connected) "🟢 Conectado" else "🟠 Conectando…", style = MaterialTheme.typography.bodyMedium)

        key(resumeTick, tick) { PermissionsSection(role) }

        if (role == Role.COOK) CookPanel(prefs, tick) else EaterPanel(tick)
    }
}

@Composable
private fun CookPanel(prefs: Prefs, tick: Long) {
    val ctx = LocalContext.current
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val confirmations = remember(tick, sending) { prefs.confirmations }
    val lastCall = remember(tick, sending) { prefs.lastCallTime }

    Button(
        onClick = {
            sending = true
            error = null
            val callId = UUID.randomUUID().toString().take(8)
            prefs.startCall(callId)
            Ntfy.publish(prefs.houseCode, Msg.build(Msg.CALL, prefs, callId), retries = 1) { ok ->
                sending = false
                if (!ok) {
                    prefs.lastCallTime = 0
                    error = "❌ No se pudo enviar. ¿Hay internet?"
                }
                CookWidget.updateAll(ctx)
                AppEvents.bump()
            }
        },
        enabled = !sending,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Orange, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().aspectRatio(1f).padding(16.dp)
    ) {
        Text(
            if (sending) "Enviando…" else "🍽️\n¡Está lista\nla comida!",
            fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 38.sp
        )
    }

    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    Text(
        "💡 Tip: mantené apretada la pantalla de inicio → Widgets → \"¡A comer!\" para avisar sin abrir la app.",
        style = MaterialTheme.typography.bodySmall
    )

    if (lastCall > 0) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Aviso enviado a las ${formatTime(lastCall)}", style = MaterialTheme.typography.titleMedium)
                if (confirmations.isEmpty()) Text("Esperando que confirmen…")
                confirmations.forEach { Text("✅ $it recibió el llamado") }
            }
        }
    }
}

@Composable
private fun EaterPanel(tick: Long) {
    val ctx = LocalContext.current
    val ringing = remember(tick) { AlarmController.isRinging }

    if (ringing) {
        Button(
            onClick = { AlarmController.confirm(ctx) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32), contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(96.dp)
        ) { Text("✅ Recibido, voy", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
    } else {
        Card(Modifier.fillMaxWidth()) {
            Text(
                "😌 Tranqui. Cuando la comida esté lista te va a sonar la alarma, aunque el teléfono esté en silencio. Sigue sonando hasta que toques \"Recibido\".",
                modifier = Modifier.padding(16.dp)
            )
        }
        OutlinedButton(
            onClick = {
                AlarmController.start(ctx, "Prueba", "test", test = true)
                ctx.startActivity(Intent(ctx, AlarmActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("🔔 Probar alarma") }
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
            PermItem("Pantalla completa", "Para mostrar la alarma con el teléfono bloqueado.") {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg")))
            }
        )
        if (role == Role.EATER && !nm.isNotificationPolicyAccessGranted) add(
            PermItem("Acceso a No molestar", "Para sonar aunque esté activado No molestar. Buscá \"¡A comer!\" y activalo.") {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
        )
    }
    if (items.isEmpty()) return

    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("⚠️ Falta activar ${items.size} cosa(s)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.Bold)
                        Text(item.desc, style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { runCatching { item.action() } }) { Text("Activar") }
                }
            }
        }
    }
}
