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
            NotificationChannel(CH_CONFIRM, "Confirmaciones", NotificationManager.IMPORTANCE_HIGH)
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
        val ack = PendingIntent.getBroadcast(
            c, 12, Intent(c, AckReceiver::class.java),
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
            .addAction(0, "✅ Recibido, voy", ack)
            .build()
        runCatching { nm(c).notify(ID_ALARM, n) }
    }

    fun cancelAlarm(c: Context) = nm(c).cancel(ID_ALARM)

    fun showConfirmation(c: Context, who: String) {
        val n = NotificationCompat.Builder(c, CH_CONFIRM)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("✅ $who recibió el llamado")
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm(c).notify(100 + (who.hashCode() and 0xFFFF), n) }
    }
}
