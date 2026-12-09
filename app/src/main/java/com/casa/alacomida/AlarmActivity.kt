package com.casa.alacomida

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Pantalla que aparece (incluso con el teléfono bloqueado) mientras suena la alarma. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            val tick by AppEvents.tick.collectAsState()
            LaunchedEffect(tick) { if (!AlarmController.isRinging) finish() }
            Column(
                Modifier.fillMaxSize().background(Color(0xFFE65100)).safeDrawingPadding().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("🍽️", fontSize = 96.sp)
                Spacer(Modifier.height(16.dp))
                Text(
                    "¡La comida está lista!", color = Color.White, fontSize = 34.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 40.sp
                )
                Spacer(Modifier.height(8.dp))
                Text("${AlarmController.currentFrom} te está llamando", color = Color.White, fontSize = 20.sp)
                Spacer(Modifier.height(48.dp))
                Button(
                    onClick = { AlarmController.confirm(this@AlarmActivity); finish() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1B5E20)),
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                ) {
                    Text("✅ Recibido, voy", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
