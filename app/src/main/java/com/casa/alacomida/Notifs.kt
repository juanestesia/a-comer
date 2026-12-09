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
    private const val ID_ASK = 6
    private const val ID_MENU = 7
    private const val CH_TODAY = "hoy"

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)

    /** Si nos dieron acceso a "No molestar", usamos un canal que lo atraviesa. */
    private fun alarmChannel(c: Context) =
        if (nm(c).isNotificationPolicyAccessGranted) CH_ALARM_DND else CH_ALARM

    fun ensureChannels(c: Context) {
        val nm = nm(c)
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, tr("Conexión activa", "Active connection"), NotificationManager.IMPORTANCE_MIN).apply {
                description = tr("Notificación fija mientras la app escucha avisos", "Ongoing notification while the app listens")
                setShowBadge(false)
            }
        )
        val alarmId = alarmChannel(c)
        nm.createNotificationChannel(
            NotificationChannel(alarmId, tr("Alarma de comida", "Dinner alarm"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // el sonido lo reproduce AlarmController
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
        )
        if (alarmId == CH_ALARM_DND) nm.deleteNotificationChannel(CH_ALARM)
        nm.createNotificationChannel(
            NotificationChannel(CH_CONFIRM, tr("Respuestas y estrellas", "Answers and stars"), NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SOON, tr("Falta poco", "Almost ready"), NotificationManager.IMPORTANCE_HIGH).apply {
                description = tr("Aviso suave antes de la comida (respeta el silencio)", "Gentle heads-up before dinner (respects silent mode)")
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_TODAY, tr("Menú y quién come", "Menu and who's eating"), NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RATE, tr("¿Cómo estuvo la comida?", "How was dinner?"), NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    private fun openApp(c: Context) = PendingIntent.getActivity(
        c, 10, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun serviceNotification(c: Context, prefs: Prefs): Notification =
        NotificationCompat.Builder(c, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (prefs.role == Role.COOK) tr("Atento a confirmaciones", "Listening for answers") else tr("Esperando que esté la comida", "Waiting for dinner"))
            .setContentText(tr("¡A comer! está conectado", "¡A comer! is connected"))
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
            .setContentTitle(tr("🍽️ ¡La comida está lista!", "🍽️ Dinner's ready!"))
            .setContentText(tr("$from te está llamando", "$from is calling you"))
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
            Reply.GO -> tr("✅ $who viene", "✅ $who is coming")
            Reply.FIVE -> tr("⏳ $who viene en 5 min", "⏳ $who is coming in 5 min")
            Reply.SAVE -> tr("🍱 $who pide que le guardes", "🍱 $who asks you to save a plate")
            Reply.NO -> tr("🙅 $who no come", "🙅 $who isn't eating")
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
        simple(c, CH_SOON, ID_SOON, tr("⏰ La comida está en $minutes min", "⏰ Dinner in $minutes min"), tr("$who te avisa para que vayas terminando", "$who says start wrapping up"))

    fun showNoAnswer(c: Context, names: List<String>) =
        simple(c, CH_CONFIRM, ID_NO_ANSWER, "😤 ${names.joinToString(", ")} " + tr("no responde", if (names.size == 1) "isn't answering" else "aren't answering"), tr("Ya pasaron 3 minutos desde el llamado", "It's been 3 minutes since the call"))

    fun showRatePrompt(c: Context, cook: String) =
        simple(c, CH_RATE, ID_RATE, tr("⭐ ¿Cómo estuvo la comida de $cook?", "⭐ How was $cook's cooking?"), tr("Toca para dejarle estrellas y un comentario", "Tap to leave stars and a comment"))

    fun cancelRatePrompt(c: Context) = nm(c).cancel(ID_RATE)

    fun showRating(c: Context, r: Rating) = simple(
        c, CH_CONFIRM, 200 + (r.byId.hashCode() and 0xFFFF),
        "${r.byName} " + tr("te dio", "gave you") + " ${"★".repeat(r.stars)}", r.comment.ifBlank { null }
    )

    fun showAsk(c: Context, cook: String) {
        fun act(e: Eat, req: Int) = PendingIntent.getBroadcast(
            c, req, Intent(c, EatReceiver::class.java).putExtra("r", e.code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, CH_TODAY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(tr("🍽️ ¿Comes hoy?", "🍽️ Eating today?"))
            .setContentText(tr("$cook quiere saber cuántos platos poner", "$cook wants to know how many plates to set"))
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, tr("Sí", "Yes"), act(Eat.YES, 40))
            .addAction(0, tr("Llego tarde", "I'll be late"), act(Eat.LATE, 41))
            .addAction(0, tr("No", "No"), act(Eat.NO, 42))
            .build()
        runCatching { nm(c).notify(ID_ASK, n) }
    }

    fun cancelAsk(c: Context) = nm(c).cancel(ID_ASK)

    fun showEat(c: Context, who: String, e: Eat) = simple(
        c, CH_CONFIRM, 300 + (who.hashCode() and 0xFFFF),
        when (e) { Eat.YES -> tr("🍽️ $who come hoy", "🍽️ $who is eating today"); Eat.LATE -> tr("⏰ $who come, pero llega tarde", "⏰ $who is eating, but late"); Eat.NO -> tr("🙅 $who no come hoy", "🙅 $who isn't eating today") }
    )

    fun showMenu(c: Context, m: Menu) {
        val b = NotificationCompat.Builder(c, CH_TODAY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${m.emoji} " + tr("Hoy hay: ", "Today: ") + m.text.ifBlank { tr("sorpresa", "surprise") })
            .setContentText(tr("Menú de ${m.from}", "Menu by ${m.from}"))
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (m.hasPhoto) runCatching {
            android.graphics.BitmapFactory.decodeFile(Today.menuPhoto(c).absolutePath)?.let {
                b.setLargeIcon(it).setStyle(NotificationCompat.BigPictureStyle().bigPicture(it).bigLargeIcon(null as android.graphics.Bitmap?))
            }
        }
        runCatching { nm(c).notify(ID_MENU, b.build()) }
    }
}
