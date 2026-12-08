package br.com.mainardes.gastos

import android.content.Context
import android.net.Uri
import br.com.mainardes.gastos.pdf.LeitorPdf
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Junta as letras de cada página com a posição, para o LeitorPdf montar as colunas. */
private class Coletor : PDFTextStripper() {
    val paginas = mutableListOf<MutableList<LeitorPdf.Ch>>()
    private var atual = mutableListOf<LeitorPdf.Ch>()

    override fun startPage(page: PDPage?) {
        atual = mutableListOf()
        super.startPage(page)
    }

    override fun endPage(page: PDPage?) {
        paginas.add(atual)
        super.endPage(page)
    }

    override fun processTextPosition(text: TextPosition) {
        val u = text.unicode ?: return
        atual.add(LeitorPdf.Ch(u, text.xDirAdj, text.yDirAdj, text.widthDirAdj))
    }
}

object ImportadorPdf {
    private val fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val fmtCurto = DateTimeFormatter.ofPattern("dd/MM")

    fun importar(ctx: Context, uri: Uri): String {
        PDFBoxResourceLoader.init(ctx.applicationContext)
        val paginas: List<List<LeitorPdf.Ch>> = try {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                PDDocument.load(ins, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    if (doc.numberOfPages > 40) return "Esse PDF tem ${doc.numberOfPages} páginas. Envie uma fatura ou um extrato por vez."
                    val c = Coletor()
                    c.sortByPosition = false
                    c.getText(doc)
                    c.paginas
                }
            } ?: return "Não consegui abrir o arquivo."
        } catch (e: Exception) {
            return "Não consegui ler esse PDF. Ele pode estar protegido por senha."
        }

        val r = LeitorPdf.ler(paginas)
        if (r.semTexto) return "Esse PDF é só uma imagem, sem texto dentro. No app Bradesco Cartões, baixe a fatura em PDF (o arquivo \"Bradesco_Fatura…\") e importe ele."
        if (r.tipo == "desconhecido") return "Não reconheci esse PDF. Por enquanto o app lê a fatura do Bradesco Cartões e o extrato da conta Bradesco."
        if (r.itens.isEmpty()) return "Não encontrei lançamentos nesse PDF."

        val ehFatura = r.tipo == "fatura" || r.tipo == "fatura_aberta"
        val novos = r.itens.map { if (ehFatura) daFatura(it) else doExtrato(it) }
        val comp = adicionarSemDuplicar(novos)
        val adicionados = comp.adicionados
        val jaTinha = comp.jaTinha
        var removidos = 0L to 0
        // A fatura fechada informa a data real do fechamento e é a palavra final sobre o cartão naquele mês.
        if (r.tipo == "fatura") r.fechamento?.let { f ->
            val ultimo = f.minusDays(1)
            val mes = java.time.YearMonth.from(ultimo)
            Repo.definirFechamentoDoMes(mes, ultimo.dayOfMonth)
            val padrao = Repo.plano.value.fechamento
            val de = Ciclo.inicio(mes, padrao)
            val cartoes = novos.mapNotNull { it.cartao }.toSet()
            val zona = ZoneId.systemDefault()
            val sobrando = Repo.itens.value.filter { x ->
                val d = java.time.Instant.ofEpochMilli(x.quando).atZone(zona).toLocalDate()
                x.cartao != null && x.cartao in cartoes && !d.isBefore(de) && !d.isAfter(ultimo) &&
                    x.origem != "manual" && x.id !in comp.conferidos && x.id !in comp.novosIds
            }
            if (sobrando.isNotEmpty()) {
                removidos = sobrando.sumOf { it.valor } to sobrando.size
                Repo.removerVarios(sobrando.map { it.id })
            }
        }

        // Parcelas que ainda vão vencer: cada uma entra no mês em que será cobrada.
        val futuras = if (ehFatura) registrarParcelasFuturas(r) else (0 to null)

