package br.com.mainardes.gastos

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Números do mês, todos em centavos. */
data class Metricas(
    val renda: Long,
    val fixos: Long,              // do plano (ex.: R$ 2.400)
    val variaveis: Long,          // gastos lançados que não são fixos nem investimento
    val investido: Long,          // lançamentos na categoria Investimento
    val paraInvestir: Long,       // renda - fixos - variáveis
    val livre: Long,              // paraInvestir - investido
    val ehMesAtual: Boolean,
    val diasPassados: Int,
    val diasNoMes: Int,
    val mediaDia: Long,           // variáveis por dia
    val variaveisProjetadas: Long,
    val paraInvestirProjetado: Long,
    val taxaProjetada: Int,       // % da renda que sobra no ritmo atual
    val meta: Long,
    val porDiaParaMeta: Long?,    // quanto ainda dá para gastar por dia mantendo a meta
    val mesPassadoMesmoDia: Long, // variáveis do mês anterior até o mesmo dia
    val cartaoUsado: Long,
    val cartaoLimite: Long,
    val cartaoDesde: LocalDate,
    val totalInvestido: Long,       // informado + investimentos lançados depois
    val investidoDepois: Long,      // investimentos lançados desde que o total foi informado
    val mesesDeReserva: Double?,    // quantos meses do seu custo de vida o investido cobre
)

/**
 * Mês do app = ciclo da fatura. Com fechamento no dia 27, "Novembro" vai de 27/10 a 26/11.
 * Sem dia de fechamento (0 ou 1), usa o mês do calendário.
 */
object Ciclo {
    private fun usa(f: Int) = f in 2..28

    fun mesDe(d: LocalDate, f: Int): YearMonth =
        if (usa(f) && d.dayOfMonth >= f) YearMonth.from(d).plusMonths(1) else YearMonth.from(d)

    fun mesDe(ms: Long, f: Int): YearMonth =
        mesDe(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate(), f)

    fun inicio(m: YearMonth, f: Int): LocalDate = if (usa(f)) m.minusMonths(1).atDay(f) else m.atDay(1)
    fun fim(m: YearMonth, f: Int): LocalDate = if (usa(f)) m.atDay(f).minusDays(1) else m.atEndOfMonth()
    fun dias(m: YearMonth, f: Int): Int = (java.time.temporal.ChronoUnit.DAYS.between(inicio(m, f), fim(m, f)) + 1).toInt()
}

object Calculo {
    private val zona: ZoneId get() = ZoneId.systemDefault()
    private fun dia(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

    private fun ehVariavel(l: Lanc) = l.tipo == Tipo.GASTO && !l.fixo && l.cat != "invest"

    fun inicioFatura(hoje: LocalDate, fechamento: Int): LocalDate {
        if (fechamento !in 1..28) return hoje.withDayOfMonth(1)
        val esteMes = hoje.withDayOfMonth(fechamento)
        return if (hoje.dayOfMonth >= fechamento) esteMes else esteMes.minusMonths(1)
    }

    fun calcular(todos: List<Lanc>, mes: YearMonth, p: Plano, hoje: LocalDate = LocalDate.now()): Metricas {
        val f = p.fechamento
        val doMes = todos.filter { Ciclo.mesDe(dia(it.quando), f) == mes }
        val variaveis = doMes.filter(::ehVariavel).sumOf { it.valor }
        val investido = doMes.filter { it.tipo == Tipo.GASTO && it.cat == "invest" }.sumOf { it.valor }

        val mesHoje = Ciclo.mesDe(hoje, f)
        val ehAtual = mesHoje == mes
        val diasNoMes = Ciclo.dias(mes, f)
        val passados = when {
            ehAtual -> (java.time.temporal.ChronoUnit.DAYS.between(Ciclo.inicio(mes, f), hoje) + 1).toInt()
            mes.isBefore(mesHoje) -> diasNoMes
            else -> 0
        }
        val media = if (passados > 0) variaveis / passados else 0L
        val projetadas = if (ehAtual && passados > 0) variaveis * diasNoMes / passados else variaveis
        val paraInvestir = p.renda - p.fixos - variaveis
        val paraInvestirProj = p.renda - p.fixos - projetadas
        val taxa = if (p.renda > 0) (paraInvestirProj * 100 / p.renda).toInt() else 0

        val porDia = if (p.metaInvestir > 0 && ehAtual) {
            val podeGastar = p.renda - p.fixos - p.metaInvestir - variaveis
            val restantes = (diasNoMes - passados + 1).coerceAtLeast(1)
            podeGastar / restantes
        } else null

        val anterior = mes.minusMonths(1)
        val limiteDia = if (ehAtual) passados else diasNoMes
        val inicioAnterior = Ciclo.inicio(anterior, f)
        val mesPassado = todos.filter {
            val d = dia(it.quando)
            Ciclo.mesDe(d, f) == anterior &&
                java.time.temporal.ChronoUnit.DAYS.between(inicioAnterior, d) < limiteDia && ehVariavel(it)
        }.sumOf { it.valor }

        val desde = if (f in 2..28) Ciclo.inicio(mesHoje, f) else inicioFatura(hoje, f)
        val cartao = todos.filter {
            it.tipo == Tipo.GASTO && it.cartao != null && !dia(it.quando).isBefore(desde)
        }.sumOf { it.valor }

        val depois = todos.filter { it.tipo == Tipo.GASTO && it.cat == "invest" && it.quando >= p.investidoDesde }
            .sumOf { it.valor }
        val custoMes = p.fixos + projetadas.coerceAtLeast(variaveis)
        val meses = if (custoMes > 0) (p.investido + depois).toDouble() / custoMes else null

        return Metricas(
            renda = p.renda, fixos = p.fixos, variaveis = variaveis, investido = investido,
            paraInvestir = paraInvestir, livre = paraInvestir - investido,
            ehMesAtual = ehAtual, diasPassados = passados, diasNoMes = diasNoMes,
            mediaDia = media, variaveisProjetadas = projetadas, paraInvestirProjetado = paraInvestirProj,
            taxaProjetada = taxa, meta = p.metaInvestir, porDiaParaMeta = porDia,
            mesPassadoMesmoDia = mesPassado,
            cartaoUsado = cartao, cartaoLimite = p.limiteCartao, cartaoDesde = desde,
            totalInvestido = p.investido + depois, investidoDepois = depois, mesesDeReserva = meses,
        )
    }
}
