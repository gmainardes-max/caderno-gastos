package br.com.mainardes.gastos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as EstiloData
import java.time.temporal.ChronoUnit
import java.util.Locale

private val pt = Locale("pt", "BR")
private val CorFixos = Color(0xFF7D8A84)
private val CorVar = Color(0xFFD9822B)
private val CorInv = Color(0xFF2E8B57)

fun nomeMes(m: YearMonth): String =
    m.month.getDisplayName(EstiloData.FULL, pt).replaceFirstChar { it.uppercase() }

fun nomeMesCurto(m: YearMonth): String =
    m.month.getDisplayName(EstiloData.SHORT, pt).replace(".", "").replaceFirstChar { it.uppercase() }

/** Tudo o que a tela de fechamento mostra sobre um ciclo. */
class DadosFechamento(itens: List<Lanc>, val mes: YearMonth, val plano: Plano) {
    private val zona = ZoneId.systemDefault()
    private fun dia(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()
    val f = plano.fechamento
    val m = Calculo.calcular(itens, mes, plano)
    val inicio: LocalDate = Ciclo.inicio(mes, f)
    val fim: LocalDate = Ciclo.fim(mes, f)
    private val doMes = itens.filter { Ciclo.mesDe(it.quando, f) == mes }
    val variaveis = doMes.filter { it.tipo == Tipo.GASTO && !it.fixo && !Cats.ehCofrinho(it.cat) && !Cats.ehTransferencia(it.cat) }
    val fixosLancados = doMes.filter { it.tipo == Tipo.GASTO && it.fixo }.sumOf { it.valor }
    val porCategoria: List<Pair<String, Long>> = variaveis.groupBy { it.cat }
        .mapValues { (_, v) -> v.sumOf { it.valor } }.toList().sortedByDescending { it.second }
    val porDia: List<Long> = (0 until Ciclo.dias(mes, f)).map { i ->
        val d = inicio.plusDays(i.toLong())
        variaveis.filter { dia(it.quando) == d }.sumOf { it.valor }
    }
    val maiores = variaveis.sortedByDescending { it.valor }.take(5)
    val cartao = doMes.filter { it.tipo == Tipo.GASTO && it.cartao != null }.sumOf { it.valor }
    val cartaoAnterior = itens.filter { Ciclo.mesDe(it.quando, f) == mes.minusMonths(1) && it.tipo == Tipo.GASTO && it.cartao != null }
        .sumOf { it.valor }
    val historico: List<Pair<YearMonth, Metricas>> = (5 downTo 0).map { k ->
        val mm = mes.minusMonths(k.toLong()); mm to Calculo.calcular(itens, mm, plano)
    }
    val anterior = Calculo.calcular(itens, mes.minusMonths(1), plano)
    val temDados = doMes.isNotEmpty()
    /** Quanto foi investido no mês seguinte (a sobra deste mês vai para lá). */
    val investidoNoSeguinte = Calculo.calcular(itens, mes.plusMonths(1), plano).investido
}

/** Tela cheia com o fechamento de um ciclo da fatura. */
@Composable
fun TelaFechamento(mesInicial: YearMonth, onFechar: () -> Unit) {
    val itens by Repo.itens.collectAsState()
    val plano by Repo.plano.collectAsState()
    val todas by Cats.todas.collectAsState()
    var mes by remember { mutableStateOf(mesInicial) }
    val atual = Ciclo.mesDe(LocalDate.now(), plano.fechamento)
    val d = remember(itens, mes, plano) { DadosFechamento(itens, mes, plano) }
    val cs = MaterialTheme.colorScheme
    val dm = DateTimeFormatter.ofPattern("dd/MM")

    Dialog(onDismissRequest = onFechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = cs.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onFechar) { Text("‹ Voltar") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { mes = mes.minusMonths(1) }) { Text("‹", fontSize = 22.sp) }
                    TextButton(onClick = { mes = mes.plusMonths(1) }, enabled = mes.plusMonths(1).isBefore(atual)) { Text("›", fontSize = 22.sp) }
                }
                Column {
                    Text("FECHAMENTO", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, letterSpacing = 1.sp)
                    Text("${nomeMes(mes)} ${mes.year}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("Fatura de ${d.inicio.format(dm)} a ${d.fim.format(dm)}" + if (mes == atual) " · ainda aberta" else "",
                        color = cs.onSurfaceVariant)
                }

