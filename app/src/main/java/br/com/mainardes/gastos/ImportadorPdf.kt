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
        val (adicionados, jaTinha) = adicionarSemDuplicar(novos)
        // Aprende o dia de fechamento da fatura, se ainda não foi informado.
        r.fechamento?.let { f ->
            val p = Repo.plano.value
            if (r.tipo == "fatura" && p.fechamento == 0 && f.dayOfMonth in 1..28) Repo.definirPlano(p.copy(fechamento = f.dayOfMonth))
        }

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
            if (jaTinha > 0) append(", $jaTinha já estavam (vieram pelo SMS ou numa importação anterior)")
            append(".")
            val ign = mutableListOf<String>()
            if (r.pagamentosIgnorados > 0) ign += "${r.pagamentosIgnorados} pagamento(s) de fatura"
            if (r.transferenciasProprias > 0) ign += "${r.transferenciasProprias} transferência(s) entre suas contas"
            if (r.outrosIgnorados > 0) ign += if (ehFatura) "${r.outrosIgnorados} Pix/saque no cartão (o gasto aparece no extrato da conta)"
                                               else "${r.outrosIgnorados} saque(s) do cartão e rendimentos"
            if (r.estornos > 0) ign += "${r.estornos} estorno(s) descontado(s) da compra original"
            if (ign.isNotEmpty()) append("\n\nNão contei como gasto: ${ign.joinToString(", ")}.")
        }
    }

    private fun meioDia(d: LocalDate) = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun daFatura(it: LeitorPdf.Item): Lanc {
        val loja = it.desc
        val ck = Leitor.chaveLoja(loja)
        val encargo = it.historico == "ENCARGO" || loja.uppercase().startsWith("IOF")
        val nome = Leitor.bonito(loja) + if (it.parcelas > 0) " (${it.parcela}/${it.parcelas})" else ""
        return Lanc(
            id = Repo.novoId(),
            tipo = if (it.entrada) Tipo.ENTRADA else Tipo.GASTO,
            valor = it.valor,
            quando = meioDia(it.data),
            desc = nome,
            cat = when {
                it.entrada -> "receita"
                encargo -> "contas"
                else -> Repo.sugerirCategoria(ck, loja.uppercase())
            },
            origem = "fatura",
            chave = null,
            cartao = it.cartao,
            chaveLoja = ck,
            fixo = !it.entrada && Repo.ehLojaFixa(ck),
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
            fixo = !it.entrada && Repo.ehLojaFixa(ck),
        )
    }

    /**
     * Não duplica o que já veio pelo SMS/notificação (mesmo cartão, dia, valor e tipo)
     * nem o que já foi importado antes (chave com ordem de aparição).
     */
    private fun adicionarSemDuplicar(novos: List<Lanc>): Pair<Int, Int> {
        val zona = ZoneId.systemDefault()
        fun base(l: Lanc): String {
            val d = java.time.Instant.ofEpochMilli(l.quando).atZone(zona).toLocalDate()
            return "${l.cartao ?: "-"}|$d|${l.valor}|${l.tipo}"
        }
        val capturados = HashMap<String, Int>()
        Repo.itens.value
            .filter { it.origem == "sms" || it.origem == "notificacao" }
            .forEach { capturados.merge(base(it), 1) { a, b -> a + b } }

        // Parcelas: a mesma parcela aparece na fatura aberta e depois na fechada (com datas diferentes).
        val parc = Regex("""\((\d+)/(\d+)\)$""")
        fun chaveParcela(l: Lanc): String? = parc.find(l.desc)?.let { "${l.cartao}|${l.valor}|${it.value}" }
        val parcelasJa = Repo.itens.value.mapNotNull { chaveParcela(it) }.toMutableSet()

        val ordem = HashMap<String, Int>()
        var jaTinha = 0
        val aceitar = mutableListOf<Lanc>()
        for (l in novos) {
            val kp = chaveParcela(l)
            if (kp != null) {
                if (!parcelasJa.add(kp)) { jaTinha++; continue }
            }
            val b = base(l)
            val n = ordem.merge(b, 1) { x, y -> x + y } ?: 1
            val chave = "I|${l.origem}|$b|$n"
            val c = capturados[b] ?: 0
            if (c > 0) { capturados[b] = c - 1; jaTinha++; continue }
            aceitar += l.copy(chave = chave)
        }
        val adicionados = Repo.adicionarVarios(aceitar)
        jaTinha += aceitar.size - adicionados
        return adicionados to jaTinha
    }
}
