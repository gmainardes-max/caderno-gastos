package br.com.mainardes.gastos

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Números do mês, todos em centavos. */
data class Metricas(
    val renda: Long,              // renda mensal (Meus números)
    val rendaExtra: Long,         // entradas que você marcou como "Renda extra"
    val rendaTotal: Long,         // renda + rendaExtra
    val pixEnviados: Long,        // saída PIX (da conta, fora do cartão)
    val rendaDoSalario: Boolean,  // true: a renda do mês veio do salário lançado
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
    /**
     * Dia de fechamento de cada mês ("2026-11" -> 26), quando você ajustou ou a fatura informou.
     * Os outros meses usam o dia padrão de Meus números.
     */
    @Volatile var porMes: Map<String, Int> = emptyMap()

    /** Último dia do mês da fatura. Dia 0 (ou 31) = fim do mês do calendário. */
    fun fim(m: YearMonth, padrao: Int): LocalDate {
        val d = porMes[m.toString()] ?: padrao
        return if (d in 1..31) m.atDay(minOf(d, m.lengthOfMonth())) else m.atEndOfMonth()
    }

    /** O mês começa no dia seguinte ao fechamento do mês anterior. */
    fun inicio(m: YearMonth, padrao: Int): LocalDate = fim(m.minusMonths(1), padrao).plusDays(1)

    fun mesDe(d: LocalDate, padrao: Int): YearMonth {
        var m = YearMonth.from(d)
        if (d.isAfter(fim(m, padrao))) m = m.plusMonths(1)
        else if (d.isBefore(inicio(m, padrao))) m = m.minusMonths(1)
        return m
    }

    fun mesDe(ms: Long, padrao: Int): YearMonth =
        mesDe(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate(), padrao)

    fun dias(m: YearMonth, padrao: Int): Int =
        (java.time.temporal.ChronoUnit.DAYS.between(inicio(m, padrao), fim(m, padrao)) + 1).toInt()

    fun ativo(padrao: Int) = padrao in 1..30 || porMes.isNotEmpty()
    fun ajustado(m: YearMonth) = porMes.containsKey(m.toString())
}

