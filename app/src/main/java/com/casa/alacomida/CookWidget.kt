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
        updateAll(ctx, tr("Enviando…", "Sending…"))
        Calls.call(ctx, null) { ok, _ ->
            if (ok) updateAll(ctx) else updateAll(ctx, tr("❌ Sin conexión. Toca de nuevo", "❌ Offline. Tap again"))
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
                !isCook -> tr("Solo para quien cocina", "Only for the cook")
                prefs.lastCallTime == 0L -> tr("Toca para avisar", "Tap to call")
                else -> {
                    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(prefs.lastCallTime))
                    val who = prefs.answers
                    if (who.isEmpty()) tr("Enviado $time · esperando…", "Sent $time · waiting…")
                    else tr("Enviado $time\n", "Sent $time\n") + who.joinToString(", ") { "${it.name}: ${it.reply.status.lowercase()}" }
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
                setTextViewText(R.id.widget_title, tr("¡Está lista!", "Dinner's ready!"))
                setOnClickPendingIntent(R.id.widget_root, click)
            }
        }
    }
}
