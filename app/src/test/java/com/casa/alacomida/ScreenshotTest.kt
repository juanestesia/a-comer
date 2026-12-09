package com.casa.alacomida

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.casa.alacomida.ui.AppTheme
import com.casa.alacomida.ui.Pal
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Genera capturas PNG de las pantallas en /screenshots (./gradlew testDebugUnitTest). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @org.junit.Before fun spanishByDefault() = Lang.set(RuntimeEnvironment.getApplication(), "es")

    private fun prefs(role: Role?, name: String, en: Boolean = false) = Prefs(RuntimeEnvironment.getApplication()).apply {
        Lang.set(RuntimeEnvironment.getApplication(), if (en) "en" else "es")
        this.name = name
        this.role = role
        houseCode = "alacomida-k3m9x2p7qr8tfz"
    }

    private fun shot(file: String, content: @Composable () -> Unit) {
        AppEvents.connected.value = true
        rule.mainClock.autoAdvance = false
        rule.setContent { AppTheme { Surface(Modifier.fillMaxSize(), color = Pal.Night) { content() } } }
        rule.mainClock.advanceTimeBy(1500)
        rule.onRoot().captureRoboImage("../screenshots/$file.png")
    }

    @Test fun rol() {
        val p = prefs(Role.COOK, "Mamá")
        shot("1-rol") { SetupScreen(p, canCancel = false) {} }
    }

    @Config(qualifiers = "w390dp-h2400dp-xxhdpi")
    @Test fun cocinero() {
        val p = prefs(Role.COOK, "Mamá")
        p.upsertMember("d-juan", "Juan", Role.EATER); p.upsertMember("d-pedro", "Pedro", Role.EATER); p.upsertMember("d-sofi", "Sofi", Role.EATER)
        p.startCall("abc12345"); p.addAnswer("Juan", Reply.GO); p.addAnswer("Pedro", Reply.FIVE)
        p.addRating(Rating(p.deviceId, "Mamá", "d-juan", "Juan", 5, "Las mejores milanesas del mundo", "c1", 1))
        p.addRating(Rating(p.deviceId, "Mamá", "d-pedro", "Pedro", 4, "Faltó sal, pero rica", "c1", 2))
        p.put("myAsk", org.json.JSONObject().put("id", "q1").put("t", System.currentTimeMillis()).toString())
        Today.addEatAnswer(p, "Juan", Eat.YES); Today.addEatAnswer(p, "Sofi", Eat.LATE)
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍝", "Fideos con salsa", "Mamá", System.currentTimeMillis(), false))
        shot("2-cocinero") { CookHome(p, 0, 0) {} }
    }

    @Config(qualifiers = "w390dp-h1900dp-xxhdpi")
    @Test fun cookEnglish() {
        val p = prefs(Role.COOK, "Mom", en = true)
        p.upsertMember("d-juan", "Juan", Role.EATER)
        p.startCall("abc12345"); p.addAnswer("Juan", Reply.SAVE)
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍕", "Homemade pizza", "Mom", System.currentTimeMillis(), false))
        shot("7-cook-en") { CookHome(p, 0, 0) {} }
    }

    @Test fun alarmEnglish() {
        prefs(Role.EATER, "Juan", en = true)
        shot("8-alarm-en") { AlarmScreen("Mom", level = 1, onConfirm = {}) }
    }

    @Config(qualifiers = "w390dp-h2300dp-xxhdpi")
    @Test fun comensal() {
        val p = prefs(Role.EATER, "Juan")
        p.pendingRate = PendingRate("d-mama", "Mamá", "c2", System.currentTimeMillis() - 1000)
        Today.setPendingAsk(p, Ask("q1", "d-mama", "Mamá", System.currentTimeMillis()))
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍝", "Fideos con salsa", "Mamá", System.currentTimeMillis(), false))
        p.addRating(Rating("d-mama", "Mamá", "d-pedro", "Pedro", 5, "Riquísimo", "c1", 1))
        p.addRating(Rating("d-papa", "Papá", "d-pedro", "Pedro", 4, "", "c0", 1))
        shot("3-comensal") { EaterHome(p, 0, 0) {} }
    }

    @Test fun alarma() {
        shot("4-alarma") { AlarmScreen("Mamá", onConfirm = {}) }
    }

    @Test fun alarmaFuriosa() {
        shot("6-alarma-furiosa") { AlarmScreen("Mamá", level = 2, onConfirm = {}) }
    }

    @Test fun alarmaFeliz() {
        shot("5-alarma-confirmada") { AlarmScreen("Mamá", onConfirm = {}) }
        rule.onNodeWithText("¡Voy!").performClick()
        rule.mainClock.advanceTimeBy(260)
        rule.onRoot().captureRoboImage("../screenshots/5-alarma-confirmada.png")
    }
}
