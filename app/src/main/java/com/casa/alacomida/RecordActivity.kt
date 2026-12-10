package com.casa.alacomida

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.casa.alacomida.ui.AppTheme
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PotCharacter
import com.casa.alacomida.ui.rememberHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Se abre desde el botón 🎙 del widget: aparece encima de la pantalla de inicio,
 * graba el grito 5 s, envía el aviso y se cierra sola. Nunca entra a la app.
 */
class RecordActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        if (!prefs.isConfigured || prefs.role != Role.COOK) { finish(); return }
        setContent { AppTheme { WidgetRecordScreen { finish() } } }
    }
}

internal enum class RecState { ASKING, RECORDING, SENDING, DONE, FAILED }

@Composable
private fun WidgetRecordScreen(onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceRecorder(ctx) }
    val progress = remember { Animatable(0f) }
    var state by remember { mutableStateOf(RecState.ASKING) }

    fun send() {
        state = RecState.SENDING
        val audio = recorder.file.takeIf { recorder.hasAudio }
        Calls.call(ctx, audio, from = "widget") { ok, _ ->
            state = if (ok) RecState.DONE else RecState.FAILED
            haptic(ok)
            CookWidget.updateAll(ctx)
        }
    }
    fun stop() {
        if (state != RecState.RECORDING) return
        recorder.stop()
        send()
    }
    fun start() {
        if (recorder.start { scope.launch { stop() } }) {
            state = RecState.RECORDING
            haptic(true)
            scope.launch { progress.animateTo(1f, tween(VoiceRecorder.MAX_MS, easing = LinearEasing)) }
        } else onClose()
    }
    fun cancel() {
        if (state == RecState.RECORDING) recorder.discard()
        onClose()
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else onClose() }
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(state) {
        if (state == RecState.DONE) { delay(1300); onClose() }
        if (state == RecState.FAILED) { delay(2500); onClose() }
    }
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.discard() } }
    BackHandler { cancel() }

    when (state) {
        RecState.ASKING -> Box(Modifier.fillMaxSize())
        RecState.RECORDING -> RecordingOverlay(true, progress.value, onCancel = { cancel() })
        else -> SentCard(state)
    }
}

/** Después de grabar: "Avisando…", "¡Avisado!" o "Sin conexión". */
@Composable
internal fun SentCard(state: RecState) {
    val pop = remember { Animatable(.9f) }
    LaunchedEffect(state) { pop.snapTo(.9f); pop.animateTo(1f, spring(.5f, 500f)) }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .72f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.padding(28.dp).fillMaxWidth().graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(RoundedCornerShape(34.dp)).background(Pal.Surface).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PotCharacter(Modifier.width(130.dp), lid = if (state == RecState.DONE) .6f else 0f)
            Text(
                when (state) {
                    RecState.DONE -> tr("¡Avisado!", "Called!")
                    RecState.FAILED -> tr("No se pudo enviar", "Couldn't send")
                    else -> tr("Avisando…", "Calling…")
                },
                fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Pal.Ink
            )
            Text(
                when (state) {
                    RecState.DONE -> tr("Tu grito va con el aviso", "Your shout went with the call")
                    RecState.FAILED -> tr("¿Hay internet? Prueba de nuevo", "Are you online? Try again")
                    else -> tr("Enviando tu grito a la casa", "Sending your shout to the house")
                },
                color = Pal.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
            )
        }
    }
}
