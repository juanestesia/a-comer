package com.casa.alacomida

import androidx.compose.foundation.layout.Box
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

    private fun shot(file: String, at: Long = 1500, content: @Composable () -> Unit) {
        AppEvents.connected.value = true
        rule.mainClock.autoAdvance = false
        rule.setContent { AppTheme { Surface(Modifier.fillMaxSize(), color = Pal.Night) { content() } } }
        rule.mainClock.advanceTimeBy(at)
        rule.onRoot().captureRoboImage("../screenshots/$file.png")
    }

    @Test fun rol() {
        val p = prefs(Role.COOK, "Mamá")
        shot("1-rol") { SetupScreen(p, canCancel = false) {} }
    }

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

    @Test fun cookEnglish() {
        val p = prefs(Role.COOK, "Mom", en = true)
        p.upsertMember("d-juan", "Juan", Role.EATER)
        p.startCall("abc12345"); p.addAnswer("Juan", Reply.SAVE)
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍕", "Homemade pizza", "Mom", System.currentTimeMillis(), false))
        shot("7-cook-en") { CookHome(p, 0, 0) {} }
    }

    @Test fun rolAlAbrir() {
        val p = prefs(Role.COOK, "Mamá")
        shot("0-rol-al-abrir") { SetupScreen(p, canCancel = false) {} }
    }

    @Test fun chefCompacto() {
        val p = prefs(Role.COOK, "Mamá")
        listOf("Juan", "Pedro", "Sofi", "Abuela").forEach { p.upsertMember("d-" + it, it, Role.EATER) }
        p.upsertMember("d-papa", "Papá", Role.COOK)
        p.startCall("abc12345"); p.addAnswer("Juan", Reply.GO); p.addAnswer("Pedro", Reply.FIVE)
        p.addRating(Rating(p.deviceId, "Mamá", "d-juan", "Juan", 5, "Rico", "c1", 1))
        p.addRating(Rating(p.deviceId, "Mamá", "d-pedro", "Pedro", 4, "", "c1", 2))
        p.put("myAsk", org.json.JSONObject().put("id", "q1").put("t", System.currentTimeMillis()).toString())
        Today.addEatAnswer(p, "Juan", Eat.YES); Today.addEatAnswer(p, "Sofi", Eat.LATE); Today.addEatAnswer(p, "Abuela", Eat.NO)
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍝", "Fideos con salsa", "Mamá", System.currentTimeMillis(), false))
        shot("9-chef-compacto") { CookHome(p, 0, 0) {} }
    }

    @Test fun chefCompactoSinAvisar() {
        val p = prefs(Role.COOK, "Mamá")
        listOf("Juan", "Pedro", "Sofi").forEach { p.upsertMember("d-" + it, it, Role.EATER) }
        shot("10-chef-compacto-inicio", at = 600) { CookHome(p, 0, 0) {} }
        rule.mainClock.advanceTimeBy(780)
        rule.onRoot().captureRoboImage("../screenshots/11-chef-compacto-toque.png")
    }

    @Test fun grabando() {
        prefs(Role.COOK, "Mamá")
        shot("13-grabando") { RecordingOverlay(true, .4f, onCancel = {}) }
    }

    /** Doble toque en la olla: sale sin voz y hay 3 s para deshacer. Deshacer no envía nada. */
    @Test fun ollaDeshacer() {
        val p = prefs(Role.COOK, "Mamá")
        listOf("Juan", "Pedro", "Sofi").forEach { p.upsertMember("d-" + it, it, Role.EATER) }
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        shot("16-chef-grabando", at = 600) { CookHome(p, 0, 0) {} }
        rule.onNodeWithText("¡A comer!").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("Cancelar").assertExists()
        rule.onRoot().captureRoboImage("../screenshots/16-chef-grabando.png")
        rule.onNodeWithText("Grabando…").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("Deshacer").assertExists()
        rule.onNodeWithText("Sin voz").assertExists()
        rule.onRoot().captureRoboImage("../screenshots/17-chef-deshacer.png")
        rule.onNodeWithText("Deshacer").performClick()
        rule.mainClock.advanceTimeBy(4000)
        rule.onNodeWithText("¡A comer!").assertExists()
        org.junit.Assert.assertEquals(0L, p.lastCallTime)
    }

    /** Letra grande del sistema (130 %): nada se corta y la olla crece. */
    @Config(qualifiers = "w390dp-h844dp-xxhdpi", fontScale = 1.3f)
    @Test fun chefLetraGrande() {
        val p = prefs(Role.COOK, "Mamá")
        listOf("Juan", "Pedro", "Sofi", "Abuela").forEach { p.upsertMember("d-" + it, it, Role.EATER) }
        p.startCall("abc12345"); p.addAnswer("Juan", Reply.GO); p.addAnswer("Pedro", Reply.FIVE)
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍝", "Fideos con salsa", "Mamá", System.currentTimeMillis(), false))
        shot("19-chef-letra-grande") { CookHome(p, 0, 0) {} }
    }

    /** Salir de la app: grabando no avisa; con la cuenta corriendo, avisa de inmediato. */
    @Test fun salirDeLaApp() {
        val p = prefs(Role.COOK, "Mamá")
        p.server = "http://127.0.0.1:1" // sin red real
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val owner = object : androidx.lifecycle.LifecycleOwner {
            val registry = androidx.lifecycle.LifecycleRegistry.createUnsafe(this)
            override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
        }
        fun salir() = rule.runOnUiThread {
            owner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
            owner.registry.currentState = androidx.lifecycle.Lifecycle.State.CREATED
        }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLifecycleOwner provides owner) {
                AppTheme { CookHome(p, 0, 0) {} }
            }
        }
        rule.mainClock.advanceTimeBy(600)

        rule.onNodeWithText("¡A comer!").performClick()
        rule.mainClock.advanceTimeBy(400)
        salir()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("No se avisó", substring = true).assertExists()
        org.junit.Assert.assertEquals(0L, p.lastCallTime)

        rule.onNodeWithText("¡A comer!").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("Grabando…").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("Deshacer").assertExists()
        salir()
        org.junit.Assert.assertNotEquals(0L, p.lastCallTime)
    }

    @Test fun casa() {
        val p = prefs(Role.COOK, "Mamá")
        p.upsertMember("d-juan", "Juan", Role.EATER)
        shot("18-chef-un-hambriento", at = 600) { CookHome(p, 0, 0) {} }
        rule.onNodeWithText("Casa").performClick()
        rule.mainClock.advanceTimeBy(800)
        rule.onNodeWithText("Invitar").assertExists()
        rule.onNodeWithText("Widget").assertExists()
    }

    @Test fun widgetAvisado() {
        prefs(Role.COOK, "Mamá")
        shot("15-widget-avisado") { SentCard(RecState.DONE) }
    }

    /** Papá es chef, pero hoy cocina mamá: le llegan la pregunta y el llamado, salvo que no venga. */
    @Test fun otroChefTambienRecibe() {
        val p = prefs(Role.COOK, "Papá")
        val ch = Channel.of(p)
        val s = org.robolectric.Robolectric.buildService(ListenerService::class.java).get()
        fun recibe(id: String, type: String, extra: org.json.JSONObject.() -> Unit = {}) {
            val m = org.json.JSONObject().put("t", type).put("from", "d-mama").put("name", "Mamá").put("id", id).put("role", "COOK").apply(extra)
            s.handleLine(p, ch, org.json.JSONObject().put("event", "message").put("id", "m$id")
                .put("time", System.currentTimeMillis() / 1000).put("message", Crypto.sealText(ch.key, m.toString())).toString())
        }
        recibe("q9", Msg.ASK)
        org.junit.Assert.assertEquals("q9", Today.pendingAsk(p)?.id)
        recibe("c8", Msg.CALL) { put("skip", org.json.JSONArray(listOf("Papá"))) }
        org.junit.Assert.assertEquals("", p.lastCallerId)
        recibe("c9", Msg.CALL)
        org.junit.Assert.assertEquals("d-mama", p.lastCallerId)
        org.junit.Assert.assertEquals("c9", p.lastAlarmCallId)
        AlarmController.confirm(RuntimeEnvironment.getApplication(), Reply.NO)
    }

    @Test fun chefPreguntado() {
        val p = prefs(Role.COOK, "Papá")
        p.upsertMember("d-mama", "Mamá", Role.COOK)
        Today.setPendingAsk(p, Ask("q9", "d-mama", "Mamá", System.currentTimeMillis()))
        AppEvents.connected.value = true
        rule.mainClock.autoAdvance = false
        rule.setContent { AppTheme { CookHome(p, 0, 0) {} } }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("¿Comes hoy?").assertExists()
    }

    @Test fun chefMarcaQuienNoViene() {
        val p = prefs(Role.COOK, "Mamá")
        Today.toggle(p, "Pedro")
        org.junit.Assert.assertEquals(listOf("Pedro"), Today.skipped(p))
        Today.toggle(p, "Pedro")
        org.junit.Assert.assertEquals(emptyList<String>(), Today.skipped(p))
    }

    @Test fun limpiezaAutomatica() {
        val app = RuntimeEnvironment.getApplication()
        val p = prefs(Role.COOK, "Mamá")
        p.startCall("viejo"); p.addAnswer("Juan", Reply.GO)
        Today.saveMenu(app, Menu("🍝", "Fideos", "Mamá", System.currentTimeMillis(), false))
        val now = System.currentTimeMillis()
        org.junit.Assert.assertFalse(Today.cleanIfStale(app, now + 60_000))
        org.junit.Assert.assertTrue(Today.cleanIfStale(app, now + Today.STALE_MS + 1))
        org.junit.Assert.assertTrue(p.answers.isEmpty())
        org.junit.Assert.assertEquals(0L, p.lastCallTime)
        org.junit.Assert.assertNull(Today.menu(p))
    }

    @Config(qualifiers = "w390dp-h844dp-xxhdpi")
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
