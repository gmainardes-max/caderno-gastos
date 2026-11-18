package br.com.mainardes.gastos

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Recebe as notificações do celular e registra compras e Pix do Bradesco. */
class CaptureService : NotificationListenerService() {

    override fun onListenerConnected() {
        Repo.init(applicationContext)
        try {
            activeNotifications?.forEach { processar(it, avisar = false) }
        } catch (e: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Repo.init(applicationContext)
        processar(sbn, avisar = true)
    }

    private fun processar(sbn: StatusBarNotification, avisar: Boolean) {
        if (sbn.packageName == packageName) return
        try {
            val achados = Leitor.daNotificacao(sbn.packageName, sbn.notification, sbn.postTime)
            for (l in achados) {
                if (Repo.adicionar(l) && avisar) Avisos.registrado(this, l)
            }
        } catch (e: Exception) { }
    }
}

/** Busca no SMS as compras do Bradesco Cartões que já estão no celular. */
object ImportadorSms {
    fun importar(ctx: Context): Int {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return 0
        val achados = mutableListOf<Lanc>()
        ctx.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            arrayOf("body"),
            "body LIKE ?",
            arrayOf("%COMPRA APROVADA NO CARTAO%"),
            "date DESC"
        )?.use { c ->
            val col = c.getColumnIndex("body")
            while (c.moveToNext()) {
                val corpo = c.getString(col) ?: continue
                achados += Leitor.compras(corpo, "sms")
            }
        }
        return Repo.adicionarVarios(achados)
    }
}

object Avisos {
    private const val CANAL = "lancamentos"

    fun criarCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Lançamentos registrados", NotificationManager.IMPORTANCE_LOW)
        )
    }

    fun registrado(ctx: Context, l: Lanc) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        criarCanal(ctx)
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val titulo = (if (l.tipo == Tipo.ENTRADA) "Entrada de " else "Gasto de ") + reais(l.valor)
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(titulo)
            .setContentText("${l.desc} · ${Cats.get(l.cat).nome}")
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(l.id.hashCode(), n)
        } catch (e: SecurityException) { }
    }
}
