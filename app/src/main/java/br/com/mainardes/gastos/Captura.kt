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
        AvisoFechamento.verificar(this)
    }

    private fun processar(sbn: StatusBarNotification, avisar: Boolean) {
        if (sbn.packageName == packageName) return
        try {
            val achados = Leitor.daNotificacao(sbn.packageName, sbn.notification, sbn.postTime)
            // Compra parcelada: a 1ª parcela pergunta a categoria; as outras ficam nos próximos meses.
            for (parcelas in achados.filter { it.grupo != null }.groupBy { it.grupo }.values) {
                val primeira = parcelas.first().copy(pendente = true)
                val (nova, trocada) = Repo.adicionarParcelado(listOf(primeira) + parcelas.drop(1))
                trocada?.let { NotificationManagerCompat.from(this).cancel(it.hashCode()) }
                if (nova != null && (avisar || trocada != null)) {
                    if (nova.pendente) Avisos.registrado(this, nova) else Avisos.confirmado(this, nova)
                }
            }
            for (achado in achados.filter { it.grupo == null }) {
                if (Repo.capturadoParecido(achado)) continue
                // Todo dinheiro que entra ou sai fica esperando a sua resposta
                // (estorno do cartão não precisa: ele só desconta do gasto).
                val l = if (achado.tipo == Tipo.ENTRADA && achado.cartao != null) achado else achado.copy(pendente = true)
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
        var n = Repo.adicionarVarios(achados.filter { it.grupo == null })
        for (parcelas in achados.filter { it.grupo != null }.groupBy { it.grupo }.values)
            if (Repo.adicionarParcelado(parcelas).first != null) n++
        return n
    }
}

object Avisos {
    private const val CANAL = "compras"

    fun criarCanal(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        try { nm.deleteNotificationChannel("lancamentos") } catch (e: Exception) { }
        nm.createNotificationChannel(
            NotificationChannel(CANAL, "Compras registradas", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pergunta, a cada entrada e saída, se é gasto, salário, renda extra ou transferência"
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

    /**
     * Aviso a cada dinheiro que entra ou sai, com a pergunta e os botões de resposta.
     * Entrada: salário, renda extra ou transferência entre contas.
     * Saída: gasto (na categoria sugerida ou outra) ou transferência entre contas.
     */
    fun registrado(ctx: Context, l: Lanc) {
        if (!podeAvisar(ctx)) return
        criarCanal(ctx)
        val c = Cats.get(l.cat)
        val b = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentIntent(abrirApp(ctx, l.id))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
        if (l.tipo == Tipo.ENTRADA && l.cartao != null) {
            b.setContentTitle("Estorno no cartão: ${reais(l.valor)}").setContentText(l.desc)
        } else if (l.tipo == Tipo.ENTRADA) {
            val texto = "${l.desc}\nÉ salário, renda extra ou só transferência entre suas contas?"
            b.setContentTitle("Entrou ${reais(l.valor)}")
                .setContentText("É salário, renda extra ou transferência?")
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .addAction(0, "Salário", escolher(ctx, l.id, "salario", 1))
                .addAction(0, "Renda extra", escolher(ctx, l.id, "extra", 2))
                .addAction(0, "Transferência", escolher(ctx, l.id, Cats.TRANSF, 3))
        } else {
            val horas = Conselhos.horasDeTrabalho(l.valor, Repo.plano.value.renda)
            val ehPix = Calculo.ehPix(l)
            val sugestaoTransf = Cats.ehTransferencia(l.cat)
            val pergunta = if (ehPix) "É gasto ou só mudou dinheiro de conta?" else "É gasto? Em qual categoria?"
            val texto = "${l.desc}\n" + (textoParcelas(l)?.let { "$it\n" } ?: "") + "$pergunta" +
                (if (!sugestaoTransf) " Sugestão: ${c.nome}" + (if (l.fixo) " (gasto fixo)" else "") + "." else "") +
                (horas?.takeIf { !sugestaoTransf }?.let { "\nCustou $it do seu trabalho." } ?: "")
            b.setContentTitle("Saiu ${reais(l.valor)} · ${l.desc}")
                .setContentText(pergunta)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            if (sugestaoTransf) {
                b.addAction(0, "Transferência", escolher(ctx, l.id, Cats.TRANSF, 1))
                Repo.categoriasMaisUsadas(excluir = l.cat).firstOrNull()?.let { id ->
                    b.addAction(0, "Gasto: ${Cats.get(id).nome}", escolher(ctx, l.id, id, 2))
                }
                b.addAction(0, "Outra categoria…", abrirApp(ctx, l.id))
            } else {
                b.addAction(0, "Gasto: ${c.nome}", escolher(ctx, l.id, l.cat, 1))
                b.addAction(0, "Outra categoria…", abrirApp(ctx, l.id))
                b.addAction(0, if (ehPix) "Transferência" else "Não é gasto", escolher(ctx, l.id, Cats.TRANSF, 3))
            }
        }
        try { NotificationManagerCompat.from(ctx).notify(l.id.hashCode(), b.build()) } catch (e: SecurityException) { }
    }

    /** "Compra de R$ 358,00 em 2x de R$ 179,00 · a 2ª parcela entra em janeiro." */
    private fun textoParcelas(l: Lanc): String? {
        if (l.grupo == null) return null
        val todas = Repo.parcelasDe(l)
        if (todas.size < 2) return null
        val p = Repo.plano.value
        val meses = todas.drop(1).map { Ciclo.mesDe(it.quando, p.fechamento) }.distinct()
        val quando = if (meses.size == 1) "a 2ª parcela entra em ${nomeMes(meses[0]).lowercase()}"
                     else "as outras entram de ${nomeMes(meses.first()).lowercase()} a ${nomeMes(meses.last()).lowercase()}"
        return "Compra de ${reais(todas.sumOf { it.valor })} em ${todas.size}x de ${reais(todas.last().valor)} · $quando."
    }

    fun confirmado(ctx: Context, l: Lanc) {
        if (!podeAvisar(ctx)) return
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${reais(l.valor)} · ${l.desc}")
            .setContentText(
                if (Cats.ehTransferencia(l.cat)) "Salvo como transferência entre contas (não conta como gasto nem renda) ✓"
                else if (l.tipo == Tipo.ENTRADA) "Salvo como ${Cats.get(l.cat).nome} ✓"
                else "Salvo em ${Cats.get(l.cat).nome} ✓" + (textoParcelas(l)?.let { " $it" } ?: ""))
            .setContentIntent(abrirApp(ctx, l.id))
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(5000)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(l.id.hashCode(), n) } catch (e: SecurityException) { }
    }
}

/** Uma vez por ciclo: avisa que o mês anterior fechou e quanto sobrou para investir. */
object AvisoFechamento {
    fun verificar(ctx: Context) {
        try {
            Repo.init(ctx.applicationContext)
            val p = Repo.plano.value
            val atual = Ciclo.mesDe(java.time.LocalDate.now(), p.fechamento)
            val anterior = atual.minusMonths(1)
            if (Repo.texto("fechamentoAvisado") == anterior.toString()) return
            val itens = Repo.itens.value
            if (itens.none { Ciclo.mesDe(it.quando, p.fechamento) == anterior }) return
            Repo.guardarTexto("fechamentoAvisado", anterior.toString())
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            Avisos.criarCanal(ctx)
            val sobra = Calculo.calcular(itens, anterior, p).paraInvestir
            val abrir = PendingIntent.getActivity(
                ctx, 7001,
                Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_FECHAMENTO, anterior.toString())
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val texto = if (sobra > 0) "Sobraram ${reais(sobra)} para investir este mês. Toque para ver o fechamento."
                        else "O mês fechou com ${reais(-sobra)} acima da renda. Toque para ver o fechamento."
            val n = NotificationCompat.Builder(ctx, "compras")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("${nomeMes(anterior)} fechou")
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(ctx).notify(7001, n)
        } catch (e: Exception) { }
    }
}

/** Recebe o toque num botão de categoria da notificação. */
class EscolhaCategoria : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Repo.init(ctx.applicationContext)
        val id = intent.getStringExtra("id") ?: return
        val cat = intent.getStringExtra("cat") ?: return
        val l = Repo.itens.value.firstOrNull { it.id == id } ?: return
        if (cat == "__salario") {
            val n = l.copy(fixo = true, pendente = false)
            Repo.atualizar(n, aprender = false, aprenderFixo = true)
            NotificationManagerCompat.from(ctx).cancel(l.id.hashCode())
            return
        }
        val tipo = if (cat == "salario" || cat == "extra") Tipo.ENTRADA else l.tipo
        val novo = l.copy(cat = cat, tipo = tipo, pendente = false,
            fixo = l.fixo && tipo == Tipo.GASTO && !Cats.ehTransferencia(cat) && !Cats.ehCofrinho(cat))
        Repo.atualizar(novo, aprender = true)
        Avisos.confirmado(ctx, novo)
    }
}
