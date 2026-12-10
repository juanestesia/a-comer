package com.casa.alacomida

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnalyticsTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = RuntimeEnvironment.getApplication()
    private fun sp() = ctx.getSharedPreferences("analitica", Context.MODE_PRIVATE)
    private fun queue() = JSONArray(sp().getString("cola", "[]"))

    @Before fun clean() { sp().edit().clear().commit(); Analytics.init(ctx) }

    @Test fun sinPermisoNoGuardaNada() {
        Analytics.tap("olla")
        assertNull(Analytics.accepted)
        assertEquals(0, queue().length())
    }

    @Test fun alRechazarSeBorraTodo() {
        Analytics.setAccepted(true); Analytics.tap("olla")
        assertEquals(1, queue().length())
        Analytics.setAccepted(false); Analytics.tap("olla")
        assertEquals(0, queue().length())
        assertNull(sp().getString("id", null))
    }

    @Test fun noSaleNadaPersonal() {
        val p = Prefs(ctx).apply { name = "Mama"; houseCode = "secreto-1234" }
        Analytics.setAccepted(true)
        Analytics.houseSet(p, System.currentTimeMillis(), "escrito")
        p.upsertMember("id-papa", "Papa", Role.EATER)
        Analytics.houseGrew(p)
        val s = queue().toString()
        assertEquals(2, queue().length())
        listOf("Mama", "Papa", "secreto", "id-papa", p.deviceId).forEach { assertTrue(it, it !in s) }
        assertEquals(2, queue().getJSONObject(1).getJSONObject("properties").getInt("personas"))
    }

    @Test fun toqueEnNadaSoloFueraDeBotones() {
        Analytics.setAccepted(true)
        rule.setContent {
            Box(Modifier.fillMaxSize().trackDeadTaps()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.size(80.dp).testTag("boton").clickable { })
                    Box(Modifier.size(80.dp).testTag("nada"))
                }
            }
        }
        rule.onNodeWithTag("boton").performClick()
        assertEquals(0, queue().length())
        rule.onNodeWithTag("nada").performClick()
        assertEquals("toque_en_nada", queue().getJSONObject(0).getString("event"))
    }
}
