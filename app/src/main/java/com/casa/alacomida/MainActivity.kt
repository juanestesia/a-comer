package com.casa.alacomida

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.saveable.rememberSaveable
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
        Analytics.opened()
        Today.cleanIfStale(this)
        Notifs.ensureChannels(this)
        Push.sync(this)
        CookWidget.updateAll(this)
        resumeTick.intValue++
    }
}

@Composable
private fun AppRoot(resumeTick: Int, invite: Invite.Data?, onInviteUsed: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    // Al abrir la app siempre se muestra "¿Qué te toca hoy?". Es saveable para que
    // al cambiar el idioma (la actividad se recrea) no salte a la pantalla del rol.
    var editing by rememberSaveable { mutableStateOf(true) }
    var fromMenu by rememberSaveable { mutableStateOf(false) }
    val tick by AppEvents.tick.collectAsState()
    LaunchedEffect(invite) { if (invite != null) editing = true }

    val setup = editing || prefs.role == null || !prefs.isConfigured
    var askData by remember { mutableStateOf(Analytics.accepted == null) }
    if (askData) AnalyticsDialog { askData = false }
    val screen = if (setup) "inicio" else if (prefs.role == Role.COOK) "chef" else "hambriento"
    LaunchedEffect(screen, resumeTick, askData) { if (!askData) Analytics.screen(screen) }

    Box(Modifier.fillMaxSize().trackDeadTaps()) {
    if (setup) {
        key(invite) {
            SetupScreen(
                prefs, canCancel = fromMenu && prefs.isConfigured, invite = invite,
                onDone = { onInviteUsed(); editing = false; fromMenu = false }
            )
        }
    } else when (prefs.role) {
        Role.COOK -> CookHome(prefs, tick, resumeTick, onEdit = { fromMenu = true; editing = true })
        else -> EaterHome(prefs, tick, resumeTick, onEdit = { fromMenu = true; editing = true })
    }
    }
}

// ---------- Permisos ----------

internal class PermItem(val title: String, val desc: String, val action: () -> Unit)

/** Lo que falta activar para que la app funcione bien. */
@Composable
internal fun rememberPermItems(): List<PermItem> {
    val ctx = LocalContext.current
    val pkg = ctx.packageName
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { AppEvents.bump() }

    val items = buildList {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) add(PermItem(tr("Notificaciones", "Notifications"), tr("Para poder avisarte.", "So we can alert you.")) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) })

        if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) add(
            PermItem(tr("Pantalla completa", "Full screen"), tr("Para mostrar la alarma con el teléfono bloqueado.", "To show the alarm on the lock screen.")) {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$pkg")))
            }
        )
    }
    return items
}

@Composable
internal fun PermissionsCard(items: List<PermItem>) {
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
