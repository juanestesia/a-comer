package com.casa.alacomida

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import com.casa.alacomida.ui.ConfettiBurst
import com.casa.alacomida.ui.Chip
import com.casa.alacomida.ui.EaseOut
import com.casa.alacomida.ui.bouncy
import com.casa.alacomida.ui.rememberHaptic
import com.casa.alacomida.ui.rememberReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casa.alacomida.ui.AppTheme
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Glow
import com.casa.alacomida.ui.MamaChef
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.Sparkles
import com.casa.alacomida.ui.Star
import com.casa.alacomida.ui.VSpace
import com.casa.alacomida.ui.glows
import com.casa.alacomida.ui.rememberBob
import com.casa.alacomida.ui.rememberPulse
import com.casa.alacomida.ui.rememberWiggle

/** Pantalla que aparece (incluso con el teléfono bloqueado) mientras suena la alarma. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!AlarmController.isRinging) { finish(); return }

        setContent {
            AppTheme {
                val tick by AppEvents.tick.collectAsState()
                var celebrating by remember { mutableStateOf(false) }
                LaunchedEffect(tick, celebrating) { if (!AlarmController.isRinging && !celebrating) finish() }
                val level = remember(tick) { AlarmController.level }
                AlarmScreen(
                    AlarmController.currentFrom, level,
                    onConfirm = { celebrating = true; AlarmController.confirm(this@AlarmActivity, it) },
                    onDone = { finish() }
                )
            }
        }
    }
}

private val alarmStars = listOf(
    Star(.1f, .2f, 12f, Pal.Butter), Star(.88f, .14f, 9f, Pal.Pink), Star(.9f, .62f, 11f, Pal.Butter),
    Star(.08f, .6f, 8f, Pal.Peach), Star(.2f, .38f, 4f, Pal.Pink, dot = true), Star(.8f, .42f, 4f, Pal.Butter, dot = true),
)

@androidx.compose.runtime.Composable
internal fun AlarmScreen(from: String, level: Int = 0, onConfirm: (Reply) -> Unit, onDone: () -> Unit = {}) {
    val pulse = rememberPulse(900)
    val wiggleRaw = rememberWiggle()
    val bob = rememberBob(14f, 700)
    val haptic = rememberHaptic()
    val ctxForMenu = androidx.compose.ui.platform.LocalContext.current
    val reduce = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    var answered by remember { mutableStateOf<Reply?>(null) }
    val happy = answered != null && answered != Reply.NO
    var burst by remember { mutableIntStateOf(0) }
    val squash = remember { Animatable(0f) }
    val wiggle = if (happy) 0f else wiggleRaw * (1f + .5f * level)
    LaunchedEffect(answered) { if (answered != null) { delay(1200); onDone() } }

    fun confirm(r: Reply) {
        if (answered != null) return
        haptic(true)
        answered = r
        if (r != Reply.NO) burst++
        onConfirm(r)
        if (!reduce) scope.launch { squash.snapTo(0f); squash.animateTo(1f, tween(110, easing = EaseOut)); squash.animateTo(0f, bouncy()) }
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF45182F), Color(0xFF1C1022))))
            .glows(Glow(Pal.Coral, .5f, .5f, .95f, .55f), Glow(Pal.Pink, .05f, .05f, .6f, .35f), Glow(Pal.Peach, .95f, .95f, .6f, .3f))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * .5f)
            listOf(.55f, .72f, .9f).forEachIndexed { i, f ->
                drawCircle(Color.White.copy(alpha = .10f - i * .025f), size.width * f * (1f + .04f * pulse), c, style = Stroke(2.dp.toPx()))
            }
        }
        Sparkles(alarmStars, Modifier.fillMaxSize())

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                tr("${from.uppercase()} TE ESTÁ LLAMANDO", "${from.uppercase()} IS CALLING YOU"), color = Pal.Peach, fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp
            )
            val menu = remember { Today.menu(Prefs(ctxForMenu)) }
            menu?.let {
                VSpace(10)
                Chip("${it.emoji}  " + tr("Hoy hay: ", "Today: ") + it.text.ifBlank { tr("sorpresa", "surprise") }, Color.White.copy(alpha = .14f), Pal.Cream)
            }
            Spacer(Modifier.weight(.6f))
            Box(Modifier.align(Alignment.End).padding(end = 4.dp).rotate(-5f + wiggle * .6f)) {
                Box(Modifier.align(Alignment.BottomStart).offset(x = 40.dp, y = 12.dp).size(28.dp).rotate(45f).background(Pal.Cream, RoundedCornerShape(4.dp)))
                Box(Modifier.background(Pal.Cream, RoundedCornerShape(48.dp)).padding(horizontal = 26.dp, vertical = 14.dp)) {
                    val bubble = when (answered) {
                        Reply.GO -> tr("¡ASÍ ME GUSTA!", "THAT'S MORE LIKE IT!")
                        Reply.FIVE -> tr("¡NI UNO MÁS!", "NOT A MINUTE MORE!")
                        Reply.SAVE -> tr("TE LO GUARDO", "I'LL SAVE YOU SOME")
                        Reply.NO -> tr("¿¡CÓMO QUE NO!?", "WHAT DO YOU MEAN NO?!")
                        null -> listOf(tr("¡¡A COMER!!", "DINNER TIME!!"), tr("¡¡A COMER YA!!", "DINNER, NOW!!"), tr("¡¡ÚLTIMO AVISO!!", "LAST WARNING!!"))[level.coerceIn(0, 2)]
                    }
                    AnimatedContent(
                        targetState = bubble,
                        transitionSpec = {
                            (fadeIn(tween(220, easing = EaseOut)) + scaleIn(bouncy(), initialScale = .7f))
                                .togetherWith(fadeOut(tween(100)))
                        },
                        label = "bubble"
                    ) { t ->
                        Text(
                            t, fontFamily = Fredoka, fontWeight = FontWeight.Bold,
                            fontSize = if (t.length > 16) 26.sp else if (t.length > 12) 30.sp else 40.sp, color = Pal.Dark
                        )
                    }
                }
            }
            Box(contentAlignment = Alignment.Center) {
                MamaChef(
                    Modifier.fillMaxWidth(.82f).graphicsLayer {
                        rotationZ = wiggle
                        translationY = bob
                        // Aplastón elástico al pasar de enojada a feliz
                        scaleX = 1f + .12f * squash.value
                        scaleY = 1f - .12f * squash.value
                        transformOrigin = TransformOrigin(.5f, 1f)
                    },
                    happy = happy, fury = if (answered == Reply.NO) 2 else level
                )
                ConfettiBurst(burst, Modifier.matchParentSize(), count = 14, reach = .6f)
            }
            Spacer(Modifier.weight(1f))
            ReplyButtons(::confirm)
            VSpace(12)
            Text(tr("Sigue sonando hasta que respondas", "It keeps ringing until you answer"), color = Pal.Peach, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}
