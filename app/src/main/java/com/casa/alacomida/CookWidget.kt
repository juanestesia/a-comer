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
import java.util.UUID

/** Widget de pantalla de inicio: el cocinero manda el aviso sin abrir la app. */
class CookWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, views(ctx, null)) }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action != ACTION_SEND) return
        val prefs = Prefs(ctx)
        if (!prefs.isConfigured || prefs.role != Role.COOK) return

        val pending = goAsync()
        val callId = UUID.randomUUID().toString().take(8)
        prefs.startCall(callId)
        updateAll(ctx, "Enviando…")
        Ntfy.publish(prefs.houseCode, Msg.build(Msg.CALL, prefs, callId)) { ok ->
            if (ok) {
                updateAll(ctx)
            } else {
                prefs.lastCallTime = 0
                updateAll(ctx, "❌ Sin conexión. Tocá de nuevo")
            }
            AppEvents.bump()
            pending.finish()
        }
    }

    companion object {
        private const val ACTION_SEND = "com.casa.alacomida.SEND_CALL"

        /** Redibuja todos los widgets (al enviar, al llegar confirmaciones o al cambiar de rol). */
        fun updateAll(ctx: Context, statusOverride: String? = null) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CookWidget::class.java))
            if (ids.isEmpty()) return
            val v = views(ctx, statusOverride)
            ids.forEach { mgr.updateAppWidget(it, v) }
        }

        private fun views(ctx: Context, statusOverride: String?): RemoteViews {
            val prefs = Prefs(ctx)
            val isCook = prefs.isConfigured && prefs.role == Role.COOK
            val status = statusOverride ?: when {
                !isCook -> "Solo para quien cocina"
                prefs.lastCallTime == 0L -> "Tocá para avisar"
                else -> {
                    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(prefs.lastCallTime))
                    val who = prefs.confirmations
                    if (who.isEmpty()) "Enviado $time · esperando…" else "Enviado $time\n✅ ${who.joinToString(", ")}"
                }
            }
            val click = if (isCook) {
                PendingIntent.getBroadcast(
                    ctx, 0, Intent(ctx, CookWidget::class.java).setAction(ACTION_SEND),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            } else {
                PendingIntent.getActivity(
                    ctx, 0, Intent(ctx, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }
            return RemoteViews(ctx.packageName, R.layout.widget_cook).apply {
                setTextViewText(R.id.widget_status, status)
                setOnClickPendingIntent(R.id.widget_root, click)
            }
        }
    }
}
