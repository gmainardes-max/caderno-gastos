package br.com.mainardes.gastos

import android.app.Notification
import android.os.Bundle
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * Lê os textos do Bradesco.
 *
 * SMS / RCS do Bradesco Cartões:
 *   BRADESCO CARTOES: COMPRA APROVADA NO CARTAO FINAL 1234 EM 17/11/2026 21:36.
 *   VALOR DE R$ 227,38 SUPERMERCADO EXEMPLO       CURITIBA.
 *   (formato novo, parcelado) ... EM 16/12/2026 00:19 NO VALOR DE R$ 358,00 EM 2 X MP*EVOLS      OSASCO.
 *
 * Notificação do app Bradesco:
 *   Pix recebido — Você recebeu um Pix de R$ 0,01 de FULANO
 */
object Leitor {

    private val CARTAO = Regex(
        """COMPRA APROVADA NO CARTAO FINAL (\d{4}) EM (\d{2})/(\d{2})/(\d{4}) (\d{2}):(\d{2})\.?\s*(?:NO\s+)?VALOR DE R\$\s?([\d.]+,\d{2})(?:\s+EM\s+(\d{1,2})\s*X)?\s+([^\n]+?)\.?[ \t]*(?=BRADESCO CARTOES|$)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val VALOR = Regex("""R\$\s?([\d.]+,\d{2})""")
    private val NOME_PIX = Regex("""R\$\s?[\d.]+,\d{2}\s+(?:de|para|a)\s+(.+)""", RegexOption.IGNORE_CASE)
    private val RECEBIDO = Regex("""receb""", RegexOption.IGNORE_CASE)
    private val ENVIADO = Regex("""envi|realiz|pagamento|pagou|transferiu|transfer[êe]ncia""", RegexOption.IGNORE_CASE)

    /** Apps de banco, carteiras e SMS cujas notificações o app tenta ler. */
    private val BANCOS = setOf(
        "com.nu.production", "br.com.intermedium", "com.itau", "br.com.bb.android", "br.com.gabba.Caixa",
        "br.gov.caixa.tem", "com.santander.app", "com.c6bank.app", "com.picpay", "com.mercadopago.wallet",
        "br.com.uol.ps.myaccount", "com.bradesco", "br.com.bradesco.next", "br.com.bradseg.segurosbradesco",
    )
    private val CARTEIRAS = setOf("com.samsung.android.spay", "com.google.android.apps.walletnfcrel")
    private val MENSAGENS = setOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms")
    private val PALAVRAS_BANCO = listOf("bank", "banco", "itau", "nubank", "inter", "santander", "caixa", "bradesco", "sicoob", "sicredi", "btg", "neon", "original")

    private fun ehApp(pacote: String, lista: Set<String>) = lista.any { pacote == it || pacote.startsWith("$it.") }
    private fun ehBanco(pacote: String) = ehApp(pacote, BANCOS) || PALAVRAS_BANCO.any { pacote.lowercase().contains(it) }

    private val IGNORAR = Regex(
        """fatura|vencimento|vence |oferta|desconto|cashback|ganhou|pontos|agendad|estorn|recusad|negad|n[ãa]o aprovad|cancelad|limite dispon|empr[ée]stimo|seguro|rendeu|rendimento|investimento dispon|c[óo]digo|token|senha""",
        RegexOption.IGNORE_CASE)
    private val ENTRADA = Regex("""recebeu|recebid[oa]|transfer[êe]ncia recebida|cr[ée]dito em conta|dep[óo]sito""", RegexOption.IGNORE_CASE)
    private val SAIDA_PIX = Regex("""pix.*(enviad|realizad|feito|pago)|(enviou|fez|realizou|pagou).*pix|transfer[êe]ncia (enviada|realizada)|voc[êe] enviou|enviad[oa] com sucesso""", RegexOption.IGNORE_CASE)
    private val COMPRA = Regex("""compra|aprovad|d[ée]bito|cr[ée]dito|pagamento (aprovado|realizado)""", RegexOption.IGNORE_CASE)
    private val FINAL = Regex("""final\s*(\d{4})""", RegexOption.IGNORE_CASE)
    private val LOJA_EM = Regex("""\b(?:em|no|na)\s+([A-Z0-9*][^\n.,;]{2,40}?)(?:\s+(?:no valor|de R\$|valor|R\$|aprovad|(?:para|no|com|pelo) (?:o |seu )?cart)|[.,;\n]|$)""")
    private val NOME_PARA = Regex("""\b(?:para|a)\s+([A-ZÀ-Ú][^\n.,;]{2,50}?)(?:\s+(?:no valor|de R\$|R\$)|[.,;\n]|$)""")
    private val NOME_DE = Regex("""\b(?:de|do|da)\s+([A-ZÀ-Ú][^\n.,;]{2,50}?)(?:\s+(?:no valor|de R\$|R\$)|[.,;\n]|$)""")

    /**
     * Leitura para outros bancos e carteiras digitais: procura um valor em R$ e entende se é
     * compra no cartão, Pix enviado ou dinheiro recebido. Funciona com a maioria dos avisos,
     * mas o texto de cada banco é diferente; o que não for reconhecido é ignorado.
     */
    fun generico(pacote: String, titulo: String, texto: String, postado: Long): Lanc? {
        val carteira = ehApp(pacote, CARTEIRAS)
        val sms = ehApp(pacote, MENSAGENS)
        if (!carteira && !sms && !ehBanco(pacote)) return null
        val tudo = "$titulo\n$texto"
        val m = VALOR.find(tudo) ?: return null
        val valor = centavos(m.groupValues[1]) ?: return null
        if (valor <= 0 || IGNORAR.containsMatchIn(tudo)) return null
        if (sms && !PALAVRAS_BANCO.any { tudo.lowercase().contains(it) } && !tudo.contains("pix", true)) return null

        val tipo: Tipo
        val ehPix: Boolean
        when {
            carteira -> { tipo = Tipo.GASTO; ehPix = false }
            ENTRADA.containsMatchIn(tudo) -> { tipo = Tipo.ENTRADA; ehPix = tudo.contains("pix", true) }
            SAIDA_PIX.containsMatchIn(tudo) -> { tipo = Tipo.GASTO; ehPix = true }
            COMPRA.containsMatchIn(tudo) -> { tipo = Tipo.GASTO; ehPix = false }
            else -> return null
        }
        // Nome da loja ou da pessoa
        val nome: String? = when {
            carteira -> texto.substringBefore("R$").trim().trimEnd('-', '·', ':').trim().ifEmpty { null }
            tipo == Tipo.ENTRADA -> NOME_DE.findAll(texto).map { it.groupValues[1].trim() }.firstOrNull { !it.startsWith("R$") }
            ehPix -> NOME_PARA.find(texto)?.groupValues?.get(1)?.trim()
            else -> LOJA_EM.find(texto)?.groupValues?.get(1)?.trim()
        }
        val cartao = if (tipo == Tipo.GASTO && !ehPix) FINAL.find(tudo)?.groupValues?.get(1) ?: "" else null
        val desc = when {
            tipo == Tipo.ENTRADA && nome != null -> (if (ehPix) "Pix de " else "Recebido de ") + bonito(nome)
            tipo == Tipo.ENTRADA -> if (ehPix) "Pix recebido" else "Dinheiro recebido"
            ehPix && nome != null -> "Pix para ${bonito(nome)}"
            ehPix -> "Pix enviado"
            nome != null -> bonito(nome)
            else -> "Compra no cartão"
        }
        val ck = when {
            nome == null -> null
            ehPix || tipo == Tipo.ENTRADA -> "PIX " + chaveLoja(nome)
            else -> chaveLoja(nome)
        }
        val cat = when {
            tipo == Tipo.ENTRADA -> Repo.sugerirCategoriaEntrada(ck)
            ck != null -> Repo.sugerirCategoria(ck, (nome ?: "").uppercase())
            else -> "outros"
        }
        return Lanc(
            id = Repo.novoId(), tipo = tipo, valor = valor, quando = postado, desc = desc, cat = cat,
            origem = "notificacao", chave = "G|${tipo.name}|$valor|${postado / 120_000}",
            cartao = cartao, chaveLoja = ck,
            fixo = Repo.ehLojaFixa(ck, entrada = tipo == Tipo.ENTRADA),
        )
    }

    fun centavos(s: String): Long? =
        s.replace(".", "").replace(",", ".").toBigDecimalOrNull()
            ?.movePointRight(2)?.toLong()

    /** Nome legível: "POSTO PETROPARK" -> "Posto Petropark". */
    fun bonito(s: String): String = s.lowercase(Locale("pt", "BR"))
        .split(' ').filter { it.isNotBlank() }
        .joinToString(" ") { p -> p.replaceFirstChar { it.titlecase(Locale("pt", "BR")) } }

    /** Quando a notificação junta os espaços, a cidade fica grudada na loja ("BRAVES CURITIBA"). */
    private val CIDADES = listOf(
        "SAO JOSE DOS PINHAIS", "BALNEARIO CAMBORIU", "PONTAL DO PARANA", "FOZ DO IGUACU", "RIO DE JANEIRO",
        "BELO HORIZONTE", "PORTO ALEGRE", "CAMPO LARGO", "PONTA GROSSA", "FAZENDA RIO GRANDE", "SAO PAULO",
        "ALMIRANTE TAMANDARE", "CURITIBA", "PINHAIS", "COLOMBO", "ARAUCARIA", "LONDRINA", "MARINGA", "CASCAVEL",
        "FLORIANOPOLIS", "JOINVILLE", "MATINHOS", "GUARATUBA", "BRASILIA", "OSASCO", "BARUERI", "LAPA",
    )

    private fun semCidade(s: String): String {
        val u = s.uppercase()
        for (c in CIDADES) if (u.endsWith(" $c") && u.length > c.length + 2) return s.dropLast(c.length).trim()
        return s
    }

    fun chaveLoja(loja: String): String =
        loja.uppercase().replace(Regex("[^A-Z ]"), " ").replace(Regex("\\s+"), " ").trim().take(24)

    /**
     * Todas as compras de cartão encontradas num texto (pode ter várias mensagens juntas).
     * Compra parcelada ("EM 2 X") vira uma parcela por mês: a 1ª no mês da compra e as
     * outras como parcela futura nos meses seguintes, todas com o mesmo grupo.
     */
    fun compras(texto: String, origem: String): List<Lanc> =
        CARTAO.findAll(texto).flatMap { m ->
            val g = m.groupValues
            val c = compra(g, origem) ?: return@flatMap emptySequence<Lanc>()
            val n = g[8].toIntOrNull()?.takeIf { it in 2..48 } ?: 1
            (if (n > 1) parcelar(c, n) else listOf(c)).asSequence()
        }.toList()

    /** Divide o valor total em [n] parcelas (os centavos que sobram ficam na 1ª). */
    fun parcelar(compra: Lanc, n: Int): List<Lanc> {
        val padrao = Repo.plano.value.fechamento
        val zona = ZoneId.systemDefault()
        val dataCompra = Instant.ofEpochMilli(compra.quando).atZone(zona).toLocalDateTime()
        val mes1 = Ciclo.mesDe(dataCompra.toLocalDate(), padrao)
        val cada = compra.valor / n
        val primeira = compra.valor - cada * (n - 1)
        val grupo = "PARC|" + (compra.chave ?: compra.id)
        return (1..n).map { k ->
            val desc = "${compra.desc} ($k/$n)"
            if (k == 1) compra.copy(valor = primeira, desc = desc, chave = compra.chave?.let { "$it|1/$n" }, grupo = grupo)
            else {
                // Mesmo dia da compra nos meses seguintes; se esse dia cair em outro ciclo da fatura,
                // usa um dia no meio do ciclo certo.
                val alvo = mes1.plusMonths((k - 1).toLong())
                var d = dataCompra.plusMonths((k - 1).toLong())
                if (Ciclo.mesDe(d.toLocalDate(), padrao) != alvo) d = Ciclo.fim(alvo, padrao).minusDays(5).atTime(12, 0)
                compra.copy(
                    id = Repo.novoId(), valor = cada, desc = desc,
                    quando = d.atZone(zona).toInstant().toEpochMilli(),
                    origem = "previsto", pendente = false, grupo = grupo,
                    chave = "PREV|${compra.cartao}|$cada|$k/$n|${compra.chaveLoja}|${compra.quando / 60_000}",
                )
            }
        }
    }

    /** Prefixos de maquininha/intermediador que não fazem parte do nome da loja. */
    private val PREFIXO = Regex("""^(?:MP|PG|PAG|EBN|EC|SUMUP|SUM|STONE|CIELO|PICPAY|PP)\s*\*\s*""", RegexOption.IGNORE_CASE)

    private fun compra(g: List<String>, origem: String): Lanc? {
        val cartao = g[1]
        val (dd, mm, aaaa, hh, mi) = listOf(g[2], g[3], g[4], g[5], g[6]).map { it.toInt() }
        val valor = centavos(g[7]) ?: return null
        val bruto = g[9].trim()
        // Loja e cidade vêm separadas por vários espaços; telefones no fim são removidos.
        val partes = bruto.split(Regex("\\s{2,}"))
        var loja = if (partes.size >= 2) partes.dropLast(1).joinToString(" ") else semCidade(bruto)
        loja = loja.replace(Regex("""\s*\+?\d{8,}\s*$"""), "").trim().ifEmpty { bruto }
        val quando = try {
            LocalDateTime.of(aaaa, mm, dd, hh, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (e: Exception) { return null }
        val ck = chaveLoja(loja)
        return Lanc(
            id = Repo.novoId(),
            tipo = Tipo.GASTO,
            valor = valor,
            quando = quando,
            desc = bonito(loja.replace(PREFIXO, "").ifBlank { loja }),
            cat = Repo.sugerirCategoria(ck, loja.uppercase()),
            origem = origem,
            chave = "C|$cartao|%04d%02d%02d%02d%02d|$valor".format(aaaa, mm, dd, hh, mi),
            cartao = cartao,
            chaveLoja = ck,
            fixo = Repo.ehLojaFixa(ck),
        )
    }

    /** Pix do app Bradesco (recebido = entrada, enviado = gasto). */
    fun pix(pacote: String, titulo: String, texto: String, postado: Long): Lanc? {
        if (!pacote.contains("bradesco", ignoreCase = true)) return null
        val tudo = "$titulo $texto"
        if (!tudo.contains("pix", ignoreCase = true)) return null
        if (tudo.contains("agendad", ignoreCase = true)) return null
        val valor = VALOR.find(tudo)?.groupValues?.get(1)?.let { centavos(it) } ?: return null
        val recebido = RECEBIDO.containsMatchIn(tudo)
        val enviado = !recebido && ENVIADO.containsMatchIn(tudo)
        if (!recebido && !enviado) return null
        val nome = NOME_PIX.find(texto)?.groupValues?.get(1)?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() }
        val tipo = if (recebido) Tipo.ENTRADA else Tipo.GASTO
        val desc = when {
            nome != null && recebido -> "Pix de ${bonito(nome)}"
            nome != null -> "Pix para ${bonito(nome)}"
            recebido -> "Pix recebido"
            else -> "Pix enviado"
        }
        val ck = nome?.let { "PIX " + chaveLoja(it) }
        val cat = if (tipo == Tipo.ENTRADA) Repo.sugerirCategoriaEntrada(ck)
                  else ck?.let { Repo.sugerirCategoria(it, "") } ?: "outros"
        return Lanc(
            id = Repo.novoId(), tipo = tipo, valor = valor, quando = postado,
            desc = desc, cat = cat, origem = "notificacao",
            chave = "P|${tipo.name}|$valor|${nome ?: ""}|${postado / 120_000}",
            cartao = null, chaveLoja = ck,
            fixo = Repo.ehLojaFixa(ck, entrada = tipo == Tipo.ENTRADA),
        )
    }

    /** Junta todo o texto visível de uma notificação (inclusive mensagens agrupadas). */
    fun textoDaNotificacao(n: Notification): Pair<String, String> {
        val e: Bundle = n.extras ?: return "" to ""
        val titulo = e.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val sb = StringBuilder()
        e.getCharSequence(Notification.EXTRA_TEXT)?.let { sb.append(it).append('\n') }
        e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let { sb.append(it).append('\n') }
        e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { sb.append(it).append('\n') }
        @Suppress("DEPRECATION")
        e.getParcelableArray(Notification.EXTRA_MESSAGES)?.forEach { p ->
            (p as? Bundle)?.getCharSequence("text")?.let { sb.append(it).append('\n') }
        }
        return titulo to sb.toString()
    }

    fun daNotificacao(pacote: String, n: Notification, postado: Long): List<Lanc> {
        val (titulo, texto) = textoDaNotificacao(n)
        // 1) SMS do Bradesco Cartões (formato conhecido) 2) Pix do app Bradesco 3) outros bancos e carteiras
        val achados = compras(texto, "notificacao").toMutableList()
        if (achados.isEmpty()) pix(pacote, titulo, texto, postado)?.let { achados.add(it) }
        if (achados.isEmpty()) generico(pacote, titulo, texto, postado)?.let { achados.add(it) }
        return achados
    }
}
