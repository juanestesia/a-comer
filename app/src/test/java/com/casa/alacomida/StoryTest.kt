package com.casa.alacomida

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.casa.alacomida.ui.AppTheme
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.MamaChef
import com.casa.alacomida.ui.Nunito
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PotCharacter
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Imagen tipo historia de Instagram (1080×1920) para dar a conocer la app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
class StoryTest {
    @get:Rule val rule = createComposeRule()

    @Test fun historia() {
        rule.setContent { AppTheme { Story() } }
        rule.onRoot().captureRoboImage("../screenshots/historia-instagram.png")
    }
}

private val Dark = Pal.Dark

@Composable
private fun Story() = Box(
    Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFFC59E), Color(0xFFFF9EB5), Color(0xFFC9A8FF))))
) {
    // Burbujas de fondo
    Blob(Pal.Butter.copy(alpha = .55f), 180, (-50).dp, (-40).dp)
    Blob(Color.White.copy(alpha = .22f), 130, 270.dp, 120.dp)
    Blob(Pal.Mint.copy(alpha = .35f), 150, (-60).dp, 470.dp)
    Blob(Pal.Sky.copy(alpha = .35f), 120, 280.dp, 560.dp)

    Column(
        Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 34.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("¡A comer!", fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 48.sp, color = Dark, lineHeight = 50.sp)
        Text(
            "La campana de la cocina,\nen el celular de toda la familia",
            fontFamily = Fredoka, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Dark.copy(alpha = .85f),
            textAlign = TextAlign.Center, lineHeight = 17.sp
        )

        Box(Modifier.fillMaxWidth().height(136.dp)) {
            Box(Modifier.size(128.dp).align(Alignment.Center).offset(x = (-30).dp).background(Color.White.copy(alpha = .35f), CircleShape))
            MamaChef(Modifier.height(132.dp).align(Alignment.Center).offset(x = (-34).dp, y = 4.dp), fury = 2)
            Bubble(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = 14.dp).rotate(8f))
            PotCharacter(Modifier.width(56.dp).align(Alignment.BottomEnd).offset(x = (-6).dp, y = (-4).dp), lid = .5f)
        }

        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Feature("🔔", Pal.Butter, "Suena aunque esté en silencio", "No para hasta que todos responden")
            Feature("🎙", Pal.Coral, "Avisa con tu grito", "Graba 5 segundos y llega a todos")
            Feature("🙋", Pal.Mint, "¿Quién come hoy?", "Cada uno responde con un toque")
            Feature("🍽", Pal.Sky, "Menú del día", "Cuenta qué hay de comer, con foto")
            Feature("📲", Pal.Lavender, "Widget en el inicio", "Avisa sin abrir la app")
        }

    }
}

@Composable
private fun Blob(color: Color, size: Int, x: androidx.compose.ui.unit.Dp, y: androidx.compose.ui.unit.Dp) =
    Box(Modifier.offset(x, y).size(size.dp).background(color, CircleShape))

@Composable
private fun Bubble(modifier: Modifier) = Box(
    modifier.shadow(8.dp, RoundedCornerShape(20.dp), ambientColor = Dark, spotColor = Dark)
        .background(Color.White, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp)
) {
    Text("¡A COMER!!!", fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Pal.Coral)
}

@Composable
private fun Feature(emoji: String, tint: Color, title: String, sub: String) = Row(
    Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(20.dp), ambientColor = Dark.copy(alpha = .3f), spotColor = Dark.copy(alpha = .3f))
        .background(Color.White.copy(alpha = .93f), RoundedCornerShape(20.dp)).padding(horizontal = 9.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.size(32.dp).background(tint, CircleShape), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 16.sp) }
    Spacer(Modifier.width(10.dp))
    Column {
        Text(title, fontFamily = Fredoka, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Dark, lineHeight = 17.sp)
        Text(sub, fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = Dark.copy(alpha = .72f), lineHeight = 13.sp, maxLines = 1)
    }
}
