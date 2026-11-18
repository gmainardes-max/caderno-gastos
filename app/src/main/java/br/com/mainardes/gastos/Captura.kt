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
    private const val CANAL = "compras"

    fun criarCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        try { nm.deleteNotificationChannel("lancamentos") } catch (e: Exception) { }
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Compras registradas", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisa a cada compra e deixa escolher a categoria"
            }
        )
    }

    private fun podeAvisar(ctx: Context) = !(Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)

    private fun abrirApp(ctx: Context, id: String): PendingIntent = PendingIntent.getActivity(
        ctx, id.hashCode(),
        Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ABRIR, id)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun escolher(ctx: Context, id: String, cat: String, n: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, id.hashCode() * 31 + n,
        Intent(ctx, EscolhaCategoria::class.java).putExtra("id", id).putExtra("cat", cat),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Aviso de compra com botões para trocar a categoria na hora. */
    fun registrado(ctx: Context, l: Lanc) {
        if (!podeAvisar(ctx)) return
        criarCanal(ctx)
        val c = Cats.get(l.cat)
        val horas = Conselhos.horasDeTrabalho(l.valor, Repo.plano.value.renda)
        val b = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${reais(l.valor)} · ${l.desc}")
            .setContentIntent(abrirApp(ctx, l.id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (l.tipo == Tipo.ENTRADA) {
            b.setContentTitle("Entrada de ${reais(l.valor)}").setContentText(l.desc)
        } else {
            val texto = "Anotei em ${c.nome}" + (if (l.fixo) " (gasto fixo)" else "") + ". É outra coisa? Escolha abaixo."
            b.setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(
                    texto + (horas?.let { "\nCustou $it do seu trabalho." } ?: "")))
            val alternativas = Repo.categoriasMaisUsadas(excluir = l.cat).take(2)
            alternativas.forEachIndexed { i, id ->
                b.addAction(0, Cats.get(id).nome, escolher(ctx, l.id, id, i))
            }
            b.addAction(0, "Outra…", abrirApp(ctx, l.id))
        }
        try { NotificationManagerCompat.from(ctx).notify(l.id.hashCode(), b.build()) } catch (e: SecurityException) { }
    }

    fun confirmado(ctx: Context, l: Lanc) {
        if (!podeAvisar(ctx)) return
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${reais(l.valor)} · ${l.desc}")
            .setContentText("Salvo em ${Cats.get(l.cat).nome} ✓")
            .setContentIntent(abrirApp(ctx, l.id))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(5000)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(l.id.hashCode(), n) } catch (e: SecurityException) { }
    }
}

/** Recebe o toque num botão de categoria da notificação. */
class EscolhaCategoria : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Repo.init(ctx.applicationContext)
        val id = intent.getStringExtra("id") ?: return
        val cat = intent.getStringExtra("cat") ?: return
        val l = Repo.itens.value.firstOrNull { it.id == id } ?: return
        val novo = l.copy(cat = cat)
        Repo.atualizar(novo, aprender = l.cat != cat)
        Avisos.confirmado(ctx, novo)
    }
}
