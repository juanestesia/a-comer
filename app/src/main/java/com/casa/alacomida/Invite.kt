package com.casa.alacomida

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.casa.alacomida.ui.Fredoka
import com.casa.alacomida.ui.Pal
import com.casa.alacomida.ui.PillButton
import com.casa.alacomida.ui.enter
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Invitaciones: enlace acomer://unirse?c=CODIGO[&s=SERVIDOR], QR y portapapeles. */
object Invite {
    data class Data(val code: String, val server: String?)

    fun link(code: String, server: String): String {
        val b = Uri.Builder().scheme("acomer").authority("unirse").appendQueryParameter("c", code)
        if (Prefs.normalizeServer(server) != Prefs.DEFAULT_SERVER) b.appendQueryParameter("s", server)
        return b.build().toString()
    }

    /** Acepta un enlace de invitación o un código suelto. */
    fun parse(text: String?): Data? {
        val t = text?.trim() ?: return null
        if (t.startsWith("acomer://", ignoreCase = true)) {
            val u = runCatching { Uri.parse(t) }.getOrNull() ?: return null
            val code = u.getQueryParameter("c")?.trim() ?: return null
            val server = u.getQueryParameter("s")?.takeIf { Prefs.isValidServer(it) }
            return if (Prefs.isValidCode(code)) Data(code, server) else null
        }
        // Un código suelto (o el primer "token" válido de un texto pegado)
        return t.split(Regex("\\s+")).firstOrNull { Prefs.isValidCode(it) }?.let { Data(it, null) }
    }

    fun fromClipboard(ctx: Context): Data? {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        val txt = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
        return parse(txt)
    }

    /** Compartir solo el código (para copiar y pegar). */
    fun shareCode(ctx: Context, code: String) {
        Analytics.log("codigo_compartido")
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code)
        ctx.startActivity(Intent.createChooser(send, tr("Compartir código", "Share code")))
    }

    fun qr(text: String): Array<BooleanArray> {
        val m = QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, 0, 0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0)
        )
        return Array(m.height) { y -> BooleanArray(m.width) { x -> m[x, y] } }
    }
}

/** QR de puntos redondeados. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val m = remember(text) { Invite.qr(text) }
    Canvas(modifier.aspectRatio(1f)) {
        val n = m.size
        val cell = size.width / n
        val r = CornerRadius(cell * .38f)
        for (y in 0 until n) for (x in 0 until n) if (m[y][x]) {
            drawRoundRect(Pal.Dark, Offset(x * cell, y * cell), Size(cell * 1.02f, cell * 1.02f), r)
        }
    }
}

/** Ventana para invitar: QR grande + compartir el código. */
@Composable
fun InviteDialog(code: String, server: String, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val link = remember(code, server) { Invite.link(code, server) }
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.enter(0, bounce = true).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Pal.Surface).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(tr("Invita a tu casa", "Invite to your house"), fontFamily = Fredoka, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Pal.Ink)
            Text(
                tr("Que escaneen este QR desde ¡A comer! (Configurar → Escanear QR)", "Have them scan this QR in ¡A comer! (Change → Scan QR)"),
                color = Pal.Muted, fontSize = 14.sp, textAlign = TextAlign.Center
            )
            Box(Modifier.fillMaxWidth(.8f).clip(RoundedCornerShape(24.dp)).background(Pal.Cream).padding(18.dp)) {
                QrCode(link, Modifier.fillMaxWidth())
            }
            Text(code, color = Pal.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(tr("Cerrar", "Close"), Brush.linearGradient(listOf(Pal.Surface2, Pal.Surface2)), Pal.Ink, Modifier.weight(1f), height = 52.dp, fontSize = 17.sp, onClick = onClose)
                PillButton(tr("Compartir código", "Share code"), Brush.linearGradient(listOf(Pal.Butter, Pal.Peach)), Pal.Dark, Modifier.weight(1.4f), height = 52.dp, fontSize = 17.sp) {
                    Invite.shareCode(ctx, code)
                }
            }
        }
    }
}
