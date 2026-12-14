package com.casa.alacomida

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botones "¡Voy!", "5 min" y "No como" de la notificación. */
class AckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmController.confirm(context, Reply.of(intent.getStringExtra(EXTRA_REPLY)))
    }

    companion object {
        const val EXTRA_REPLY = "reply"
    }
}

/** Al actualizar la app se suscribe a los avisos, aunque nadie la abra (paso desde la v2.0). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) runCatching { Push.sync(context) }
    }
}
