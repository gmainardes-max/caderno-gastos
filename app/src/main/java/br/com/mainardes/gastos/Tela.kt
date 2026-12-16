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
val CorPix = Color(0xFFB5478E)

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
    abrirFechamento: String?,
    onFechamentoAberto: () -> Unit,
) {
    val itens by Repo.itens.collectAsState()
    val plano by Repo.plano.collectAsState()
    var mes by remember { mutableStateOf(Ciclo.mesDe(LocalDate.now(), Repo.plano.value.fechamento)) }
    var filtro by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Lanc?>(null) }
    var novo by remember { mutableStateOf(false) }
    var editarNumeros by remember { mutableStateOf(false) }
    var gerenciarCats by remember { mutableStateOf(false) }
    var verFechamento by remember { mutableStateOf<YearMonth?>(null) }
    var ajustarFechamento by remember { mutableStateOf(false) }
    var editarCofre by remember { mutableStateOf<Cat?>(null) }
    var novoCofre by remember { mutableStateOf(false) }
    var modeloNovo by remember { mutableStateOf<Lanc?>(null) }
    var avisoDispensado by remember { mutableStateOf(false) }
    val mesAtual = Ciclo.mesDe(LocalDate.now(), plano.fechamento)
    val mesAnt = mes.minusMonths(1)
    val temAnterior = remember(itens, mes, plano) { itens.any { Ciclo.mesDe(it.quando, plano.fechamento) == mesAnt } }
    val sobraAnterior = remember(itens, mes, plano) { if (temAnterior) Calculo.calcular(itens, mesAnt, plano).paraInvestir else 0L }
    val cats by Cats.todas.collectAsState()
    val leitura = remember(retomadas) { leituraAtiva() }
    val sms = remember(retomadas) { smsPermitido() }

    val doMes = remember(itens, mes, plano) { itens.filter { Ciclo.mesDe(it.quando, plano.fechamento) == mes } }
    val m = remember(itens, mes, plano, retomadas) { Calculo.calcular(itens, mes, plano) }
    val gastos = doMes.filter { it.tipo == Tipo.GASTO && !it.fixo && !Cats.ehCofrinho(it.cat) && !Cats.ehTransferencia(it.cat) }
    val pendentes = remember(itens) { itens.filter { it.pendente }.sortedBy { it.quando } }
    val totalGastos = gastos.sumOf { it.valor }
    val lista = doMes.filter { filtro == null || it.cat == filtro }.sortedByDescending { it.quando }
    val porDia = lista.groupBy { dataDe(it.quando).toLocalDate() }
    val cs = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        if (plano.renda == 0L && Repo.texto("boasVindas") == null) {
            Repo.guardarTexto("boasVindas", "1")
            editarNumeros = true
        }
    }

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
                Cabecalho(mes, plano.fechamento, onAjustarFechamento = { ajustarFechamento = true },
                    anterior = { mes = mes.minusMonths(1); filtro = null },
                    proximo = { mes = mes.plusMonths(1); filtro = null })
            }
            if (!leitura || !sms) item { Configuracao(leitura, sms, onAtivarLeitura, onImportarSms) }
            if (pendentes.isNotEmpty()) item {
                ParaResponder(pendentes) { l ->
                    mes = Ciclo.mesDe(l.quando, plano.fechamento)
                    editando = l
                }
            }
            if (mes == mesAtual && temAnterior && !avisoDispensado && Repo.texto("fechamentoVisto") != mesAnt.toString()) item {
                AvisoFechou(mesAnt, sobraAnterior,
                    onVer = { Repo.guardarTexto("fechamentoVisto", mesAnt.toString()); verFechamento = mesAnt },
                    onDispensar = { Repo.guardarTexto("fechamentoVisto", mesAnt.toString()); avisoDispensado = true })
            }
            item {
                PlanoDoMes(m, onAjustar = { editarNumeros = true },
                    onVerFechamento = if (mes.isBefore(mesAtual)) ({ verFechamento = mes }) else null)
            }
            if (temAnterior && sobraAnterior > 0) item {
                InvestirSobra(mesAnt, sobraAnterior, m.investido,
                    onRegistrar = {
                        modeloNovo = Lanc(Repo.novoId(), Tipo.GASTO, (sobraAnterior - m.investido).coerceAtLeast(0),
                            System.currentTimeMillis(), "Guardado da sobra de ${nomeMes(mesAnt)}", "invest", "manual", null, null, null)
                        novo = true
                    },
                    onVerFechamento = { verFechamento = mesAnt })
            }
            item {
                Cofrinhos(m, cats, itens,
                    onGuardar = { c ->
                        modeloNovo = Lanc(Repo.novoId(), Tipo.GASTO, 0, System.currentTimeMillis(), "Guardado em ${c.nome}",
                            c.id, "manual", null, null, null)
                        novo = true
                    },
                    onEditar = { c -> editarCofre = c },
                    onNovo = { novoCofre = true })
            }
            item { ConselhoDoDia(m) }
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
                        TextButton(onClick = { verFechamento = mesAtual.minusMonths(1) }) { Text("Fechamentos") }
                        if (doMes.isNotEmpty()) TextButton(onClick = { onExportar(mes) }) { Text("Baixar planilha") }
                    }
                }
            }
        }
    }

    if (novo || editando != null) {
        Editor(editando, mes, modeloNovo) { novo = false; editando = null; modeloNovo = null }
    }
    LaunchedEffect(abrirFechamento) {
        abrirFechamento?.let { t ->
            try { verFechamento = YearMonth.parse(t); Repo.guardarTexto("fechamentoVisto", t) } catch (e: Exception) { }
            onFechamentoAberto()
        }
    }
    verFechamento?.let { mf -> TelaFechamento(mf) { verFechamento = null } }
    if (ajustarFechamento) DialogoFechamentoMes(mes, plano) { ajustarFechamento = false }
    if (novoCofre || editarCofre != null) DialogoCategoria(editarCofre, cofrinho = true) { novoCofre = false; editarCofre = null }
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
private fun Cabecalho(mes: YearMonth, fechamento: Int, onAjustarFechamento: () -> Unit, anterior: () -> Unit, proximo: () -> Unit) {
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
                "${Ciclo.inicio(mes, fechamento).format(dm)} a ${Ciclo.fim(mes, fechamento).format(dm)} ✎",
                style = MaterialTheme.typography.labelSmall, color = cs.primary,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onAjustarFechamento).padding(horizontal = 4.dp, vertical = 2.dp),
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

