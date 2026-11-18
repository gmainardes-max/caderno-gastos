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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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

private val Verde = Color(0xFF1E7A57)
private val Ambar = Color(0xFFB86A14)

@Composable
fun AppTema(content: @Composable () -> Unit) {
    val cores = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF52C08E), onPrimary = Color(0xFF08130E),
        primaryContainer = Color(0xFF1B3A2C), onPrimaryContainer = Color(0xFFE6EEEA),
        secondaryContainer = Color(0xFF1B3A2C), onSecondaryContainer = Color(0xFFE6EEEA),
        background = Color(0xFF0E1412), onBackground = Color(0xFFE6EEEA),
        surface = Color(0xFF17201C), onSurface = Color(0xFFE6EEEA),
        surfaceVariant = Color(0xFF26322D), onSurfaceVariant = Color(0xFF93A59D),
        surfaceContainerLow = Color(0xFF17201C),
        outline = Color(0xFF26322D), error = Color(0xFFEE7A70),
    ) else lightColorScheme(
        primary = Verde, onPrimary = Color.White,
        primaryContainer = Color(0xFFDDEFE6), onPrimaryContainer = Color(0xFF14211D),
        secondaryContainer = Color(0xFFDDEFE6), onSecondaryContainer = Color(0xFF14211D),
        background = Color(0xFFF3F6F4), onBackground = Color(0xFF14211D),
        surface = Color.White, onSurface = Color(0xFF14211D),
        surfaceVariant = Color(0xFFDCE4E0), onSurfaceVariant = Color(0xFF5D6E67),
        surfaceContainerLow = Color.White,
        outline = Color(0xFFDCE4E0), error = Color(0xFFBF3B33),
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
) {
    val itens by Repo.itens.collectAsState()
    val orcamento by Repo.orcamento.collectAsState()
    var mes by remember { mutableStateOf(YearMonth.now()) }
    var filtro by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf<Lanc?>(null) }
    var novo by remember { mutableStateOf(false) }
    var editarOrcamento by remember { mutableStateOf(false) }
    val leitura = remember(retomadas) { leituraAtiva() }
    val sms = remember(retomadas) { smsPermitido() }

    val doMes = remember(itens, mes) { itens.filter { YearMonth.from(dataDe(it.quando)) == mes } }
    val gastos = doMes.filter { it.tipo == Tipo.GASTO }
    val totalGastos = gastos.sumOf { it.valor }
    val totalEntradas = doMes.filter { it.tipo == Tipo.ENTRADA }.sumOf { it.valor }
    val lista = doMes.filter { filtro == null || it.cat == filtro }.sortedByDescending { it.quando }
    val porDia = lista.groupBy { dataDe(it.quando).toLocalDate() }
    val cs = MaterialTheme.colorScheme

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
                Cabecalho(mes,
                    anterior = { mes = mes.minusMonths(1); filtro = null },
                    proximo = { mes = mes.plusMonths(1); filtro = null })
            }
            if (!leitura || !sms) item { Configuracao(leitura, sms, onAtivarLeitura, onImportarSms) }
            item {
                Resumo(totalGastos, totalEntradas, orcamento, gastos.size,
                    gastos.maxOfOrNull { it.valor } ?: 0L) { editarOrcamento = true }
            }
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
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
                    if (sms) TextButton(onClick = onImportarSms) { Text("Buscar nos SMS") }
                    if (doMes.isNotEmpty()) TextButton(onClick = { onExportar(mes) }) { Text("Baixar planilha") }
                }
            }
        }
    }

    if (novo || editando != null) {
        Editor(editando, mes) { novo = false; editando = null }
    }
    if (editarOrcamento) {
        DialogoOrcamento(orcamento) { editarOrcamento = false }
    }
}