                if (!d.temDados) {
                    Quadro { Text("Sem lançamentos neste mês. Importe a fatura ou o extrato em PDF para preencher.", color = cs.onSurfaceVariant) }
                    return@Column
                }

                // 1. Resultado e para onde foi a renda
                Quadro {
                    val sobra = d.m.paraInvestir
                    Text(if (sobra >= 0) "SOBROU PARA INVESTIR" else "FALTOU", style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant, letterSpacing = 1.sp)
                    Text(reais(sobra), style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        color = if (sobra < 0) cs.error else cs.primary)
                    if (sobra > 0 && d.m.rendaTotal > 0)
                        Text("${sobra * 100 / d.m.rendaTotal}% da renda. Esse valor é para guardar em ${nomeMes(mes.plusMonths(1))}.",
                            color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(4.dp))
                    Rosca(
                        listOf(CorFixos to d.m.fixos, CorVar to d.m.variaveis, CorPix to d.m.pixEnviados,
                            cs.primary.copy(alpha = .45f) to sobra.coerceAtLeast(0)),
                        centro = reais0(d.m.rendaTotal), rotulo = "renda",
                    )
                    Legenda(CorFixos, "Gastos fixos", reais(d.m.fixos))
                    Legenda(Color.Transparent, "Renda mensal", reais(d.m.renda))
                    Legenda(CorVar, "Gastos variáveis (cartão e outros)", reais(d.m.variaveis))
                    Legenda(CorPix, "Saída PIX", reais(d.m.pixEnviados))
                    Legenda(cs.primary.copy(alpha = .45f), "Sobra", reais(sobra))
                    if (d.fixosLancados > 0) Text("Contas marcadas como fixas no mês: ${reais(d.fixosLancados)}.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }

                // 2. Sobra levada para o mês seguinte
                if (d.m.paraInvestir > 0 && mes.plusMonths(1) <= atual) {
                    val alvo = d.m.paraInvestir
                    val feito = d.investidoNoSeguinte
                    Quadro {
                        Text("Sobra guardada em ${nomeMes(mes.plusMonths(1))}", fontWeight = FontWeight.Bold)
                        BarraSimples(feito.toFloat() / alvo, CorInv)
                        Text(
                            if (feito >= alvo) "Feito: ${reais0(feito)} guardados nos cofrinhos. Meta cumprida."
                            else "${reais0(feito)} de ${reais0(alvo)} guardados. Faltam ${reais0(alvo - feito)}.",
                            color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }

                // 3. Comparativo com o mês anterior
                Quadro {
                    Text("Comparado a ${nomeMes(mes.minusMonths(1))}", fontWeight = FontWeight.Bold)
                    Comparacao("Gastos variáveis", d.anterior.variaveis, d.m.variaveis, menorEhMelhor = true)
                    Comparacao("Saída PIX", d.anterior.pixEnviados, d.m.pixEnviados, menorEhMelhor = true)
                    Comparacao("Sobra", d.anterior.paraInvestir, d.m.paraInvestir, menorEhMelhor = false)
                    Comparacao("Compras no cartão", d.cartaoAnterior, d.cartao, menorEhMelhor = true)
                    if (plano.limiteCartao > 0) {
                        val p = d.cartao.toFloat() / plano.limiteCartao
                        Spacer(Modifier.height(4.dp))
                        Text("Teto do cartão: ${(p * 100).toInt()}% de ${reais0(plano.limiteCartao)}",
                            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        BarraSimples(p, when { p >= .9f -> cs.error; p >= .7f -> Color(0xFFB86A14); else -> cs.primary })
                    }
                }

                // 4. Gastos por categoria
                if (d.porCategoria.isNotEmpty()) Quadro {
                    Text("Gastos do mês por categoria (cartão e Pix)", fontWeight = FontWeight.Bold)
                    val total = d.porCategoria.sumOf { it.second }
                    Rosca(d.porCategoria.map { (id, v) -> Color((todas.firstOrNull { it.id == id } ?: Cats.get(id)).cor) to v },
                        centro = reais0(total), rotulo = "variáveis")
                    val max = d.porCategoria.first().second
                    d.porCategoria.forEach { (id, v) ->
                        val c = todas.firstOrNull { it.id == id } ?: Cats.get(id)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.cor)))
                                Spacer(Modifier.width(8.dp))
                                Text(c.nome, modifier = Modifier.weight(1f))
                                Text(reais0(v), style = TextStyle(fontFeatureSettings = "tnum"))
                                Text("  ${v * 100 / total}%", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            BarraSimples(v.toFloat() / max, Color(c.cor), 6)
                        }
                    }
                }

                // 5. Gasto por dia
                Quadro {
                    Text("Gasto por dia", fontWeight = FontWeight.Bold)
                    val media = if (d.porDia.isNotEmpty()) d.porDia.sum() / d.porDia.size else 0L
                    Text("Média de ${reais0(media)} por dia. A linha tracejada é a média.",
                        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    BarrasDia(d.porDia, media, CorVar, cs.onSurfaceVariant)
                    Row {
                        Text(d.inicio.format(dm), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(d.fim.format(dm), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }

                // 6. Últimos 6 meses
                Quadro {
                    Text("Últimos 6 meses", fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(CorVar)); Spacer(Modifier.width(6.dp))
                        Text("Variáveis", style = MaterialTheme.typography.bodySmall); Spacer(Modifier.width(14.dp))
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(cs.primary)); Spacer(Modifier.width(6.dp))
                        Text("Sobra", style = MaterialTheme.typography.bodySmall)
                    }
                    BarrasMeses(d.historico.map { (mm, x) -> Triple(nomeMesCurto(mm), x.variaveis, x.paraInvestir.coerceAtLeast(0)) },
                        CorVar, cs.primary, cs.onSurfaceVariant)
                }

                // 7. Maiores gastos
                if (d.maiores.isNotEmpty()) Quadro {
                    Text("Maiores gastos", fontWeight = FontWeight.Bold)
                    d.maiores.forEachIndexed { i, l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}.", color = cs.onSurfaceVariant, modifier = Modifier.width(22.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.desc, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${(todas.firstOrNull { it.id == l.cat } ?: Cats.get(l.cat)).nome} · " +
                                    Instant.ofEpochMilli(l.quando).atZone(ZoneId.systemDefault()).format(dm),
                                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                            Text(reais(l.valor), style = TextStyle(fontFeatureSettings = "tnum", fontWeight = FontWeight.Medium))
                        }
                    }
                    Conselhos.horasDeTrabalho(d.m.variaveis + d.m.pixEnviados, d.m.renda)?.let {
                        Text("No mês, os gastos variáveis custaram $it do seu trabalho.",
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFFB86A14))
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun Quadro(content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface), border = BorderStroke(1.dp, cs.outline)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Legenda(cor: Color, rotulo: String, valor: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(cor))
        Spacer(Modifier.width(8.dp))
        Text(rotulo, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun Comparacao(rotulo: String, antes: Long, agora: Long, menorEhMelhor: Boolean) {
    val cs = MaterialTheme.colorScheme
    val dif = agora - antes
    val pct = if (antes != 0L) dif * 100 / kotlin.math.abs(antes) else null
    val bom = if (menorEhMelhor) dif < 0 else dif > 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(rotulo, modifier = Modifier.weight(1f), color = cs.onSurfaceVariant)
        Text(reais0(agora), style = TextStyle(fontFeatureSettings = "tnum"))
        Text(
            when { pct == null || dif == 0L -> "   —"; dif > 0 -> "   +$pct%"; else -> "   $pct%" },
            color = when { pct == null || dif == 0L -> cs.onSurfaceVariant; bom -> cs.primary; else -> cs.error },
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(64.dp),
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun BarraSimples(fracao: Float, cor: Color, altura: Int = 10) {
    Box(Modifier.fillMaxWidth().height(altura.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fracao.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(cor))
    }
}

/** Gráfico de rosca com o total no meio. */
@Composable
private fun Rosca(fatias: List<Pair<Color, Long>>, centro: String, rotulo: String) {
    val cs = MaterialTheme.colorScheme
    val total = fatias.sumOf { it.second.coerceAtLeast(0) }.toFloat()
    Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(160.dp)) {
            val espessura = size.minDimension * 0.16f
            val arco = Size(size.width - espessura, size.height - espessura)
            val canto = Offset(espessura / 2, espessura / 2)
            drawArc(cs.surfaceVariant, 0f, 360f, false, canto, arco, style = Stroke(espessura))
            if (total > 0) {
                var ang = -90f
                fatias.forEach { (cor, v) ->
                    if (v <= 0) return@forEach
                    val sweep = v / total * 360f
                    drawArc(cor, ang, (sweep - 1.2f).coerceAtLeast(0.5f), false, canto, arco, style = Stroke(espessura))
                    ang += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centro, fontWeight = FontWeight.Bold, style = TextStyle(fontSize = 17.sp, fontFeatureSettings = "tnum"))
            Text(rotulo, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

/** Barras por dia com a linha da média. */
@Composable
private fun BarrasDia(valores: List<Long>, media: Long, cor: Color, corLinha: Color) {
    val max = (valores.maxOrNull() ?: 0L).coerceAtLeast(1L).toFloat()
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = valores.size.coerceAtLeast(1)
        val passo = size.width / n
        val larg = (passo * 0.7f).coerceAtLeast(1f)
        valores.forEachIndexed { i, v ->
            if (v <= 0) return@forEachIndexed
            val h = v / max * size.height
            drawRoundRect(cor, Offset(i * passo + (passo - larg) / 2, size.height - h), Size(larg, h), CornerRadius(2f, 2f))
        }
        if (media > 0) {
            val y = size.height - media / max * size.height
            drawLine(corLinha, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        drawLine(corLinha.copy(alpha = .4f), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.5f)
    }
}

/** Duas barras por mês: variáveis e sobra. */
@Composable
private fun BarrasMeses(dados: List<Triple<String, Long, Long>>, corA: Color, corB: Color, corTexto: Color) {
    val max = dados.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(1L)?.toFloat() ?: 1f
    Column {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = dados.size.coerceAtLeast(1)
            val passo = size.width / n
            val larg = passo * 0.3f
            dados.forEachIndexed { i, (_, a, b) ->
                val x = i * passo + passo / 2
                val ha = a / max * size.height
                val hb = b / max * size.height
                if (ha > 0) drawRoundRect(corA, Offset(x - larg - 2f, size.height - ha), Size(larg, ha), CornerRadius(3f, 3f))
                if (hb > 0) drawRoundRect(corB, Offset(x + 2f, size.height - hb), Size(larg, hb), CornerRadius(3f, 3f))
            }
            drawLine(corTexto.copy(alpha = .4f), Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.5f)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            dados.forEach { (rot, _, _) ->
                Text(rot, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = corTexto,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Aviso no topo da tela: o mês anterior fechou. */
@Composable
fun AvisoFechou(mes: YearMonth, sobra: Long, onVer: () -> Unit, onDispensar: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = cs.primary)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${nomeMes(mes)} fechou", color = cs.onPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(
                if (sobra > 0) "Sobraram ${reais0(sobra)}. Esse é o valor para guardar este mês."
                else "O mês fechou com ${reais0(-sobra)} acima da renda.",
                color = cs.onPrimary.copy(alpha = .9f),
            )
            Row {
                TextButton(onClick = onVer) { Text("Ver fechamento", color = cs.onPrimary, fontWeight = FontWeight.Bold) }
                TextButton(onClick = onDispensar) { Text("Depois", color = cs.onPrimary.copy(alpha = .8f)) }
            }
        }
    }
}

/** Quadro do mês atual: investir a sobra do mês anterior. */
@Composable
fun InvestirSobra(mesAnterior: YearMonth, sobra: Long, investido: Long, onRegistrar: () -> Unit, onVerFechamento: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface), border = BorderStroke(1.dp, cs.outline)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(CorInv))
                Spacer(Modifier.width(8.dp))
                Text("GUARDAR A SOBRA DE ${nomeMes(mesAnterior).uppercase(pt)}", style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onVerFechamento) { Text("Fechamento") }
            }
            val falta = (sobra - investido).coerceAtLeast(0)
            Text(if (falta > 0) "Faltam ${reais(falta)}" else "Sobra guardada ✓",
                style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                color = if (falta > 0) cs.onSurface else CorInv)
            BarraSimples(investido.toFloat() / sobra, CorInv)
            Text("${reais0(investido)} de ${reais0(sobra)} guardados. Escolha o cofrinho: investimentos, reserva, viagem…",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (falta > 0) TextButton(onClick = onRegistrar) { Text("+ Guardar dinheiro") }
        }
    }
}

/** Dias desde o início do ciclo (para saber se o mês anterior acabou de fechar). */
fun diasNoCiclo(hoje: LocalDate, f: Int): Long = ChronoUnit.DAYS.between(Ciclo.inicio(Ciclo.mesDe(hoje, f), f), hoje)