/** Lançamentos capturados do banco que ainda esperam a sua resposta. */
@Composable
private fun ParaResponder(pendentes: List<Lanc>, onAbrir: (Lanc) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val entradas = pendentes.count { it.tipo == Tipo.ENTRADA }
    val saidas = pendentes.size - entradas
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ambar.copy(alpha = .14f))
        .clickable { onAbrir(pendentes.first()) }.padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (pendentes.size == 1) "1 lançamento esperando sua resposta" else "${pendentes.size} lançamentos esperando sua resposta",
                fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(
                    if (saidas > 0) "$saidas ${if (saidas == 1) "saída" else "saídas"}: gasto (qual categoria?) ou transferência entre contas?" else null,
                    if (entradas > 0) "$entradas ${if (entradas == 1) "entrada" else "entradas"}: salário, renda extra ou transferência?" else null,
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Text("Toque para responder", style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

@Composable
private fun Configuracao(leitura: Boolean, sms: Boolean, onAtivar: () -> Unit, onSms: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Ligar a captura automática", fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
            Passo(1, "Ler os avisos do seu banco",
                "Registra na hora as compras no cartão, os Pix enviados e os recebidos, pelos avisos do banco, SMS ou carteira digital.",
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
        val horas = Conselhos.horasDeTrabalho(m.variaveis + m.pixEnviados, m.renda)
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
private fun PlanoDoMes(m: Metricas, onAjustar: () -> Unit, onVerFechamento: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val corFixos = Color(0xFF7D8A84)
    val corVar = Color(0xFFD9822B)
    val corInv = Color(0xFF2E8B57)
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SOBRA DO MÊS · PARA INVESTIR", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onAjustar) { Text("Meus números") }
            }
            Text(
                reais(m.paraInvestir),
                style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = if (m.paraInvestir < 0) cs.error else cs.onSurface,
            )
            // Barra empilhada: para onde vai a renda
            if (m.rendaTotal > 0) {
                val total = m.rendaTotal.toFloat()
                val f = (m.fixos / total).coerceIn(0f, 1f)
                val v = (m.variaveis / total).coerceIn(0f, 1f - f)
                val i = (m.pixEnviados / total).coerceIn(0f, 1f - f - v)
                Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(cs.surfaceVariant)) {
                    if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(corFixos))
                    if (v > 0f) Box(Modifier.weight(v).fillMaxHeight().background(corVar))
                    if (i > 0f) Box(Modifier.weight(i).fillMaxHeight().background(CorPix))
                    val resto = 1f - f - v - i
                    if (resto > 0f) Box(Modifier.weight(resto).fillMaxHeight().background(cs.primary.copy(alpha = .35f)))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinhaPlano(null, if (m.rendaDoSalario) "Salário recebido" else "Renda mensal", reais0(m.renda))
                if (m.rendaExtra > 0) LinhaPlano(null, "Renda extra", "+ " + reais0(m.rendaExtra))
                LinhaPlano(corFixos, "Gastos fixos", "− " + reais0(m.fixos))
                LinhaPlano(corVar, "Gastos variáveis (cartão e outros)", "− " + reais0(m.variaveis))
                if (m.pixEnviados > 0) LinhaPlano(CorPix, "Saída PIX", "− " + reais0(m.pixEnviados))
            }
            if (onVerFechamento != null) {
                Button(onClick = onVerFechamento, modifier = Modifier.fillMaxWidth()) { Text("Ver fechamento com gráficos") }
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
private fun Cofrinhos(m: Metricas, cats: List<Cat>, itens: List<Lanc>, onGuardar: (Cat) -> Unit, onEditar: (Cat) -> Unit, onNovo: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val cofres = cats.filter { it.guardar && !it.oculta }
    val saldos = cofres.associate { it.id to Repo.saldoCofrinho(it, itens) }
    val total = saldos.values.sum()
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DINHEIRO GUARDADO", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onNovo) { Text("+ Novo cofrinho") }
            }
            Text(reais(total), style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
            m.mesesDeReserva?.let { meses ->
                Text("Cobre %.1f meses do seu custo de vida (fixos + gastos do dia a dia).".format(meses),
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            cofres.forEach { c ->
                val saldo = saldos[c.id] ?: 0L
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onEditar(c) }.padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor)))
                        Spacer(Modifier.width(8.dp))
                        Text(c.nome, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text(reais0(saldo), style = TextStyle(fontSize = 15.sp, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium))
                        TextButton(onClick = { onGuardar(c) }) { Text("+ Guardar") }
                    }
                    if (c.meta > 0) {
                        Barra(saldo.toFloat() / c.meta, Color(c.cor), 6)
                        Text(
                            if (saldo >= c.meta) "Meta de ${reais0(c.meta)} atingida ✓"
                            else "${saldo * 100 / c.meta}% da meta de ${reais0(c.meta)} · faltam ${reais0(c.meta - saldo)}",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            if (m.ehMesAtual && m.paraInvestirProjetado > 0) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(cs.primaryContainer).padding(10.dp)) {
                    Text("Se guardar a sobra deste mês, o total vai para ${reais0(total + m.paraInvestirProjetado)}.",
                        style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer)
                }
            }
            Text("Toque num cofrinho para mudar o nome, o saldo ou a meta.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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
                (if (Ciclo.ativo(fechamento)) "Compras desde ${m.cartaoDesde.format(DateTimeFormatter.ofPattern("dd/MM"))}, início da fatura atual. "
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
    val dif = if (m.mesPassadoMesmoDia > 0) ((m.variaveis + m.pixEnviados - m.mesPassadoMesmoDia) * 100 / m.mesPassadoMesmoDia).toInt() else null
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
    val total = ls.filter { it.tipo == Tipo.GASTO && !Cats.ehTransferencia(it.cat) }.sumOf { it.valor }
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
        if (l.pendente) "responder" else null,
        c.nome,
        if (l.fixo && l.tipo == Tipo.GASTO) "fixo" else null,
        if (Cats.ehCofrinho(l.cat)) (if (l.tipo == Tipo.GASTO) "guardado" else "resgate") else null,
        if (l.tipo == Tipo.ENTRADA && l.cartao == null && l.cat == "receita") "não soma na renda" else null,
        if (Cats.ehTransferencia(l.cat)) (if (l.tipo == Tipo.GASTO) "saiu" else "entrou") + ", não conta" else null,
        if (Calculo.ehPix(l) && l.tipo == Tipo.GASTO && !l.fixo && !Cats.ehTransferencia(l.cat)) "saída PIX" else null,
        l.cartao?.let { if (it.isBlank()) "cartão" else "cartão $it" },
        when (l.origem) {
            "sms", "notificacao" -> "%02d:%02d".format(hora.hour, hora.minute)
            "fatura" -> "fatura"
            "previsto" -> "parcela futura"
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
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (l.tipo == Tipo.ENTRADA) "+ " else "") + reais(l.valor),
                style = TextStyle(fontSize = 15.sp, fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium),
                color = when {
                    Cats.ehTransferencia(l.cat) -> cs.onSurfaceVariant
                    l.tipo == Tipo.ENTRADA -> cs.primary
                    else -> cs.onSurface
                },
            )
            if (l.pendente) Text("● responder", style = MaterialTheme.typography.labelSmall, color = Ambar, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Editor(orig: Lanc?, mes: YearMonth, modelo: Lanc? = null, onFechar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val inicio = orig?.quando ?: run {
        val hoje = LocalDate.now()
        val f = Repo.plano.value.fechamento
        val d = if (Ciclo.mesDe(hoje, f) == mes) LocalDateTime.now() else Ciclo.inicio(mes, f).atTime(12, 0)
        d.atZone(zona).toInstant().toEpochMilli()
    }
    var valor by remember { mutableStateOf((orig ?: modelo)?.let { if (it.valor > 0) brl.format(it.valor / 100.0) else "" } ?: "") }
    var desc by remember { mutableStateOf(orig?.desc ?: modelo?.desc ?: "") }
    var tipo by remember { mutableStateOf(orig?.tipo ?: Tipo.GASTO) }
    var cat by remember { mutableStateOf(orig?.cat ?: modelo?.cat ?: "alim") }
    var fixo by remember { mutableStateOf(orig?.fixo ?: false) }
    var criarCat by remember { mutableStateOf(false) }
    val catsEditor by Cats.todas.collectAsState()
    var data by remember { mutableStateOf(dataDe(inicio).format(fmtData)) }
    var erro by remember { mutableStateOf("") }
    var confirmar by remember { mutableStateOf(false) }
    var parcelasTxt by remember { mutableStateOf("1") }
    val podeParcelar = orig == null || (orig.grupo == null && orig.origem != "previsto")

    ModalBottomSheet(onDismissRequest = onFechar, sheetState = estado, containerColor = cs.surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (orig == null) "Novo lançamento" else if (orig.pendente) "O que foi isso?" else "Editar lançamento",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (orig?.pendente == true) {
                Text(
                    if (orig.tipo == Tipo.ENTRADA) "Entrou ${reais(orig.valor)}. É salário, renda extra ou só transferência entre suas contas?"
                    else "Saiu ${reais(orig.valor)}. É gasto (em qual categoria?) ou só transferência entre suas contas?",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tipo == Tipo.GASTO,
                    onClick = { tipo = Tipo.GASTO; if (cat in Cats.ENTRADAS) cat = "outros" },
                    label = { Text("Gasto") })
                FilterChip(selected = tipo == Tipo.ENTRADA,
                    onClick = { tipo = Tipo.ENTRADA; if (!Cats.ehCofrinho(cat) && !Cats.ehTransferencia(cat)) cat = "receita" },
                    label = { Text("Entrada") })
            }
            if (tipo == Tipo.GASTO && !Cats.ehCofrinho(cat) && !Cats.ehTransferencia(cat)) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (tipo == Tipo.GASTO) "Gasto fixo" else "Já está na renda mensal", fontWeight = FontWeight.Medium)
                    Text(
                        if (tipo == Tipo.GASTO) "Já está dentro dos seus gastos fixos do mês, não conta como variável."
                        else "Ligue para o salário: ele já está nos ${reais0(Repo.plano.value.renda)} e não soma de novo.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(checked = fixo, onCheckedChange = { fixo = it })
            }
            OutlinedTextField(valor, { valor = it }, label = { Text("Valor (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(fontSize = 22.sp, fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("Descrição") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            @Composable
            fun Chip(c: Cat, rotulo: String = c.nome) = FilterChip(
                selected = cat == c.id, onClick = { cat = c.id }, label = { Text(rotulo) },
                leadingIcon = { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor))) },
            )
            val cofres = catsEditor.filter { it.guardar && (!it.oculta || it.id == cat) }
            val transf = catsEditor.firstOrNull { it.id == Cats.TRANSF }
            if (tipo == Tipo.ENTRADA) {
                Text("Tipo de entrada", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    catsEditor.filter { it.id in Cats.ENTRADAS }.forEach { Chip(it) }
                    transf?.let { Chip(it) }
                }
                Text(
                    when (cat) {
                        "salario" -> "O salário lançado no mês vira a renda do mês (no lugar do valor de Meus números)."
                        "extra" -> "Renda extra soma na renda do mês e aumenta a sobra para investir."
                        Cats.TRANSF -> "Dinheiro que veio de outra conta sua: não soma na renda."
                        else -> "Outras entradas (reembolso, devolução...) ficam registradas, mas não somam na renda."
                    },
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                if (cofres.isNotEmpty()) {
                    Text("Ou resgate de um cofrinho", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        cofres.forEach { Chip(it, "Resgate: ${it.nome}") }
                    }
                }
                if (orig?.chaveLoja != null && orig.tipo == Tipo.ENTRADA) {
                    Text("Vale só para esta entrada. Nas próximas de ${orig.desc.removePrefix("Pix de ")} o app pergunta de novo.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            if (tipo == Tipo.GASTO) {
                if (transf != null) {
                    Text("Não é gasto?", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Chip(transf, "Só mudei de conta (transferência)")
                    }
                    if (cat == Cats.TRANSF) Text("Dinheiro que foi para outra conta sua: não conta como gasto.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                if (cofres.isNotEmpty()) {
                    Text("Guardar dinheiro em", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        cofres.forEach { Chip(it) }
                    }
                }
                Text("Categoria de gasto", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    catsEditor.filter { it.id !in Cats.ENTRADAS && it.id != Cats.TRANSF && !it.guardar && (!it.oculta || it.id == cat) }.forEach { c ->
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
                    Text("A categoria vale só para esta compra. Na próxima em ${orig.desc} o app pergunta de novo" +
                        " (sugerindo a última que você escolheu). Só o \"gasto fixo\" vale para as próximas.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            OutlinedTextField(data, { data = it }, label = { Text("Data (dd/mm/aaaa)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth())
            if (tipo == Tipo.GASTO && !Cats.ehCofrinho(cat) && !Cats.ehTransferencia(cat) && podeParcelar) {
                OutlinedTextField(parcelasTxt, { t -> parcelasTxt = t.filter { it.isDigit() }.take(2) },
                    label = { Text("Parcelas (compra parcelada)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                val n = parcelasTxt.toIntOrNull() ?: 1
                val v = lerValor(valor)
                if (n > 1 && v != null && v > 0) Text(
                    "${reais(v)} em ${n}x de ${reais(v / n)}: a 1ª fica na data acima e as outras entram uma por mês, como parcela futura.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (orig?.grupo != null) {
                val todas = Repo.parcelasDe(orig)
                if (todas.size > 1) {
                    val f = Repo.plano.value.fechamento
                    Text("Compra de ${reais(todas.sumOf { it.valor })} em ${todas.size}x: " +
                        todas.joinToString(" · ") { x -> nomeMesCurto(Ciclo.mesDe(x.quando, f)) + " " + reais(x.valor) } +
                        ". A categoria vale para todas; excluir apaga as parcelas futuras.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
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
                                val catFinal = when {
                                    Cats.ehTransferencia(cat) -> cat
                                    tipo == Tipo.ENTRADA && (cat in Cats.ENTRADAS || Cats.ehCofrinho(cat)) -> cat
                                    tipo == Tipo.ENTRADA -> "receita"
                                    cat in Cats.ENTRADAS -> "outros"
                                    else -> cat
                                }
                                val descFinal = desc.trim().ifEmpty { if (tipo == Tipo.ENTRADA) "Entrada" else Cats.get(catFinal).nome }
                                val fixoFinal = tipo == Tipo.GASTO && fixo && !Cats.ehCofrinho(catFinal) && !Cats.ehTransferencia(catFinal)
                                val nParc = (parcelasTxt.toIntOrNull() ?: 1).coerceIn(1, 48)
                                if (nParc > 1 && tipo == Tipo.GASTO && podeParcelar && !Cats.ehCofrinho(catFinal) && !Cats.ehTransferencia(catFinal)) {
                                    val base = (orig ?: Lanc(Repo.novoId(), tipo, v, quando, descFinal, catFinal,
                                        "manual", null, null, null, fixoFinal))
                                        .copy(valor = v, quando = quando, desc = descFinal, cat = catFinal, fixo = fixoFinal, pendente = false)
                                    Repo.trocarPorParcelas(orig?.id, Leitor.parcelar(base, nParc))
                                } else if (orig == null) {
                                    Repo.adicionar(Lanc(Repo.novoId(), tipo, v, quando, descFinal, catFinal,
                                        "manual", null, null, null, fixoFinal))
                                } else {
                                    Repo.atualizar(
                                        orig.copy(tipo = tipo, valor = v, quando = quando, desc = descFinal, cat = catFinal, fixo = fixoFinal, pendente = false),
                                        aprender = orig.cat != catFinal,
                                        aprenderFixo = orig.fixo != fixoFinal,
                                    )
                                }
                                onFechar()
                            }
                        }
                    },
                ) { Text(if (orig?.pendente == true) "Confirmar" else "Salvar") }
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
            cats.filter { it.id !in Cats.ENTRADAS && it.id != Cats.TRANSF }.forEach { c ->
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
                        when { c.oculta -> "oculta"; c.guardar -> "cofrinho"; c.propria -> "sua"; else -> "" },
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
fun DialogoCategoria(atual: Cat?, onSalva: (Cat) -> Unit = {}, cofrinho: Boolean = false, onFechar: () -> Unit) {
    val ehCofre = atual?.guardar ?: cofrinho
    val saldoAtual = atual?.let { if (it.guardar) Repo.saldoCofrinho(it) else 0L } ?: 0L
    var saldoTxt by remember { mutableStateOf(if (saldoAtual != 0L) brl.format(saldoAtual / 100.0) else "") }
    var metaTxt by remember { mutableStateOf(atual?.meta?.takeIf { it > 0 }?.let { brl.format(it / 100.0) } ?: "") }
    val cs = MaterialTheme.colorScheme
    var nome by remember { mutableStateOf(atual?.nome ?: "") }
    var cor by remember { mutableStateOf(atual?.cor ?: (Cats.paleta.firstOrNull { p -> Cats.lista.none { it.cor == p } } ?: Cats.paleta[0])) }
    var oculta by remember { mutableStateOf(atual?.oculta ?: false) }
    var confirmar by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(when { atual == null && ehCofre -> "Novo cofrinho"; atual == null -> "Nova categoria"
                              ehCofre -> "Editar cofrinho"; else -> "Editar categoria" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(nome, { nome = it.take(28) }, label = { Text("Nome") }, singleLine = true,
                    placeholder = { Text(if (ehCofre) "Ex.: Carro novo, Casamento, Viagem" else "Ex.: Pet, Academia, Presentes") }, modifier = Modifier.fillMaxWidth())
                if (ehCofre) {
                    OutlinedTextField(saldoTxt, { saldoTxt = it }, label = { Text("Quanto tem guardado hoje (R$)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(metaTxt, { metaTxt = it }, label = { Text("Meta (R$, opcional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                }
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
                        val base = atual?.copy(nome = n, cor = cor, oculta = oculta)
                            ?: Cat("u_" + Repo.novoId().take(8), n, cor, oculta = false, propria = true, guardar = ehCofre)
                        val novoSaldo = lerValor(saldoTxt) ?: 0L
                        val c = if (!ehCofre) base else base.copy(
                            meta = lerValor(metaTxt) ?: 0L,
                            // saldo informado vale a partir de agora; o que for guardado depois soma
                            saldoInicial = if (atual == null || novoSaldo != saldoAtual) novoSaldo else base.saldoInicial,
                            desde = if (atual == null || novoSaldo != saldoAtual) System.currentTimeMillis() else base.desde,
                        )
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

/** Ajusta o dia de fechamento só de um mês; o mês seguinte começa no dia depois. */
@Composable
private fun DialogoFechamentoMes(mes: YearMonth, plano: Plano, onFechar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dm = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    var dia by remember { mutableStateOf(Ciclo.fim(mes, plano.fechamento).dayOfMonth.toString()) }
    var erro by remember { mutableStateOf("") }
    val nome = nomeMes(mes)
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Fechamento de $nome") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Em que dia a fatura de $nome fecha? Esse é o último dia do mês no app. " +
                    "${nomeMes(mes.plusMonths(1))} começa no dia seguinte.",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                Text("Começa em ${Ciclo.inicio(mes, plano.fechamento).format(dm)} (fechamento de ${nomeMes(mes.minusMonths(1))}).",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                Campo("Dia do fechamento (1 a 31)", dia, KeyboardType.Number) { dia = it.filter { c -> c.isDigit() }.take(2) }
                if (Ciclo.ajustado(mes)) Text("Esse mês tem um dia próprio. O padrão é o dia ${plano.fechamento}.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                if (erro.isNotEmpty()) Text(erro, color = cs.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = dia.toIntOrNull()
                if (d == null || d !in 1..31) erro = "Informe um dia de 1 a 31."
                else { Repo.definirFechamentoDoMes(mes, d); onFechar() }
            }) { Text("Salvar") }
        },
        dismissButton = {
            Row {
                if (Ciclo.ajustado(mes)) TextButton(onClick = { Repo.definirFechamentoDoMes(mes, null); onFechar() }) { Text("Usar o padrão") }
                TextButton(onClick = onFechar) { Text("Cancelar") }
            }
        },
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
                Campo("Meta para investir por mês (R$, opcional)", meta) { meta = it }
                Campo("Seu teto de gastos no cartão (R$)", limite) { limite = it }
                Campo("Dia em que a fatura costuma fechar", fechamento, KeyboardType.Number) { fechamento = it }
                if (erro.isNotEmpty()) Text(erro, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val dia = fechamento.trim().toIntOrNull() ?: 0
                if (fechamento.isNotBlank() && dia !in 0..31) {
                    erro = "O dia precisa ser de 1 a 31 (ou 0 para usar o mês do calendário)."
                } else {
                    Repo.definirPlano(
                        atual.copy(
                            renda = lerValor(renda) ?: 0,
                            fixos = lerValor(fixos) ?: 0,
                            limiteCartao = lerValor(limite) ?: 0,
                            fechamento = dia,
                            metaInvestir = lerValor(meta) ?: 0,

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
