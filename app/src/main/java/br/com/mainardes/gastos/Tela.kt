@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package br.com.mainardes.gastos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as EstiloData
import java.util.Locale

private val ptBR = Locale("pt", "BR")
val brl: NumberFormat = NumberFormat.getNumberInstance(ptBR).apply {
    minimumFractionDigits = 2; maximumFractionDigits = 2
}
private val brl0: NumberFormat = NumberFormat.getNumberInstance(ptBR).apply { maximumFractionDigits = 0 }
fun reais(c: Long) = "R$ " + brl.format(c / 100.0)
fun reais0(c: Long) = "R$ " + brl0.format(c / 100.0)

fun lerValor(s: String): Long? {
    var t = s.trim().replace(Regex("[^\\d.,]"), "")
    if (t.isEmpty()) return null
    t = if (t.contains(',')) t.replace(".", "").replace(',', '.')
        else if (t.count { it == '.' } > 1 || Regex("\\.\\d{3}$").containsMatchIn(t)) t.replace(".", "")
        else t
    return t.toBigDecimalOrNull()?.movePointRight(2)?.toLong()
}

private val zona: ZoneId get() = ZoneId.systemDefault()
private fun dataDe(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(zona).toLocalDateTime()
private val fmtData = DateTimeFormatter.ofPattern("dd/MM/yyyy")

private val Azul = Color(0xFF1D5FA8)
private val Ambar = Color(0xFFB86A14)

@Composable
fun AppTema(content: @Composable () -> Unit) {
    val cores = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF7DB3F0), onPrimary = Color(0xFF07182C),
        primaryContainer = Color(0xFF173452), onPrimaryContainer = Color(0xFFE4ECF5),
        secondaryContainer = Color(0xFF173452), onSecondaryContainer = Color(0xFFE4ECF5),
        background = Color(0xFF0C1219), onBackground = Color(0xFFE4ECF5),
        surface = Color(0xFF151D27), onSurface = Color(0xFFE4ECF5),
        surfaceVariant = Color(0xFF243140), onSurfaceVariant = Color(0xFF93A4B8),
        surfaceContainerLow = Color(0xFF151D27),
        outline = Color(0xFF243140), error = Color(0xFFEE7A70),
    ) else lightColorScheme(
        primary = Azul, onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE8F7), onPrimaryContainer = Color(0xFF13202F),
        secondaryContainer = Color(0xFFDCE8F7), onSecondaryContainer = Color(0xFF13202F),
        background = Color(0xFFF2F5F9), onBackground = Color(0xFF13202F),
        surface = Color.White, onSurface = Color(0xFF13202F),
        surfaceVariant = Color(0xFFD8E1EC), onSurfaceVariant = Color(0xFF5A6879),
        surfaceContainerLow = Color.White,
        outline = Color(0xFFD8E1EC), error = Color(0xFFBF3B33),
    )
    MaterialTheme(colorScheme = cores, content = content)
}