object Calculo {
    private val zona: ZoneId get() = ZoneId.systemDefault()
    private fun dia(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

    /** Pix da conta (o "Pix pago com o cartão" fica no cartão). */
    fun ehPix(l: Lanc) = l.cartao == null && (l.chaveLoja?.startsWith("PIX ") == true || l.desc.startsWith("Pix ", ignoreCase = true))
    private fun doDiaADia(l: Lanc) = l.tipo == Tipo.GASTO && !l.fixo && !Cats.ehCofrinho(l.cat) && !Cats.ehTransferencia(l.cat)
    private fun ehVariavel(l: Lanc) = doDiaADia(l) && !ehPix(l)
    private fun ehSaidaPix(l: Lanc) = doDiaADia(l) && ehPix(l)
    /** Estorno do cartão desconta do gasto; outras entradas que não são salário somam na renda. */
    private fun ehRendaExtra(l: Lanc) = l.tipo == Tipo.ENTRADA && !l.fixo && l.cartao == null

    fun inicioFatura(hoje: LocalDate, fechamento: Int): LocalDate {
        if (fechamento !in 1..28) return hoje.withDayOfMonth(1)
        val esteMes = hoje.withDayOfMonth(fechamento)
        return if (hoje.dayOfMonth >= fechamento) esteMes else esteMes.minusMonths(1)
    }

    fun calcular(todos: List<Lanc>, mes: YearMonth, p: Plano, hoje: LocalDate = LocalDate.now()): Metricas {
        val f = p.fechamento
        val doMes = todos.filter { Ciclo.mesDe(dia(it.quando), f) == mes }
        val estornos = doMes.filter { it.tipo == Tipo.ENTRADA && it.cartao != null && !Cats.ehTransferencia(it.cat) }.sumOf { it.valor }
        val variaveis = doMes.filter(::ehVariavel).sumOf { it.valor } - estornos
        val pix = doMes.filter(::ehSaidaPix).sumOf { it.valor }
        // Só soma na renda o que você marcou como salário ou renda extra.
        // Transferências entre suas contas e "Outras entradas" não somam.
        val extra = doMes.filter { it.tipo == Tipo.ENTRADA && it.cartao == null && it.cat == "extra" }.sumOf { it.valor }
        val salario = doMes.filter { it.tipo == Tipo.ENTRADA && it.cat == "salario" }.sumOf { it.valor }
        val rendaMes = if (salario > 0) salario else p.renda
        val rendaTotal = rendaMes + extra
        val diaADia = variaveis + pix
        // Guardado no mês: o que foi para os cofrinhos menos o que foi resgatado deles.
        val investido = doMes.filter { Cats.ehCofrinho(it.cat) }.sumOf { if (it.tipo == Tipo.GASTO) it.valor else -it.valor }

        val mesHoje = Ciclo.mesDe(hoje, f)
        val ehAtual = mesHoje == mes
        val diasNoMes = Ciclo.dias(mes, f)
        val passados = when {
            ehAtual -> (java.time.temporal.ChronoUnit.DAYS.between(Ciclo.inicio(mes, f), hoje) + 1).toInt()
            mes.isBefore(mesHoje) -> diasNoMes
            else -> 0
        }
        val media = if (passados > 0) diaADia / passados else 0L
        val projetadas = if (ehAtual && passados > 0) diaADia * diasNoMes / passados else diaADia
        val paraInvestir = rendaTotal - p.fixos - diaADia
        val paraInvestirProj = rendaTotal - p.fixos - projetadas
        val taxa = if (rendaTotal > 0) (paraInvestirProj * 100 / rendaTotal).toInt() else 0

        val porDia = if (p.metaInvestir > 0 && ehAtual) {
            val podeGastar = rendaTotal - p.fixos - p.metaInvestir - diaADia
            val restantes = (diasNoMes - passados + 1).coerceAtLeast(1)
            podeGastar / restantes
        } else null

        val anterior = mes.minusMonths(1)
        val limiteDia = if (ehAtual) passados else diasNoMes
        val inicioAnterior = Ciclo.inicio(anterior, f)
        val mesPassado = todos.filter {
            val d = dia(it.quando)
            Ciclo.mesDe(d, f) == anterior &&
                java.time.temporal.ChronoUnit.DAYS.between(inicioAnterior, d) < limiteDia && doDiaADia(it)
        }.sumOf { it.valor }

        val desde = Ciclo.inicio(mesHoje, f)
        val ate = Ciclo.fim(mesHoje, f)
        // só o ciclo atual: parcelas futuras já registradas ficam nos meses delas
        val cartao = todos.filter {
            it.tipo == Tipo.GASTO && it.cartao != null && !dia(it.quando).isBefore(desde) && !dia(it.quando).isAfter(ate)
        }.sumOf { it.valor }

        // Total guardado em todos os cofrinhos (até hoje).
        val totalGuardado = Cats.cofrinhos.sumOf { Repo.saldoCofrinho(it, todos) }
        val depois = 0L
        val custoMes = p.fixos + projetadas.coerceAtLeast(diaADia)
        val meses = if (custoMes > 0) totalGuardado.toDouble() / custoMes else null

        return Metricas(
            renda = rendaMes, rendaExtra = extra, rendaTotal = rendaTotal, pixEnviados = pix, rendaDoSalario = salario > 0,
            fixos = p.fixos, variaveis = variaveis, investido = investido,
            paraInvestir = paraInvestir, livre = paraInvestir - investido,
            ehMesAtual = ehAtual, diasPassados = passados, diasNoMes = diasNoMes,
            mediaDia = media, variaveisProjetadas = projetadas, paraInvestirProjetado = paraInvestirProj,
            taxaProjetada = taxa, meta = p.metaInvestir, porDiaParaMeta = porDia,
            mesPassadoMesmoDia = mesPassado,
            cartaoUsado = cartao, cartaoLimite = p.limiteCartao, cartaoDesde = desde,
            totalInvestido = totalGuardado, investidoDepois = depois, mesesDeReserva = meses,
        )
    }
}
