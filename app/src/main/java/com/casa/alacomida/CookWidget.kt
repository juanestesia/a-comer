package com.casa.alacomida

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Widget chico (1x1): solo "¡A comer!". */
class CookWidget : BaseCookWidget() {
    override val layout = R.layout.widget_cook
    override val hasSoon = false

    companion object {
        /** Redibuja los dos widgets (al enviar, al llegar respuestas o al cambiar de rol). */
        fun updateAll(ctx: Context, callStatus: String? = null, soonStatus: String? = null) {
            val mgr = AppWidgetManager.getInstance(ctx)
            listOf(CookWidget(), CookDuoWidget()).forEach { w ->
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, w.javaClass))
                if (ids.isNotEmpty()) { val v = w.views(ctx, callStatus, soonStatus); ids.forEach { mgr.updateAppWidget(it, v) } }
            }
        }
    }
}

/** Widget grande (3x1): "¡A comer!", grito y "Falta 10 min". */
class CookDuoWidget : BaseCookWidget() {
    override val layout = R.layout.widget_duo
    override val hasSoon = true
}

abstract class BaseCookWidget : AppWidgetProvider() {
    abstract val layout: Int
    abstract val hasSoon: Boolean

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = views(ctx, null, null)
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        val action = intent.action
        if (action != ACTION_SEND && action != ACTION_SOON) return
        val prefs = Prefs(ctx)
        if (!prefs.isConfigured || prefs.role != Role.COOK) return
        val pending = goAsync()
        val offline = tr("Sin red", "Offline")
        if (action == ACTION_SEND) {
            CookWidget.updateAll(ctx, callStatus = tr("Enviando…", "Sending…"))
            Calls.call(ctx, null) { ok, _ -> CookWidget.updateAll(ctx, callStatus = if (ok) null else offline); pending.finish() }
        } else {
            CookWidget.updateAll(ctx, soonStatus = tr("Enviando…", "Sending…"))
            Calls.soon(ctx) { ok -> CookWidget.updateAll(ctx, soonStatus = if (ok) null else offline); pending.finish() }
        }
    }

    fun views(ctx: Context, callStatus: String?, soonStatus: String?): RemoteViews {
        val prefs = Prefs(ctx)
        val isCook = prefs.isConfigured && prefs.role == Role.COOK
        val now = System.currentTimeMillis()
        fun hhmm(t: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))
        val call = callStatus ?: when {
            prefs.lastCallTime > 0 && now - prefs.lastCallTime < 10 * 60_000 -> "✓ " + hhmm(prefs.lastCallTime)
            else -> tr("¡A comer!", "Dinner!")
        }
        val soon = soonStatus ?: when {
            prefs.lastSoonTime > 0 && now - prefs.lastSoonTime < 10 * 60_000 -> "✓ " + hhmm(prefs.lastSoonTime)
            else -> tr("Falta 10 min", "10 min left")
        }
        val openApp = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun action(a: String, code: Int) = if (!isCook) openApp else PendingIntent.getBroadcast(
            ctx, code, Intent(ctx, javaClass).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return RemoteViews(ctx.packageName, layout).apply {
            setTextViewText(R.id.label_call, call)
            setOnClickPendingIntent(R.id.btn_call, action(ACTION_SEND, 1))
            if (hasSoon) {
                setTextViewText(R.id.label_soon, soon)
                setOnClickPendingIntent(R.id.btn_soon, action(ACTION_SOON, 2))
                setTextViewText(R.id.label_shout, tr("Grita y avisa", "Shout"))
                setOnClickPendingIntent(
                    R.id.btn_shout,
                    if (!isCook) openApp else PendingIntent.getActivity(
                        ctx, 3, Intent(ctx, RecordActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_SEND = "com.casa.alacomida.SEND_CALL"
        const val ACTION_SOON = "com.casa.alacomida.SEND_SOON"
    }
}