@Composable
fun TelaPrincipal(
    retomadas: Int,
    leituraAtiva: () -> Boolean,
    smsPermitido: () -> Boolean,
    onAtivarLeitura: () -> Unit,
    onImportarSms: () -> Unit,
    onExportar: (YearMonth) -> Unit,
    onImportarPdf: () -> Unit,
    lendoPdf: Boolean,
    abrirId: String?,
    onAberto: () -> Unit,
    mensagem: String?,
    onFecharMensagem: () -> Unit,
) {
    val itens by Repo.itens.collectAsState()
    val plano by Repo.plano.collectAsState()
    var mes by remember { mutableStateOf(Ciclo.mesDe(LocalDate.now(), Repo.plano.value.fechamento)) }
    var filtro by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Lanc?>(null) }
    var novo by remember { mutableStateOf(false) }
    var editarNumeros by remember { mutableStateOf(false) }
    var gerenciarCats by remember { mutableStateOf(false) }
    val cats by Cats.todas.collectAsState()
    val leitura = remember(retomadas) { leituraAtiva() }
    val sms = remember(retomadas) { smsPermitido() }

    val doMes = remember(itens, mes, plano) { itens.filter { Ciclo.mesDe(it.quando, plano.fechamento) == mes } }
    val m = remember(itens, mes, plano, retomadas) { Calculo.calcular(itens, mes, plano) }
    val gastos = doMes.filter { it.tipo == Tipo.GASTO && !it.fixo && it.cat != "invest" }
    val totalGastos = gastos.sumOf { it.valor }
    val lista = doMes.filter { filtro == null || it.cat == filtro }.sortedByDescending { it.quando }
    val porDia = lista.groupBy { dataDe(it.quando).toLocalDate() }
    val cs = MaterialTheme.colorScheme

    LaunchedEffect(abrirId, itens) {
        if (abrirId != null) {
            itens.firstOrNull { it.id == abrirId }?.let {
                mes = Ciclo.mesDe(it.quando, plano.fechamento)
                editando = it
            }
            onAberto()
        }
    }

    Scaffold(
        containerColor = cs.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { novo = true },
                containerColor = cs.primary, contentColor = cs.onPrimary,
                shape = RoundedCornerShape(20.dp),
            ) { Icon(Icons.Filled.Add, contentDescription = "Novo lançamento") }
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Cabecalho(mes, plano.fechamento,
                    anterior = { mes = mes.minusMonths(1); filtro = null },
                    proximo = { mes = mes.plusMonths(1); filtro = null })
            }
            if (!leitura || !sms) item { Configuracao(leitura, sms, onAtivarLeitura, onImportarSms) }
            item { ConselhoDoDia(m) }
            item { PlanoDoMes(m) { editarNumeros = true } }
            item { Investido(m) { editarNumeros = true } }
            if (m.ehMesAtual && m.cartaoLimite > 0) item { LimiteCartao(m, plano.fechamento) }
            if (m.diasPassados > 0) item { Ritmo(m, gastos.maxOfOrNull { it.valor } ?: 0L) }
            if (gastos.isNotEmpty()) item {
                Categorias(gastos, totalGastos, filtro) { filtro = if (filtro == it) null else it }
            }
            if (lista.isEmpty()) {
                item { Vazio(leitura) }
            } else {
                porDia.forEach { (dia, ls) ->
                    item(key = "d$dia") { CabecalhoDia(dia, ls) }
                    items(ls, key = { it.id }) { l -> Linha(l) { editando = l } }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = onImportarPdf, enabled = !lendoPdf) {
                        Text(if (lendoPdf) "Lendo o PDF…" else "Importar fatura ou extrato (PDF)")
                    }
                    Row(horizontalArrangement = Arrangement.Center) {
                        if (sms) TextButton(onClick = onImportarSms) { Text("Buscar nos SMS") }
                        TextButton(onClick = { gerenciarCats = true }) { Text("Categorias") }
                        if (doMes.isNotEmpty()) TextButton(onClick = { onExportar(mes) }) { Text("Baixar planilha") }
                    }
                }
            }
        }
    }

    if (novo || editando != null) {
        Editor(editando, mes) { novo = false; editando = null }
    }
    if (mensagem != null) {
        AlertDialog(
            onDismissRequest = onFecharMensagem,
            title = { Text("Importação") },
            text = { Text(mensagem) },
            confirmButton = { TextButton(onClick = onFecharMensagem) { Text("OK") } },
        )
    }
    if (gerenciarCats) {
        GerenciarCategorias(cats) { gerenciarCats = false }
    }
    if (editarNumeros) {
        DialogoNumeros(plano) { editarNumeros = false }
    }
}

@Composable
private fun Cabecalho(mes: YearMonth, fechamento: Int, anterior: () -> Unit, proximo: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dm = DateTimeFormatter.ofPattern("dd/MM")
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Controle Financeiro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f))
        TextButton(onClick = anterior) { Text("‹", fontSize = 22.sp) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                mes.month.getDisplayName(EstiloData.SHORT, ptBR).replace(".", "").replaceFirstChar { it.uppercase() } + " ${mes.year}",
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${Ciclo.inicio(mes, fechamento).format(dm)} a ${Ciclo.fim(mes, fechamento).format(dm)}",
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
            )
        }
        TextButton(onClick = proximo) { Text("›", fontSize = 22.sp) }
    }
}

@Composable
private fun Painel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = BorderStroke(1.dp, cs.outline),
    ) { content() }
}

@Composable
private fun Barra(fracao: Float, cor: Color, altura: Int = 8) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(altura.dp).clip(RoundedCornerShape(6.dp)).background(cs.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fracao.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(cor))
    }
}

