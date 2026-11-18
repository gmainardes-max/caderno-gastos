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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    private val retomadas = mutableIntStateOf(0)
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
                )
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) pedirNotificacoes.launch(Manifest.permission.POST_NOTIFICATIONS)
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
            .filter { YearMonth.from(Instant.ofEpochMilli(it.quando).atZone(zona)) == mesParaExportar }
            .sortedBy { it.quando }
            .map { l ->
                listOf(
                    Instant.ofEpochMilli(l.quando).atZone(zona).format(fmt),
                    if (l.tipo == Tipo.GASTO) "Gasto" else "Entrada",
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
