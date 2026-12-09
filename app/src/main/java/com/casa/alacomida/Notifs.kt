package com.casa.alacomida

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

object Notifs {
    const val ID_SERVICE = 1
    private const val ID_ALARM = 2
    private const val CH_SERVICE = "servicio"
    private const val CH_ALARM = "alarma"
    private const val CH_ALARM_DND = "alarma_dnd"
    private const val CH_CONFIRM = "confirmaciones"
    private const val CH_SOON = "falta_poco"
    private const val CH_RATE = "puntuacion"
    private const val ID_SOON = 3
    private const val ID_RATE = 4
    private const val ID_NO_ANSWER = 5

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    /** Si nos dieron acceso a "No molestar", usamos un canal que lo atraviesa. */
    private fun alarmChannel(c: Context) =
        if (nm(c).isNotificationPolicyAccessGranted) CH_ALARM_DND else CH_ALARM

    fun ensureChannels(c: Context) {
        val nm = nm(c)
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, "Conexión activa", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Notificación fija mientras la app escucha avisos"
                setShowBadge(false)
            }
        )
        val alarmId = alarmChannel(c)
        nm.createNotificationChannel(
            NotificationChannel(alarmId, "Alarma de comida", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // el sonido lo reproduce AlarmController
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
        )
        if (alarmId == CH_ALARM_DND) nm.deleteNotificationChannel(CH_ALARM)
        nm.createNotificationChannel(
            NotificationChannel(CH_CONFIRM, "Respuestas y estrellas", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SOON, "Falta poco", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Aviso suave antes de la comida (respeta el silencio)"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RATE, "¿Cómo estuvo la comida?", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openApp(c: Context) = PendingIntent.getActivity(
        c, 10, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun serviceNotification(c: Context, prefs: Prefs): Notification =
        NotificationCompat.Builder(c, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (prefs.role == Role.COOK) "Atento a confirmaciones" else "Esperando que esté la comida")
            .setContentText("¡A comer! está conectado")
            .setOngoing(true)
            .setContentIntent(openApp(c))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()

    fun showAlarm(c: Context, from: String) {
        Notifs.ensureChannels(c)
        val full = PendingIntent.getActivity(
            c, 11, Intent(c, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        fun ack(r: Reply, req: Int) = PendingIntent.getBroadcast(
            c, req, Intent(c, AckReceiver::class.java).putExtra(AckReceiver.EXTRA_REPLY, r.code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, alarmChannel(c))
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("🍽️ ¡La comida está lista!")
            .setContentText("$from te está llamando")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, Reply.GO.button, ack(Reply.GO, 12))
            .addAction(0, Reply.FIVE.button, ack(Reply.FIVE, 13))
            .addAction(0, Reply.NO.button, ack(Reply.NO, 14))
            .build()
        runCatching { nm(c).notify(ID_ALARM, n) }
    }

    fun cancelAlarm(c: Context) = nm(c).cancel(ID_ALARM)

    fun showConfirmation(c: Context, who: String, reply: Reply = Reply.GO) {
        val title = when (reply) {
            Reply.GO -> "✅ $who viene"
            Reply.FIVE -> "⏳ $who viene en 5 min"
            Reply.SAVE -> "🍱 $who pide que le guardes"
            Reply.NO -> "🙅 $who no come"
        }
        val n = NotificationCompat.Builder(c, CH_CONFIRM)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm(c).notify(100 + (who.hashCode() and 0xFFFF), n) }
    }

    private fun simple(c: Context, ch: String, id: Int, title: String, text: String? = null) {
        val b = NotificationCompat.Builder(c, ch)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        text?.let { b.setContentText(it).setStyle(NotificationCompat.BigTextStyle().bigText(it)) }
        runCatching { nm(c).notify(id, b.build()) }
    }

    fun showSoon(c: Context, who: String, minutes: Int) =
        simple(c, CH_SOON, ID_SOON, "⏰ La comida está en $minutes min", "$who te avisa para que vayas terminando")

    fun showNoAnswer(c: Context, names: List<String>) =
        simple(c, CH_CONFIRM, ID_NO_ANSWER, "😤 ${names.joinToString(", ")} no responde", "Ya pasaron 3 minutos desde el llamado")

    fun showRatePrompt(c: Context, cook: String) =
        simple(c, CH_RATE, ID_RATE, "⭐ ¿Cómo estuvo la comida de $cook?", "Toca para dejarle estrellas y un comentario")

    fun cancelRatePrompt(c: Context) = nm(c).cancel(ID_RATE)

    fun showRating(c: Context, r: Rating) = simple(
        c, CH_CONFIRM, 200 + (r.byId.hashCode() and 0xFFFF),
        "${r.byName} te dio ${"★".repeat(r.stars)}", r.comment.ifBlank { null }
    )
}
