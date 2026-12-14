package br.com.mainardes.gastos

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ABRIR = "abrir"
        const val EXTRA_FECHAMENTO = "fechamento"
    }

    private val retomadas = mutableIntStateOf(0)
    private val abrirId = mutableStateOf<String?>(null)
    private val mensagem = mutableStateOf<String?>(null)
    private val lendoPdf = mutableStateOf(false)
    private val abrirFechamento = mutableStateOf<String?>(null)

    private val escolherPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importarPdf(uri)
    }
    private var mesParaExportar: YearMonth = YearMonth.now()

    private val pedirSms = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) importarSms()
        else aviso("Sem essa permissão não dá para ler os SMS antigos.")
        retomadas.intValue++
    }

    private val pedirNotificacoes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private val salvarCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) exportar(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(applicationContext)
        Avisos.criarCanal(this)
        setContent {
            AppTema {
                TelaPrincipal(
                    retomadas = retomadas.intValue,
                    leituraAtiva = { leituraAtiva() },
                    smsPermitido = { smsPermitido() },
                    onAtivarLeitura = { abrirAcessoNotificacoes() },
                    onImportarSms = {
                        if (smsPermitido()) importarSms() else pedirSms.launch(Manifest.permission.READ_SMS)
                    },
                    onExportar = { mes ->
                        mesParaExportar = mes
                        salvarCsv.launch("gastos-$mes.csv")
                    },
                    onImportarPdf = { escolherPdf.launch(arrayOf("application/pdf")) },
                    lendoPdf = lendoPdf.value,
                    abrirId = abrirId.value,
                    onAberto = { abrirId.value = null },
                    mensagem = mensagem.value,
                    onFecharMensagem = { mensagem.value = null },
                    abrirFechamento = abrirFechamento.value,
                    onFechamentoAberto = { abrirFechamento.value = null },
                )
            }
        }
        tratar(intent)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirNotificacoes.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tratar(intent)
    }

    /** Abre um lançamento vindo da notificação, ou importa um PDF compartilhado. */
    private fun tratar(i: Intent?) {
        if (i == null) return
        i.getStringExtra(EXTRA_ABRIR)?.let { abrirId.value = it; i.removeExtra(EXTRA_ABRIR) }
        i.getStringExtra(EXTRA_FECHAMENTO)?.let { abrirFechamento.value = it; i.removeExtra(EXTRA_FECHAMENTO) }
        val pdf: Uri? = when (i.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33)
                i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                else @Suppress("DEPRECATION") (i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            Intent.ACTION_VIEW -> i.data
            else -> null
        }
        if (pdf != null) {
            i.action = null
            importarPdf(pdf)
        }
    }

    private fun importarPdf(uri: Uri) {
        if (lendoPdf.value) return
        lendoPdf.value = true
        Thread {
            val msg = try { ImportadorPdf.importar(applicationContext, uri) }
                      catch (e: Throwable) { "Não consegui ler esse PDF (${e.javaClass.simpleName})." }
            runOnUiThread {
                lendoPdf.value = false
                mensagem.value = msg
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        retomadas.intValue++
        if (leituraAtiva()) {
            try {
                NotificationListenerService.requestRebind(ComponentName(this, CaptureService::class.java))
            } catch (e: Exception) { }
        }
    }

    private fun leituraAtiva() =
        NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun smsPermitido() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun abrirAcessoNotificacoes() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun importarSms() {
        Thread {
            val n = try { ImportadorSms.importar(applicationContext) } catch (e: Exception) { -1 }
            runOnUiThread {
                aviso(
                    when {
                        n < 0 -> "Não consegui ler os SMS. Tente de novo."
                        n == 0 -> "Nenhuma compra nova nos SMS."
                        n == 1 -> "1 compra importada dos SMS."
                        else -> "$n compras importadas dos SMS."
                    }
                )
            }
        }.start()
    }

    private fun exportar(uri: Uri) {
        val zona = ZoneId.systemDefault()
        val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        val linhas = Repo.itens.value
            .filter { Ciclo.mesDe(it.quando, Repo.plano.value.fechamento) == mesParaExportar }
            .sortedBy { it.quando }
            .map { l ->
                listOf(
                    Instant.ofEpochMilli(l.quando).atZone(zona).format(fmt),
                    when {
                        Cats.ehTransferencia(l.cat) -> if (l.tipo == Tipo.GASTO) "Transferência (saída)" else "Transferência (entrada)"
                        l.tipo == Tipo.GASTO -> "Gasto"
                        else -> "Entrada"
                    },
                    l.desc,
                    Cats.get(l.cat).nome,
                    l.cartao?.let { "Cartão final $it" } ?: if (l.origem == "manual") "Manual" else "Pix",
                    brl.format((if (l.tipo == Tipo.GASTO) -l.valor else l.valor) / 100.0),
                )
            }
        val csv = buildString {
            append('﻿')
            (listOf(listOf("Data", "Tipo", "Descrição", "Categoria", "Origem", "Valor (R$)")) + linhas).forEach { r ->
                append(r.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" }).append("\r\n")
            }
        }
        try {
            contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
            aviso("Planilha salva.")
        } catch (e: Exception) {
            aviso("Não consegui salvar a planilha.")
        }
    }

    private fun aviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}
