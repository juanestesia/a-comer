package com.casa.alacomida

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botón "Recibido, voy" de la notificación. */
class AckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmController.confirm(context)
    }
}

/** Al prender el teléfono o actualizar la app, vuelve a escuchar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                runCatching { ListenerService.start(context) }
        }
    }
}
