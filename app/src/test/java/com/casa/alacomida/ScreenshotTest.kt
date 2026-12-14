package com.casa.alacomida

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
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

    /** Primera vez: nombre y casa (crear por defecto). Al continuar, pasa a elegir rol. */
    @Test fun rolAlAbrir() {
        val p = prefs(null, "")
        p.houseCode = ""
        shot("0-rol-al-abrir") { SetupScreen(p, canCancel = false) {} }
        rule.onNodeWithText("Empecemos").assertExists()
        rule.onNodeWithText("Crear una casa").assertExists()
    }

    /** Uso diario: un toque en "Cocino" entra como chef. */
    @Test fun rolUnToque() {
        val p = prefs(Role.EATER, "Mamá")
        var done = false
        AppEvents.connected.value = true
        rule.setContent { AppTheme { SetupScreen(p, canCancel = false) { done = true } } }
        rule.onNodeWithText("Cocino").performClick()
        org.junit.Assert.assertTrue(done)
        org.junit.Assert.assertEquals(Role.COOK, p.role)
    }

    @Config(qualifiers = "w390dp-h844dp-xxhdpi", fontScale = 1.3f)
    @Test fun rolLetraGrande() {
        val p = prefs(Role.COOK, "Mamá")
        shot("22-rol-letra-grande", at = 600) { SetupScreen(p, canCancel = true) {} }
        rule.onNodeWithText("Cambiar nombre, casa o idioma").assertIsDisplayed()
    }

    /** Llega una invitación: abre "Unirme" con el código cargado. */
    @Test fun rolInvitacion() {
        val p = prefs(null, "")
        p.houseCode = ""
        shot("20-unirme", at = 600) { SetupScreen(p, canCancel = false, invite = Invite.Data("alacomida-abcdefgh2345", null)) {} }
        rule.onNodeWithText("Invitación cargada.").assertExists()
    }

    /** Cambiar de casa avisa antes, y "Quedarme en mi casa" no cambia nada. */
    @Test fun rolCambiarCasa() {
        val p = prefs(Role.COOK, "Mamá")
        shot("21-cambiar-casa", at = 600) { SetupScreen(p, canCancel = true) {} }
        rule.onNodeWithText("Cambiar nombre, casa o idioma").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("Cambiar de casa").performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithText("dejas tu casa actual", substring = true).assertExists()
        rule.onRoot().captureRoboImage("../screenshots/21-cambiar-casa.png")
        rule.onNodeWithText("Quedarme en mi casa").performClick()
        rule.onNodeWithText("Guardar").performClick()
        org.junit.Assert.assertEquals("alacomida-k3m9x2p7qr8tfz", p.houseCode)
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
        fun recibe(id: String, type: String, extra: org.json.JSONObject.() -> Unit = {}) {
            val m = org.json.JSONObject().put("t", type).put("from", "d-mama").put("name", "Mamá").put("id", id).put("role", "COOK").apply(extra)
            Inbox.handle(RuntimeEnvironment.getApplication(), p, ch, Crypto.sealText(ch.key, m.toString()), System.currentTimeMillis() / 1000)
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

    /** Sin permisos faltantes, para ver los otros estados del globo. */
    private val none = emptyList<PermItem>()

    private fun mine(p: Prefs, kind: String, code: String, st: SendState, t: Long = System.currentTimeMillis(), extra: String = "") =
        p.put("mine-$kind", org.json.JSONObject().put("c", code).put("cook", "Mamá").put("t", t).put("st", st.name).put("m", "{}").put("x", extra).toString())

    private fun eaterBase(): Prefs {
        val p = prefs(Role.EATER, "Juan")
        Today.saveMenu(RuntimeEnvironment.getApplication(), Menu("🍝", "Fideos con salsa", "Mamá", System.currentTimeMillis(), false))
        p.addRating(Rating("d-mama", "Mamá", "d-pedro", "Pedro", 5, "Riquísimo", "c1", 1))
        p.addRating(Rating("d-papa", "Papá", "d-pedro", "Pedro", 4, "", "c0", 1))
        return p
    }

    @Config(qualifiers = "w390dp-h1200dp-xxhdpi")
    @Test fun comensal() {
        val p = eaterBase()
        p.pendingRate = PendingRate("d-mama", "Mamá", "c2", System.currentTimeMillis() - 1000)
        Today.setPendingAsk(p, Ask("q1", "d-mama", "Mamá", System.currentTimeMillis()))
        shot("3-comensal") { EaterHome(p, 0, 0, none) {} }
        rule.onNodeWithText("¿Comes hoy?").assertExists()
        rule.onNodeWithText("Dar estrellas a Mamá").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("¿Cómo estuvo la comida de Mamá?").assertExists()
    }

    /** Sin permisos, el globo lo dice antes que nada. */
    @Test fun hambrientoPermisos() {
        val p = eaterBase()
        shot("23-hambriento-permisos") { EaterHome(p, 0, 0) {} }
        rule.onNodeWithText("Así no te va a sonar").assertExists()
    }

    @Test fun hambrientoSonando() {
        val p = eaterBase()
        AlarmController.currentCallId = "x1"; AlarmController.currentFrom = "Mamá"
        try {
            shot("24-hambriento-sonando") { EaterHome(p, 0, 0, none) {} }
            rule.onNodeWithText("¡La comida está lista!").assertExists()
        } finally { AlarmController.currentCallId = null; AlarmController.currentFrom = "" }
    }

    /** Después de responder queda a la vista, y "Cambiar" vuelve a abrir la pregunta. */
    @Test fun hambrientoRespondio() {
        val p = eaterBase()
        val now = System.currentTimeMillis()
        p.put("lastRing", org.json.JSONObject().put("id", "c9").put("t", now - 120_000).put("cook", "Mamá").toString())
        mine(p, Mine.ACK, "go", SendState.OK, now - 60_000)
        mine(p, Mine.EAT, "late", SendState.OK, now - 30_000,
            org.json.JSONObject().put("id", "q1").put("cook", "d-mama").put("cookName", "Mamá").put("t", now - 3_600_000).toString())
        shot("25-hambriento-respondio") { val t by AppEvents.tick.collectAsState(); EaterHome(p, t, 0, none) {} }
        rule.onNodeWithText("Le dijiste “¡Voy!” a Mamá").assertExists()
        rule.onNodeWithText("Cambiar").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("¿Comes hoy?").assertExists()
    }

    @Test fun hambrientoFallo() {
        val p = eaterBase()
        mine(p, Mine.ACK, "go", SendState.FAILED)
        shot("26-hambriento-fallo") { EaterHome(p, 0, 0, none) {} }
        rule.onNodeWithText("No se pudo enviar").assertExists()
        rule.onNodeWithText("Reintentar").assertExists()
    }

    @Test fun hambrientoNoRespondio() {
        val p = eaterBase()
        p.put("lastRing", org.json.JSONObject().put("id", "c9").put("t", System.currentTimeMillis() - 600_000).put("cook", "Mamá").toString())
        shot("27-hambriento-no-respondio") { EaterHome(p, 0, 0, none) {} }
        rule.onNodeWithText("Te llamaron a comer").assertExists()
    }

    @Config(qualifiers = "w390dp-h844dp-xxhdpi", fontScale = 1.3f)
    @Test fun hambrientoLetraGrande() {
        val p = eaterBase()
        Today.setPendingAsk(p, Ask("q1", "d-mama", "Mamá", System.currentTimeMillis()))
        shot("28-hambriento-letra-grande") { EaterHome(p, 0, 0, none) {} }
        rule.onNodeWithText("Tarde").assertIsDisplayed()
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