        val gastos = r.itens.filter { !it.entrada }.sumOf { it.valor }
        val entradas = r.itens.filter { it.entrada }.sumOf { it.valor }
        return buildString {
            if (r.tipo == "fatura_aberta") {
                append("Fatura em aberto")
                r.referencia?.let { append(" (até ${it.format(fmt)})") }
                append(": ${r.itens.size} lançamentos, ${reais(gastos - entradas)}.\n\n")
            } else if (r.tipo == "fatura") {
                append("Fatura")
                r.vencimento?.let { append(" com vencimento em ${it.format(fmt)}") }
                append(": ${r.itens.size} lançamentos, total de ${reais(gastos - entradas)}.\n\n")
            } else {
                val de = r.itens.minOf { it.data }
                val ate = r.itens.maxOf { it.data }
                append("Extrato de ${de.format(fmtCurto)} a ${ate.format(fmtCurto)}: ")
                append("${reais(entradas)} de entradas e ${reais(gastos)} de saídas.\n\n")
            }
            append("$adicionados novos no app")
            if (removidos.second > 0) append(", ${removidos.second} removido(s) (${reais(removidos.first)}) por não estarem na fatura: compras canceladas ou com valor ajustado depois do SMS")
            if (jaTinha > 0) append(", $jaTinha já estavam (vieram pelo SMS ou numa importação anterior)")
            if (futuras.first > 0) append(".\n\n${futuras.first} parcela(s) futura(s) registrada(s) nos próximos meses, até ${futuras.second?.let { nomeMes(it) + " de " + it.year }}")
            append(".")
            val ign = mutableListOf<String>()
            if (r.pagamentosIgnorados > 0) ign += "${r.pagamentosIgnorados} pagamento(s) de fatura"
            if (r.transferenciasProprias > 0) ign += "${r.transferenciasProprias} transferência(s) entre suas contas"
            if (r.outrosIgnorados > 0 && !ehFatura) ign += "${r.outrosIgnorados} saque(s) do cartão e rendimento(s)"
            if (r.estornos > 0) ign += "${r.estornos} estorno(s) descontado(s) da compra original"
            if (r.pagosComCartao > 0) ign += "${r.pagosComCartao} Pix pago(s) com o cartão (já contam na fatura)"
            if (ign.isNotEmpty()) append("\n\nNão contei como gasto: ${ign.joinToString(", ")}.")
        }
    }

    private fun meioDia(d: LocalDate) = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun daFatura(it: LeitorPdf.Item): Lanc {
        val loja = it.desc
        val ck = Leitor.chaveLoja(loja)
        val encargo = it.historico == "ENCARGO" || loja.uppercase().startsWith("IOF")
        val ehPixCartao = loja.uppercase().startsWith("PIX CARTAO")
        val nome = (if (ehPixCartao) "Pix pago com o cartão" else Leitor.bonito(loja)) +
            if (it.parcelas > 0) " (${it.parcela}/${it.parcelas})" else ""
        return Lanc(
            id = Repo.novoId(),
            tipo = if (it.entrada) Tipo.ENTRADA else Tipo.GASTO,
            valor = it.valor,
            quando = meioDia(it.data),
            desc = nome,
            cat = when {
                it.entrada -> Repo.sugerirCategoriaEntrada(ck)
                encargo -> "contas"
                else -> Repo.sugerirCategoria(ck, loja.uppercase())
            },
            origem = "fatura",
            chave = null,
            cartao = it.cartao,
            chaveLoja = ck,
            fixo = Repo.ehLojaFixa(ck, it.entrada),
        )
    }

    private fun doExtrato(it: LeitorPdf.Item): Lanc {
        val h = it.historico.uppercase()
        val det = (it.detalhe ?: "").replace(Regex("^BRADESCO C-", RegexOption.IGNORE_CASE), "").trim()
        val ehPix = h.startsWith("PIX")
        val nomeBase = if (ehPix) it.desc else det.ifEmpty { it.desc }
        val desc = when {
            h.contains("PIX RECEBIDO") -> "Pix de ${Leitor.bonito(it.desc)}"
            h.contains("PIX ENVIADO") -> "Pix para ${Leitor.bonito(it.desc)}"
            ehPix -> Leitor.bonito(it.desc)
            h.contains("TARIFA") -> "Tarifa bancária"
            h.contains("CONTA DE TELEFONE") -> "Conta de telefone"
            h.contains("ENCARGOS LIMITE") -> "Juros do cheque especial"
            h.contains("UTILIZACAO LIMITE") -> "IOF do cheque especial"
            h.contains("DARF") || det.uppercase().startsWith("DAS") -> "DAS MEI"
            h.contains("TRIBUTO") -> "Tributo " + Leitor.bonito(det.replace("P.M", "Prefeitura").replace("/PR", ""))
            det.isNotEmpty() -> Leitor.bonito(det)
            else -> Leitor.bonito(it.historico)
        }
        val ck = if (ehPix) "PIX " + Leitor.chaveLoja(nomeBase) else Leitor.chaveLoja(nomeBase)
        val textoCat = "$h $det ${it.desc}".uppercase()
        val cat = when {
            it.entrada -> "receita"
            h.contains("TARIFA") || h.contains("LIMITE") || h.contains("TRIBUTO") || h.contains("DARF") ||
                h.contains("TELEFONE") -> "contas"
            else -> Repo.sugerirCategoria(ck, textoCat)
        }
        return Lanc(
            id = Repo.novoId(),
            tipo = if (it.entrada) Tipo.ENTRADA else Tipo.GASTO,
            valor = it.valor,
            quando = meioDia(it.data),
            desc = desc,
            cat = cat,
            origem = "extrato",
            chave = null,
            cartao = null,
            chaveLoja = ck,
            fixo = Repo.ehLojaFixa(ck, it.entrada),
        )
    }

    /**
     * Para cada compra parcelada da fatura (ex.: 6/12), cria as parcelas 7/12 a 12/12,
     * uma por mês, a partir do mês desta fatura. Quando a fatura daquele mês chegar,
     * a parcela real substitui a prevista (mesmo cartão, valor e número da parcela).
     */
    private fun registrarParcelasFuturas(r: LeitorPdf.Resultado): Pair<Int, java.time.YearMonth?> {
        val padrao = Repo.plano.value.fechamento
        val mesFatura = when {
            r.tipo == "fatura" && r.fechamento != null -> java.time.YearMonth.from(r.fechamento.minusDays(1))
            r.referencia != null -> Ciclo.mesDe(r.referencia, padrao)
            else -> return 0 to null
        }
        val parc = Regex("""\((\d+)/(\d+)\)$""")
        val existentes = Repo.itens.value.mapNotNull { e ->
            parc.find(e.desc)?.let { "${e.cartao}|${e.valor}|${it.groupValues[1].toInt()}/${it.groupValues[2].toInt()}" }
        }.toMutableSet()
        val zona = ZoneId.systemDefault()
        val novas = mutableListOf<Lanc>()
        var ultimoMes: java.time.YearMonth? = null
        for (it in r.itens) {
            if (it.entrada || it.parcelas <= 1 || it.parcela >= it.parcelas) continue
            val modelo = daFatura(it)
            val nomeBase = modelo.desc.replace(parc, "").trim()
            for (k in (it.parcela + 1)..it.parcelas) {
                val chave = "${it.cartao}|${it.valor}|$k/${it.parcelas}"
                if (!existentes.add(chave)) continue
                val mes = mesFatura.plusMonths((k - it.parcela).toLong())
                // meio do ciclo, longe das datas de fechamento que mudam de mês a mês
                val dia = Ciclo.fim(mes, padrao).minusDays(5)
                novas += modelo.copy(
                    id = Repo.novoId(),
                    desc = "$nomeBase ($k/${it.parcelas})",
                    quando = dia.atTime(12, 0).atZone(zona).toInstant().toEpochMilli(),
                    origem = "previsto",
                    chave = "PREV|$chave|${modelo.chaveLoja}",
                )
                if (ultimoMes == null || mes.isAfter(ultimoMes)) ultimoMes = mes
            }
        }
        return Repo.adicionarVarios(novas) to ultimoMes
    }

    /** Resultado da comparação com o que já estava no app. */
    private class Comparacao(val adicionados: Int, val jaTinha: Int, val conferidos: Set<String>, val novosIds: Set<String>)

    /**
     * Não duplica o que já veio pelo SMS/notificação (mesmo cartão, dia, valor e tipo),
     * nem o que já foi importado antes (fatura aberta, mesma fatura de novo, mesma parcela).
     * Guarda quais lançamentos do app foram conferidos com o PDF.
     */
    private fun adicionarSemDuplicar(novos: List<Lanc>): Comparacao {
        val zona = ZoneId.systemDefault()
        fun base(l: Lanc): String {
            val d = java.time.Instant.ofEpochMilli(l.quando).atZone(zona).toLocalDate()
            return "${l.cartao ?: "-"}|$d|${l.valor}|${l.tipo}"
        }
        val atuais = Repo.itens.value
        val capturados = HashMap<String, ArrayDeque<String>>()
        atuais.filter { it.origem == "sms" || it.origem == "notificacao" }
            .forEach { capturados.getOrPut(base(it)) { ArrayDeque() }.addLast(it.id) }
        val porChave = atuais.filter { it.chave != null }.associate { it.chave!! to it.id }

        // Parcelas: a mesma parcela aparece na fatura aberta e depois na fechada (com datas diferentes).
        val parc = Regex("""\((\d+)/(\d+)\)$""")
        fun chaveParcela(l: Lanc): String? = parc.find(l.desc)?.let {
            "${l.cartao}|${l.valor}|(${it.groupValues[1].toInt()}/${it.groupValues[2].toInt()})"
        }
        val parcelasJa = HashMap<String, ArrayDeque<String>>()
        atuais.forEach { e -> chaveParcela(e)?.let { parcelasJa.getOrPut(it) { ArrayDeque() }.addLast(e.id) } }

        val ordem = HashMap<String, Int>()
        val conferidos = HashSet<String>()
        var jaTinha = 0
        val aceitar = mutableListOf<Lanc>()
        for (l in novos) {
            val kp = chaveParcela(l)
            if (kp != null) {
                val q = parcelasJa[kp]
                if (q != null && q.isNotEmpty()) { conferidos += q.removeFirst(); jaTinha++; continue }
            }
            val b = base(l)
            val n = ordem.merge(b, 1) { x, y -> x + y } ?: 1
            val chave = "I|${l.origem}|$b|$n"
            val existente = porChave[chave]
            if (existente != null) { conferidos += existente; jaTinha++; continue }
            val q = capturados[b]
            if (q != null && q.isNotEmpty()) { conferidos += q.removeFirst(); jaTinha++; continue }
            aceitar += l.copy(chave = chave)
        }
        val adicionados = Repo.adicionarVarios(aceitar)
        jaTinha += aceitar.size - adicionados
        return Comparacao(adicionados, jaTinha, conferidos, aceitar.map { it.id }.toSet())
    }
}