@Composable
private fun Cabecalho(mes: YearMonth, anterior: () -> Unit, proximo: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Caderno de Gastos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f))
        TextButton(onClick = anterior) { Text("‹", fontSize = 22.sp) }
        Text(
            mes.month.getDisplayName(EstiloData.SHORT, ptBR).replace(".", "").replaceFirstChar { it.uppercase() } + " ${mes.year}",
            fontWeight = FontWeight.SemiBold,
        )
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
                "Se o Android avisar \"Configuração restrita\": abra Configurações › Apps › Caderno de Gastos, " +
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
private fun Resumo(gastos: Long, entradas: Long, orcamento: Long, qtd: Int, maior: Long, onOrcamento: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Painel {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("GASTO NO MÊS", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, letterSpacing = 1.sp)
            Text(reais(gastos), style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
            if (orcamento > 0) {
                val p = gastos.toFloat() / orcamento
                Barra(p, when { p > 1f -> cs.error; p > .85f -> Ambar; else -> cs.primary }, 10)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val resto = orcamento - gastos
                    Text(
                        if (resto >= 0) "Restam ${reais0(resto)} de ${reais0(orcamento)}"
                        else "Passou ${reais0(-resto)} do orçamento de ${reais0(orcamento)}",
                        color = if (resto >= 0) cs.onSurfaceVariant else cs.error,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOrcamento) { Text("Alterar") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sem orçamento para o mês", color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = onOrcamento) { Text("Definir orçamento") }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Numero("Entradas", if (entradas > 0) reais0(entradas) else "—", Modifier.weight(1f))
                Numero("Saldo", reais0(entradas - gastos), Modifier.weight(1f),
                    cor = if (entradas - gastos < 0 && entradas > 0) cs.error else null)
                Numero("Maior gasto", if (qtd > 0) reais0(maior) else "—", Modifier.weight(1f))
            }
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
    val cs = MaterialTheme.colorScheme
    val soma = gastos.groupBy { it.cat }.mapValues { (_, v) -> v.sumOf { it.valor } }
        .toList().sortedByDescending { it.second }
    val max = soma.maxOfOrNull { it.second } ?: 1L
    Painel {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text("Por categoria", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (filtro != null) "Toque de novo para ver tudo" else "Toque para filtrar",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            soma.forEach { (id, v) ->
                val c = Cats.get(id)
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
    val c = Cats.get(l.cat)
    val hora = dataDe(l.quando).toLocalTime()
    val detalhe = listOfNotNull(
        c.nome,
        l.cartao?.let { "cartão $it" },
        if (l.origem == "manual") null else "%02d:%02d".format(hora.hour, hora.minute),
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
        val d = if (YearMonth.from(hoje) == mes) LocalDateTime.now() else mes.atDay(1).atTime(12, 0)
        d.atZone(zona).toInstant().toEpochMilli()
    }
    var valor by remember { mutableStateOf(orig?.let { brl.format(it.valor / 100.0) } ?: "") }
    var desc by remember { mutableStateOf(orig?.desc ?: "") }
    var tipo by remember { mutableStateOf(orig?.tipo ?: Tipo.GASTO) }
    var cat by remember { mutableStateOf(orig?.cat ?: "alim") }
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
            OutlinedTextField(valor, { valor = it }, label = { Text("Valor (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(fontSize = 22.sp, fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth())
            OutlinedTextField(desc, { desc = it }, label = { Text("Descrição") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            if (tipo == Tipo.GASTO) {
                Text("Categoria", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Cats.gastos.forEach { c ->
                        FilterChip(
                            selected = cat == c.id, onClick = { cat = c.id },
                            label = { Text(c.nome) },
                            leadingIcon = {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor)))
                            },
                        )
                    }
                }
                if (orig?.chaveLoja != null && orig.tipo == Tipo.GASTO) {
                    Text("Se trocar a categoria, as próximas compras em ${orig.desc} vão para a mesma categoria.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
            OutlinedTextField(data, { data = it }, label = { Text("Data (dd/mm/aaaa)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth())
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
                                if (orig == null) {
                                    Repo.adicionar(Lanc(Repo.novoId(), tipo, v, quando, descFinal, catFinal,
                                        "manual", null, null, null))
                                } else {
                                    Repo.atualizar(
                                        orig.copy(tipo = tipo, valor = v, quando = quando, desc = descFinal, cat = catFinal),
                                        aprender = orig.cat != catFinal,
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
}

@Composable
private fun DialogoOrcamento(atual: Long, onFechar: () -> Unit) {
    var texto by remember { mutableStateOf(if (atual > 0) brl.format(atual / 100.0) else "") }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Orçamento do mês") },
        text = {
            OutlinedTextField(texto, { texto = it }, label = { Text("Valor (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        },
        confirmButton = {
            TextButton(onClick = { Repo.definirOrcamento(lerValor(texto)?.coerceAtLeast(0) ?: 0); onFechar() }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}