@Composable
private fun Configuracao(leitura: Boolean, sms: Boolean, onAtivar: () -> Unit, onSms: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ligar a captura automática", fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
            Passo(1, "Ler os avisos do Bradesco",
                "Registra na hora as compras do SMS do Bradesco Cartões e os Pix do app Bradesco.",
                feito = leitura, botao = "Permitir", onClick = onAtivar)
            Passo(2, "Importar compras antigas",
                "Busca as compras que já estão nos seus SMS.",
                feito = sms, botao = "Importar", onClick = onSms)
            Text(
                "Se o Android avisar \"Configuração restrita\": abra Configurações › Apps › Controle Financeiro, " +
                    "toque nos três pontinhos ⋮ e em \"Permitir configurações restritas\". Depois tente de novo.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Passo(n: Int, titulo: String, texto: String, feito: Boolean, botao: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(if (feito) cs.primary else cs.surface),
            contentAlignment = Alignment.Center,
        ) { Text(if (feito) "✓" else "$n", color = if (feito) cs.onPrimary else cs.onSurface, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f)) {
            Text(titulo, fontWeight = FontWeight.SemiBold, color = cs.onPrimaryContainer)
            Text(texto, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        if (!feito) Button(onClick = onClick) { Text(botao) }
    }
}

@Composable
private fun ConselhoDoDia(m: Metricas) {
    val escuro = isSystemInDarkTheme()
    val fundo = if (escuro) Color(0xFF173452) else Color(0xFF123F72)
    val texto = Color(0xFFF0F5FB)
    val suave = Color(0xFFB8CDE8)
    var avanco by remember { mutableStateOf(0) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(fundo)
            .clickable { avanco++ }.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("CONSELHO DO DIA", color = suave, style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("toque para outro", color = suave, style = MaterialTheme.typography.labelSmall)
        }
        Text("\u201C", color = Color(0xFFE8A35C), fontSize = 44.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.height(30.dp))
        Text(Conselhos.doDia(avanco = avanco), color = texto, fontSize = 19.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.SemiBold)
        val horas = Conselhos.horasDeTrabalho(m.variaveis, m.renda)
        if (horas != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(suave.copy(alpha = .3f)))
            Spacer(Modifier.height(2.dp))
            Text(
                "Este mês seus gastos variáveis já custaram $horas do seu trabalho.",
                color = suave, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PlanoDoMes(m: Metricas, onAjustar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val corFixos = Color(0xFF7D8A84)
    val corVar = Color(0xFFD9822B)
    val corInv = Color(0xFF2E8B57)
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SOBRA PARA INVESTIR", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onAjustar) { Text("Meus números") }
            }
            Text(
                reais(m.paraInvestir),
                style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = if (m.paraInvestir < 0) cs.error else cs.onSurface,
            )
            // Barra empilhada: para onde vai a renda
            if (m.renda > 0) {
                val total = m.renda.toFloat()
                val f = (m.fixos / total).coerceIn(0f, 1f)
                val v = (m.variaveis / total).coerceIn(0f, 1f - f)
                val i = (m.investido / total).coerceIn(0f, 1f - f - v)
                Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(cs.surfaceVariant)) {
                    if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(corFixos))
                    if (v > 0f) Box(Modifier.weight(v).fillMaxHeight().background(corVar))
                    if (i > 0f) Box(Modifier.weight(i).fillMaxHeight().background(corInv))
                    val resto = 1f - f - v - i
                    if (resto > 0f) Box(Modifier.weight(resto).fillMaxHeight().background(cs.primary.copy(alpha = .35f)))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinhaPlano(null, "Renda", reais0(m.renda))
                LinhaPlano(corFixos, "Gastos fixos", "− " + reais0(m.fixos))
                LinhaPlano(corVar, "Gastos variáveis", "− " + reais0(m.variaveis))
                if (m.investido > 0) LinhaPlano(corInv, "Já investido", reais0(m.investido))
            }
            if (m.ehMesAtual && m.diasPassados > 0) {
                val txt = "No ritmo atual, sobram ${reais0(m.paraInvestirProjetado)} no fim do mês (${m.taxaProjetada}% da renda)."
                Text(txt, style = MaterialTheme.typography.bodyMedium,
                    color = if (m.paraInvestirProjetado < 0) cs.error else cs.onSurfaceVariant)
            }
            if (m.meta > 0 && m.porDiaParaMeta != null) {
                val ok = m.porDiaParaMeta >= 0
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (ok) cs.primaryContainer else cs.error.copy(alpha = .12f)).padding(10.dp)) {
                    Text(
                        if (ok) "Meta de investir ${reais0(m.meta)}: dá para gastar até ${reais0(m.porDiaParaMeta)} por dia até o fim do mês."
                        else "Meta de investir ${reais0(m.meta)}: os gastos variáveis já passaram o que a meta permite.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (ok) cs.onPrimaryContainer else cs.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun Investido(m: Metricas, onAjustar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val corInvest = Color(0xFF2E8B57)
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(corInvest))
                Spacer(Modifier.width(8.dp))
                Text("TOTAL INVESTIDO", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onAjustar) { Text("Atualizar") }
            }
            Text(reais(m.totalInvestido),
                style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
            if (m.investidoDepois > 0) {
                Text("Inclui ${reais0(m.investidoDepois)} que você lançou como Investimento depois.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            m.mesesDeReserva?.let { meses ->
                Text(
                    "Cobre %.1f meses do seu custo de vida (fixos + variáveis).".format(meses).replace('.', ','),
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
                )
            }
            if (m.ehMesAtual && m.paraInvestirProjetado > 0) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.primaryContainer).padding(10.dp)) {
                    Text(
                        "Se investir a sobra deste mês, vai para ${reais0(m.totalInvestido + m.paraInvestirProjetado)}.",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun LinhaPlano(cor: Color?, rotulo: String, valor: String) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (cor != null) Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(cor))
        else Spacer(Modifier.size(10.dp))
        Spacer(Modifier.width(8.dp))
        Text(rotulo, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(valor, style = TextStyle(fontSize = 14.sp, fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun LimiteCartao(m: Metricas, fechamento: Int) {
    val cs = MaterialTheme.colorScheme
    val p = m.cartaoUsado.toFloat() / m.cartaoLimite
    val cor = when { p >= .9f -> cs.error; p >= .7f -> Ambar; else -> cs.primary }
    val disponivel = m.cartaoLimite - m.cartaoUsado
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Teto do cartão", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${(p * 100).toInt()}%", color = cor, fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Barra(p, cor, 10)
            Row {
                Text("Usado ${reais0(m.cartaoUsado)} de ${reais0(m.cartaoLimite)}", color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (disponivel >= 0) "Livre ${reais0(disponivel)}" else "Passou ${reais0(-disponivel)}",
                    color = if (disponivel >= 0) cs.onSurface else cs.error,
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                )
            }
            Text(
                (if (fechamento in 1..28) "Compras desde ${m.cartaoDesde.format(DateTimeFormatter.ofPattern("dd/MM"))}, quando a fatura virou. "
                 else "Compras deste mês. Informe o dia de fechamento em Meus números para seguir a fatura. ") +
                    "Importe a fatura em PDF para incluir as parcelas antigas.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Ritmo(m: Metricas, maior: Long) {
    val cs = MaterialTheme.colorScheme
    val dif = if (m.mesPassadoMesmoDia > 0) ((m.variaveis - m.mesPassadoMesmoDia) * 100 / m.mesPassadoMesmoDia).toInt() else null
    Painel {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Numero("Média por dia", reais0(m.mediaDia), Modifier.weight(1f))
            Numero(
                "vs. mês passado",
                when {
                    dif == null -> "—"
                    dif > 0 -> "+$dif%"
                    else -> "$dif%"
                },
                Modifier.weight(1f),
                cor = when { dif == null -> null; dif > 10 -> cs.error; dif < 0 -> cs.primary; else -> null },
            )
            Numero("Maior gasto", if (maior > 0) reais0(maior) else "—", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Numero(rotulo: String, valor: String, modifier: Modifier, cor: Color? = null) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Text(rotulo, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        Text(valor, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = cor ?: cs.onSurface)
    }
}

@Composable
private fun Categorias(gastos: List<Lanc>, total: Long, filtro: String?, onToque: (String) -> Unit) {
    val todas by Cats.todas.collectAsState()
    val cs = MaterialTheme.colorScheme
    val soma = gastos.groupBy { it.cat }.mapValues { (_, v) -> v.sumOf { it.valor } }
        .toList().sortedByDescending { it.second }
    val max = soma.maxOfOrNull { it.second } ?: 1L
    Painel {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("Gastos variáveis", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (filtro != null) "Toque de novo para ver tudo" else "Toque para filtrar",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            soma.forEach { (id, v) ->
                val c = todas.firstOrNull { it.id == id } ?: Cats.get(id)
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(if (filtro == id) cs.primaryContainer else Color.Transparent)
                        .clickable { onToque(id) }.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor)))
                        Spacer(Modifier.width(8.dp))
                        Text(c.nome, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(reais0(v), style = TextStyle(fontFeatureSettings = "tnum"))
                        Text("  ${if (total > 0) v * 100 / total else 0}%", color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Barra(v.toFloat() / max, Color(c.cor), 6)
                }
            }
        }
    }
}

@Composable
private fun Vazio(leitura: Boolean) {
    val cs = MaterialTheme.colorScheme
    Painel {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nenhum lançamento neste mês", fontWeight = FontWeight.Bold)
            Text(
                if (leitura) "As compras do cartão aparecem aqui sozinhas quando o SMS do Bradesco chegar. Use + para lançar algo à mão."
                else "Ligue a captura automática acima, ou use + para lançar um gasto à mão.",
                color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun CabecalhoDia(dia: LocalDate, ls: List<Lanc>) {
    val cs = MaterialTheme.colorScheme
    val hoje = LocalDate.now()
    val nome = when (dia) {
        hoje -> "Hoje"
        hoje.minusDays(1) -> "Ontem"
        else -> dia.format(DateTimeFormatter.ofPattern("EEEE, d", ptBR)).replaceFirstChar { it.uppercase() }
    }
    val total = ls.filter { it.tipo == Tipo.GASTO }.sumOf { it.valor }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp)) {
        Text(nome, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (total > 0) Text(reais0(total), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun Linha(l: Lanc, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val todas by Cats.todas.collectAsState()
    val c = todas.firstOrNull { it.id == l.cat } ?: Cats.get(l.cat)
    val hora = dataDe(l.quando).toLocalTime()
    val detalhe = listOfNotNull(
        c.nome,
        if (l.fixo) "fixo" else null,
        l.cartao?.let { "cartão $it" },
        when (l.origem) {
            "sms", "notificacao" -> "%02d:%02d".format(hora.hour, hora.minute)
            "fatura" -> "fatura"
            "extrato" -> "extrato"
            else -> null
        },
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(cs.surface)
            .clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(c.cor)), contentAlignment = Alignment.Center) {
            Text(c.nome.take(2), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Column(Modifier.weight(1f)) {
            Text(l.desc, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalhe, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
        }
        Text(
            (if (l.tipo == Tipo.ENTRADA) "+ " else "") + reais(l.valor),
            style = TextStyle(fontSize = 15.sp, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
            color = if (l.tipo == Tipo.ENTRADA) cs.primary else cs.onSurface,
        )
    }
}

@Composable
private fun Editor(orig: Lanc?, mes: YearMonth, onFechar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inicio = orig?.quando ?: run {
        val hoje = LocalDate.now()
        val f = Repo.plano.value.fechamento
        val d = if (Ciclo.mesDe(hoje, f) == mes) LocalDateTime.now() else Ciclo.inicio(mes, f).atTime(12, 0)
        d.atZone(zona).toInstant().toEpochMilli()
    }
    var valor by remember { mutableStateOf(orig?.let { brl.format(it.valor / 100.0) } ?: "") }
    var desc by remember { mutableStateOf(orig?.desc ?: "") }
    var tipo by remember { mutableStateOf(orig?.tipo ?: Tipo.GASTO) }
    var cat by remember { mutableStateOf(orig?.cat ?: "alim") }
    var fixo by remember { mutableStateOf(orig?.fixo ?: false) }
    var criarCat by remember { mutableStateOf(false) }
    val catsEditor by Cats.todas.collectAsState()
    var data by remember { mutableStateOf(dataDe(inicio).format(fmtData)) }
    var erro by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onFechar, sheetState = estado, containerColor = cs.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (orig == null) "Novo lançamento" else "Editar lançamento",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tipo == Tipo.GASTO,
                    onClick = { tipo = Tipo.GASTO; if (cat == "receita") cat = "outros" },
                    label = { Text("Gasto") })
                FilterChip(selected = tipo == Tipo.ENTRADA,
                    onClick = { tipo = Tipo.ENTRADA; cat = "receita" },
                    label = { Text("Entrada") })
            }
            if (tipo == Tipo.GASTO) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Gasto fixo", fontWeight = FontWeight.Medium)
                        Text("Já está dentro dos seus gastos fixos do mês, não conta como variável.",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Switch(checked = fixo, onCheckedChange = { fixo = it })
                }
            }
            OutlinedTextField(valor, { valor = it }, label = { Text("Valor (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(fontSize = 22.sp, fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("Descrição") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            if (tipo == Tipo.GASTO) {
                Text("Categoria", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    catsEditor.filter { it.id != "receita" && (!it.oculta || it.id == cat) }.forEach { c ->
                        FilterChip(
                            selected = cat == c.id, onClick = { cat = c.id },
                            label = { Text(c.nome) },
                            leadingIcon = {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor)))
                            },
                        )
                    }
                    AssistChip(onClick = { criarCat = true }, label = { Text("+ Nova categoria") })
                }
                if (orig?.chaveLoja != null && orig.tipo == Tipo.GASTO) {
                    Text("O que você mudar aqui (categoria ou fixo) vale também para as próximas compras em ${orig.desc}.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            OutlinedTextField(data, { data = it }, label = { Text("Data (dd/mm/aaaa)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth())
            if (orig != null && orig.tipo == Tipo.GASTO) {
                Conselhos.horasDeTrabalho(orig.valor, Repo.plano.value.renda)?.let { h ->
                    Text("Esse gasto custou $h do seu trabalho.", style = MaterialTheme.typography.bodyMedium,
                        color = Ambar, fontWeight = FontWeight.Medium)
                }
            }
            if (erro.isNotEmpty()) Text(erro, color = cs.error, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (orig != null) {
                    OutlinedButton(
                        onClick = { if (!confirmar) confirmar = true else { Repo.remover(orig.id); onFechar() } },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (confirmar) "Confirmar exclusão" else "Excluir") }
                }
                Button(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val v = lerValor(valor)
                        val d = try { LocalDate.parse(data.trim(), fmtData) } catch (e: Exception) { null }
                        when {
                            v == null || v <= 0 -> erro = "Informe um valor maior que zero, ex.: 25,90"
                            d == null -> erro = "Data inválida. Use dd/mm/aaaa, ex.: 17/11/2026"
                            else -> {
                                val horaOrig = dataDe(inicio).toLocalTime()
                                val quando = d.atTime(if (d == dataDe(inicio).toLocalDate()) horaOrig else LocalTime.NOON)
                                    .atZone(zona).toInstant().toEpochMilli()
                                val catFinal = if (tipo == Tipo.ENTRADA) "receita" else cat
                                val descFinal = desc.trim().ifEmpty { if (tipo == Tipo.ENTRADA) "Entrada" else Cats.get(catFinal).nome }
                                val fixoFinal = tipo == Tipo.GASTO && fixo
                                if (orig == null) {
                                    Repo.adicionar(Lanc(Repo.novoId(), tipo, v, quando, descFinal, catFinal,
                                        "manual", null, null, null, fixoFinal))
                                } else {
                                    Repo.atualizar(
                                        orig.copy(tipo = tipo, valor = v, quando = quando, desc = descFinal, cat = catFinal, fixo = fixoFinal),
                                        aprender = orig.cat != catFinal,
                                        aprenderFixo = orig.fixo != fixoFinal,
                                    )
                                }
                                onFechar()
                            }
                        }
                    },
                ) { Text("Salvar") }
            }
        }
    }
    if (criarCat) {
        DialogoCategoria(null, onSalva = { cat = it.id }) { criarCat = false }
    }
}

@Composable
private fun GerenciarCategorias(cats: List<Cat>, onFechar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editando by remember { mutableStateOf<Cat?>(null) }
    var nova by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onFechar, sheetState = estado, containerColor = cs.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Categorias", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Button(onClick = { nova = true }) { Text("+ Nova") }
            }
            Text("Toque numa categoria para mudar o nome ou a cor.", style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            cats.filter { it.id != "receita" }.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { editando = c }.padding(vertical = 10.dp, horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(c.cor)), contentAlignment = Alignment.Center) {
                        Text(c.nome.take(2), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(c.nome, modifier = Modifier.weight(1f), color = if (c.oculta) cs.onSurfaceVariant else cs.onSurface)
                    Text(
                        when { c.oculta -> "oculta"; c.propria -> "sua"; else -> "" },
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (nova || editando != null) {
        DialogoCategoria(editando) { nova = false; editando = null }
    }
}

/** Criar (atual = null) ou editar uma categoria. Devolve a categoria salva. */
@Composable
fun DialogoCategoria(atual: Cat?, onSalva: (Cat) -> Unit = {}, onFechar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var nome by remember { mutableStateOf(atual?.nome ?: "") }
    var cor by remember { mutableStateOf(atual?.cor ?: (Cats.paleta.firstOrNull { p -> Cats.lista.none { it.cor == p } } ?: Cats.paleta[0])) }
    var oculta by remember { mutableStateOf(atual?.oculta ?: false) }
    var confirmar by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (atual == null) "Nova categoria" else "Editar categoria") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(nome, { nome = it.take(28) }, label = { Text("Nome") }, singleLine = true,
                    placeholder = { Text("Ex.: Mainardes Engenharia, Pet, Viagem") }, modifier = Modifier.fillMaxWidth())
                Text("Cor", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Cats.paleta.forEach { p ->
                        Box(
                            Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(Color(p))
                                .clickable { cor = p },
                            contentAlignment = Alignment.Center,
                        ) { if (p == cor) Text("✓", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
                if (atual != null && !atual.propria && !Cats.essencial(atual.id)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ocultar das opções", fontWeight = FontWeight.Medium)
                            Text("Os lançamentos antigos continuam nela.", style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant)
                        }
                        Switch(checked = oculta, onCheckedChange = { oculta = it })
                    }
                }
                if (atual != null && atual.propria) {
                    OutlinedButton(
                        onClick = { if (!confirmar) confirmar = true else { Repo.excluirCategoria(atual.id); onFechar() } },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                    ) { Text(if (confirmar) "Confirmar: os lançamentos vão para Outros" else "Excluir categoria") }
                }
                if (erro.isNotEmpty()) Text(erro, color = cs.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val n = nome.trim()
                when {
                    n.isEmpty() -> erro = "Dê um nome para a categoria."
                    Cats.lista.any { it.nome.equals(n, ignoreCase = true) && it.id != atual?.id } -> erro = "Já existe uma categoria com esse nome."
                    else -> {
                        val c = atual?.copy(nome = n, cor = cor, oculta = oculta)
                            ?: Cat("u_" + Repo.novoId().take(8), n, cor, oculta = false, propria = true)
                        Repo.salvarCategoria(c)
                        onSalva(c)
                        onFechar()
                    }
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoNumeros(atual: Plano, onFechar: () -> Unit) {
    fun fmt(c: Long) = if (c > 0) brl.format(c / 100.0) else ""
    var renda by remember { mutableStateOf(fmt(atual.renda)) }
    var fixos by remember { mutableStateOf(fmt(atual.fixos)) }
    var limite by remember { mutableStateOf(fmt(atual.limiteCartao)) }
    var fechamento by remember { mutableStateOf(if (atual.fechamento > 0) atual.fechamento.toString() else "") }
    var meta by remember { mutableStateOf(fmt(atual.metaInvestir)) }
    var investido by remember { mutableStateOf(fmt(atual.investido)) }
    var erro by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Meus números") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Campo("Renda por mês (R$)", renda) { renda = it }
                Campo("Gastos fixos por mês (R$)", fixos) { fixos = it }
                Campo("Total já investido hoje (R$)", investido) { investido = it }
                Campo("Meta para investir por mês (R$, opcional)", meta) { meta = it }
                Campo("Seu teto de gastos no cartão (R$)", limite) { limite = it }
                Campo("Dia em que a fatura vira (começa o novo mês)", fechamento, KeyboardType.Number) { fechamento = it }
                if (erro.isNotEmpty()) Text(erro, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val dia = fechamento.trim().toIntOrNull() ?: 0
                if (fechamento.isNotBlank() && dia !in 1..28) {
                    erro = "O dia de fechamento precisa ser de 1 a 28."
                } else {
                    Repo.definirPlano(
                        Plano(
                            renda = lerValor(renda) ?: 0,
                            fixos = lerValor(fixos) ?: 0,
                            limiteCartao = lerValor(limite) ?: 0,
                            fechamento = dia,
                            metaInvestir = lerValor(meta) ?: 0,
                            investido = lerValor(investido) ?: 0,
                            investidoDesde = if ((lerValor(investido) ?: 0) != atual.investido) System.currentTimeMillis()
                                             else atual.investidoDesde,
                        )
                    )
                    onFechar()
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun Campo(rotulo: String, valor: String, teclado: KeyboardType = KeyboardType.Decimal, onMuda: (String) -> Unit) {
    OutlinedTextField(valor, onMuda, label = { Text(rotulo) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = teclado), modifier = Modifier.fillMaxWidth())
}
