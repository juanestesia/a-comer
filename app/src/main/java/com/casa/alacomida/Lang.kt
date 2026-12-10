package com.casa.alacomida

import android.app.Application
import android.content.Context
import java.util.Locale

/**
 * Idioma de la app: "auto" (el del teléfono), "es" o "en".
 * Textos con [tr]: tr("Hola", "Hi"). Si el teléfono no está en español, "auto" usa inglés.
 */
object Lang {
    const val AUTO = "auto"
    @Volatile var isEn = false
        private set
    val locale: Locale get() = if (isEn) Locale.ENGLISH else Locale("es")

    fun init(c: Context) {
        val choice = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO
        isEn = when (choice) {
            "en" -> true
            "es" -> false
            else -> Locale.getDefault().language != "es"
        }
    }

    fun current(c: Context) = c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString("lang", AUTO) ?: AUTO

    fun set(c: Context, choice: String) {
        c.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putString("lang", choice).commit()
        init(c)
        Notifs.ensureChannels(c)
        CookWidget.updateAll(c)
    }
}

fun tr(es: String, en: String) = if (Lang.isEn) en else es

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        Analytics.init(this)
    }
}
