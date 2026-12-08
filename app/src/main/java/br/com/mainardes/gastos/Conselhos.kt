package br.com.mainardes.gastos

import java.time.LocalDate

/** Frases de economia no tom do pai pão-duro. Textos originais. */
object Conselhos {
    val frases = listOf(
        "Luz acesa sem ninguém no cômodo é dinheiro saindo pela tomada.",
        "Antes de comprar, pergunta: eu preciso ou eu quero? Se for \"quero\", espera uma semana.",
        "Promoção boa é a da coisa que você não precisava e não comprou.",
        "R$ 3 aqui, R$ 3 ali, e no fim do mês virou um jantar fora.",
        "50% de desconto em algo que você não ia comprar é 50% de gasto.",
        "Dinheiro investido trabalha enquanto você dorme. Dinheiro gasto dorme pra sempre.",
        "Cartão de crédito não é renda extra. É o salário do mês que vem chegando adiantado.",
        "Marmita de casa é a renda fixa mais segura que existe.",
        "Parcelar sem juros ainda cobra juros de arrependimento.",
        "Quem guarda o pouco nunca precisa pedir o muito.",
        "Antes de passar o cartão, conta quantas horas de trabalho isso custa.",
        "O posto não sobe o preço só pra você. Mas o pé pesado no acelerador sobe.",
        "Assinatura que você não usa é aluguel de coisa nenhuma.",
        "Sobrou no fim do mês? Não é dinheiro livre, é dinheiro que ainda não foi investido.",
        "Mercado com fome é compra dobrada. Come antes, compra depois.",
        "Troco também é dinheiro. Junta que vira investimento.",
        "Quem não anota o que gasta acha que o dinheiro some sozinho.",
        "Cafezinho todo dia não é cafezinho, é uma conta fixa disfarçada.",
    )

    fun doDia(hoje: LocalDate = LocalDate.now(), avanco: Int = 0): String =
        frases[Math.floorMod(hoje.toEpochDay().toInt() + avanco, frases.size)]

    /** Horas de trabalho para pagar um valor, considerando 22 dias de 8 horas no mês. */
    fun horasDeTrabalho(valor: Long, renda: Long): String? {
        if (renda <= 0 || valor <= 0) return null
        val minutos = valor * 176 * 60 / renda
        val h = minutos / 60
        val m = minutos % 60
        return when {
            h == 0L && m == 0L -> "menos de 1 minuto"
            h == 0L -> "$m min"
            m == 0L -> "${h}h"
            else -> "${h}h${"%02d".format(m)}"
        }
    }
}
