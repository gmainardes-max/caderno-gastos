package br.com.mainardes.gastos

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class Tipo { GASTO, ENTRADA }

/** Um lançamento. Valores sempre em centavos. */
data class Lanc(
    val id: String,
    val tipo: Tipo,
    val valor: Long,
    val quando: Long,          // epoch em ms
    val desc: String,
    val cat: String,
    val origem: String,        // "sms", "notificacao", "manual"
    val chave: String?,        // evita lançamento duplicado
    val cartao: String?,       // final do cartão
    val chaveLoja: String?,    // usada para aprender a categoria da loja
    val fixo: Boolean = false, // já faz parte dos gastos fixos do mês
    val pendente: Boolean = false, // capturado do banco e ainda sem a sua resposta (gasto? salário? transferência?)
    val grupo: String? = null,     // compra parcelada: todas as parcelas têm o mesmo grupo
)

/** Os números do mês, em centavos. */
data class Plano(
    val renda: Long = 0,
    val fixos: Long = 0,
    val limiteCartao: Long = 0,
    val fechamento: Int = 0,      // dia em que a fatura costuma fechar (último dia do mês); 0 = mês do calendário
    val fechamentos: Map<String, Int> = emptyMap(), // ajustes por mês: "2026-11" -> 26
    val metaInvestir: Long = 0,
    val investido: Long = 0,        // (antigo) total investido; hoje fica no cofrinho Investimentos
    val investidoDesde: Long = 0,
)

data class Cat(
    val id: String,
    val nome: String,
    val cor: Long,
    val oculta: Boolean = false,   // some das opções, mas os lançamentos antigos continuam com ela
    val propria: Boolean = false,  // criada por você (pode ser excluída)
    val guardar: Boolean = false,  // cofrinho: dinheiro guardado (investimento, reserva, viagem...), não é gasto
    val saldoInicial: Long = 0,    // cofrinho: quanto já tinha guardado quando você informou
    val desde: Long = 0,           // cofrinho: a partir de quando somar os lançamentos
    val meta: Long = 0,            // cofrinho: objetivo (0 = sem meta)
)

object Cats {
    /** Categorias que vêm com o app. */
    private val base = listOf(
        Cat("alim", "Alimentação", 0xFFD9822B),
        Cat("merc", "Mercado", 0xFF3E8E5E),
        Cat("trans", "Transporte", 0xFF5B5FC7),
        Cat("casa", "Casa", 0xFF8A5CB8),
        Cat("contas", "Contas e assinaturas", 0xFFC2A11A),
        Cat("saude", "Saúde", 0xFFC8506B),
        Cat("lazer", "Lazer", 0xFF1F9AA6),
        Cat("obra", "Obra e material", 0xFF8B6B4A),
        Cat("outros", "Outros", 0xFF7D8A84),
        Cat("invest", "Investimentos", 0xFF2E8B57, guardar = true),
        Cat("reserva", "Reserva de emergência", 0xFF4A90D9, guardar = true),
        Cat("viagem", "Viagem", 0xFF1F9AA6, guardar = true),
        Cat("salario", "Salário", 0xFF1D5FA8),
        Cat("extra", "Renda extra", 0xFF2E7D32),
        Cat("receita", "Outras entradas", 0xFF6B8E23),
        Cat("transf", "Transferência entre contas", 0xFF607D8B),
    )
    private val _todas = MutableStateFlow(base)
    val todas: StateFlow<List<Cat>> = _todas
    val lista: List<Cat> get() = _todas.value

    /** Ficam no fim da lista, nesta ordem. */
    val FIM = setOf("outros", "invest", "reserva", "viagem", "salario", "extra", "receita", "transf")
    val ENTRADAS = setOf("salario", "extra", "receita")
    /** Dinheiro que só mudou de conta: não é gasto nem renda. */
    const val TRANSF = "transf"
    fun ehTransferencia(id: String) = id == TRANSF

    /** Opções de categoria para gastos (sem cofrinhos, entradas, transferência e ocultas). */
    val gastos get() = lista.filter { it.id !in ENTRADAS && it.id != TRANSF && !it.guardar && !it.oculta }
    /** Cofrinhos: lugares onde você guarda dinheiro. */
    val cofrinhos get() = lista.filter { it.guardar && !it.oculta }
    fun ehCofrinho(id: String) = lista.firstOrNull { it.id == id }?.guardar == true

    fun objeto(x: Cat) = JSONObject().apply {
        put("id", x.id); put("nome", x.nome); put("cor", x.cor); put("oculta", x.oculta); put("propria", x.propria)
        put("guardar", x.guardar); put("saldoInicial", x.saldoInicial); put("desde", x.desde); put("meta", x.meta)
    }
    fun get(id: String) = lista.firstOrNull { it.id == id } ?: lista.firstOrNull { it.id == "outros" } ?: base[8]

    /** Categorias que não podem ser excluídas nem ocultadas. */
    fun essencial(id: String) = id in setOf("outros", "receita", "salario", "extra", "invest", TRANSF)

    val paleta = listOf(
        0xFFD9822B, 0xFFE0663A, 0xFFC8506B, 0xFFB5478E, 0xFF8A5CB8, 0xFF5B5FC7, 0xFF4A90D9,
        0xFF1F9AA6, 0xFF2E8B57, 0xFF3E8E5E, 0xFF6B8E23, 0xFFC2A11A, 0xFF8B6B4A, 0xFF7D8A84,
    )

    /** Junta as categorias de fábrica com as mudanças e as criadas por você. */
    internal fun aplicar(json: String?) {
        val mudancas = mutableMapOf<String, Cat>()
        val proprias = mutableListOf<Cat>()
        try {
            val arr = org.json.JSONArray(json ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val padrao = base.firstOrNull { it.id == id }
                val c = Cat(id, o.getString("nome"), o.getLong("cor"),
                    o.optBoolean("oculta", false), o.optBoolean("propria", false),
                    o.optBoolean("guardar", padrao?.guardar ?: false), o.optLong("saldoInicial", 0),
                    o.optLong("desde", 0), o.optLong("meta", 0))
                if (c.propria) proprias += c else mudancas[c.id] = c
            }
        } catch (e: Exception) { }
        val fabrica = base.map { mudancas[it.id] ?: it }
        val fim = FIM
        _todas.value = fabrica.filter { it.id !in fim } + proprias + fabrica.filter { it.id in fim }
    }

    internal fun paraJson(): String {
        val arr = org.json.JSONArray()
        for (c in lista) {
            val original = base.firstOrNull { it.id == c.id }
            if (c.propria || original != c) arr.put(JSONObject().apply {
                put("id", c.id); put("nome", c.nome); put("cor", c.cor)
                put("oculta", c.oculta); put("propria", c.propria); put("guardar", c.guardar)
                put("saldoInicial", c.saldoInicial); put("desde", c.desde); put("meta", c.meta)
            })
        }
        return arr.toString()
    }

    /** Palavras que indicam a categoria, procuradas no nome da loja. */
    private val regras: List<Pair<String, List<String>>> = listOf(
        "invest" to listOf("XP INVEST", "BTG", "RICO INVEST", "CLEAR CORRETORA", "NUINVEST", "TESOURO DIRETO", "CORRETORA", "INVESTIMENTO", "APLICACAO"),
        "trans" to listOf("POSTO", "GASPRIME", "SH PARK", "GARAGEM", "ESTAC ", "SHELL", "IPIRANGA", "PETROBRAS", "COMBUST", "UBER", "99 ", "99APP", "ESTACION", "PEDAGIO", "SEM PARAR", "CONECTCAR", "VELOE", "AUTOPECAS", "AUTO PECAS"),
        "merc" to listOf("CONDOR", "MERCADAO", "CARNES", "ITALO SUPER", "MARKET4U", "ACOUGUE", "MUFFATO", "ANGELONI", "CARREFOUR", "ATACADAO", "ASSAI", "SUPERMERC", "MERCADO", "FESTVAL", "JACOMAR", "HIPER", "BISTEK", "ATACAD", "HORTIFRUTI", "SACOLAO"),
        "alim" to listOf("RESTAUR", "BRASERO", "GRILL", "IFD*", "DOCE ", "FELICID", "BENDITA", "LANCHON", "PADARIA", "PANIFIC", "IFOOD", "CAFE", "PIZZ", "BURGER", "MCDONALD", "MC DONALD", "CHURRASC", "SUSHI", "LANCHES", "DOCERIA", "SORVET", "BAR "),
        "saude" to listOf("DROGA", "AMIL", "ASSISTENCIA MEDI", "MEDICAL", "DERMO", "ACADEMIA", "SUPLEMENTO", "FARMA", "PANVEL", "RAIA", "NISSEI", "PACHECO", "CLINICA", "HOSPITAL", "LABORAT", "ODONTO", "UNIMED"),
        "contas" to listOf("ANTHROPIC", "TELEFON", "TARIFA", "TRIBUTO", "DARF", "CREA", "ENCARGO", "ANUIDADE", "SEGURO", "PRUDENT", "AMAZONPRIME", "CLAUDE", "OPENAI", "NETFLIX", "SPOTIFY", "GOOGLE", "APPLE", "AMAZON PRIME", "PRIME VIDEO", "MICROSOFT", "YOUTUBE", "DISNEY", "MAX ", "VIVO", "CLARO", "TIM ", "COPEL", "SANEPAR", "COMPAGAS"),
        "obra" to listOf("LEROY", "QUERO QUERO", "QUERO-QUERO", "QUEROQUERO", "TELHA NORTE", "MADEIR", "CONSTRU", "MATERIAIS", "CIMENTO", "FERRAGENS", "TINTAS", "ELETRIC", "HIDRAUL", "VEDACIT", "IMPERMEAB"),
        "lazer" to listOf("CINEMA", "CINEMARK", "INGRESSO", "STEAM", "PLAYSTATION", "XBOX", "HOTEL", "BOOKING", "AIRBNB", "LATAM", "GOL LINHAS", "AZUL LINHAS", "TEATRO", "PARQUE"),
        "casa" to listOf("CASAS BAHIA", "AMAZON BR", "DECOR", "MAGAZINE", "MAGALU", "TOK STOK", "TOKSTOK", "ETNA", "CAMICADO", "MOBLY", "AMERICANAS", "SHOPEE", "MERCADOLIVRE", "MERCADO LIVRE"),
    )

    fun porPalavras(lojaMaiuscula: String): String? {
        val alvo = " $lojaMaiuscula "
        // "MERCADO LIVRE" antes de "MERCADO"
        if (alvo.contains("MERCADO LIVRE") || alvo.contains("MERCADOLIVRE")) return "casa"
        for ((cat, palavras) in regras) if (palavras.any { alvo.contains(it) }) return cat
        return null
    }
}

object Repo {
    private lateinit var arquivo: File
    private lateinit var prefs: SharedPreferences
    private var pronto = false

    private val _itens = MutableStateFlow<List<Lanc>>(emptyList())
    val itens: StateFlow<List<Lanc>> = _itens

    private val _orcamento = MutableStateFlow(0L)
    val orcamento: StateFlow<Long> = _orcamento

    private val _plano = MutableStateFlow(Plano())
    val plano: StateFlow<Plano> = _plano

    private var aprendidas = mutableMapOf<String, String>()
    private var lojasFixas = mutableSetOf<String>()
    private var ignoradas = mutableSetOf<String>()

    @Synchronized
    fun init(ctx: Context) {
        if (pronto) return
        arquivo = File(ctx.filesDir, "lancamentos.json")
        prefs = ctx.getSharedPreferences("gastos", Context.MODE_PRIVATE)
        _itens.value = carregar()
        _orcamento.value = prefs.getLong("orcamento", 0L)
        ignoradas = (prefs.getStringSet("ignoradas", emptySet()) ?: emptySet()).toMutableSet()
        lojasFixas = (prefs.getStringSet("lojasFixas", emptySet()) ?: emptySet()).toMutableSet()
        val instalacaoAntiga = prefs.getBoolean("fechamentoV2", false) || prefs.getBoolean("cicloMigrado", false) || arquivo.exists()
        val p = Plano()
        _plano.value = Plano(
            renda = prefs.getLong("renda", p.renda),
            fixos = prefs.getLong("fixos", p.fixos),
            limiteCartao = prefs.getLong("limiteCartao", p.limiteCartao),
            fechamento = if (prefs.getBoolean("fechamentoV2", false)) prefs.getInt("fechamento", p.fechamento)
                         else if (!instalacaoAntiga) prefs.getInt("fechamento", 0)
                         else prefs.getInt("fechamento", 27).let { vira -> if (vira in 2..31) vira - 1 else if (vira == 0 && prefs.getBoolean("cicloMigrado", false)) 0 else 26 },
            fechamentos = try {
                val o = JSONObject(prefs.getString("fechamentos", "{}") ?: "{}")
                o.keys().asSequence().associateWith { o.getInt(it) }
            } catch (e: Exception) { emptyMap() },
            metaInvestir = prefs.getLong("metaInvestir", p.metaInvestir),
            investido = prefs.getLong("investido", p.investido),
            investidoDesde = prefs.getLong("investidoDesde", p.investidoDesde),
        )
        Cats.aplicar(prefs.getString("categorias", null))
        if (!prefs.getBoolean("cofrinhosV1", false)) {
            val inv = Cats.lista.firstOrNull { it.id == "invest" }
            if (inv != null && inv.saldoInicial == 0L) {
                val arr = org.json.JSONArray()
                Cats.lista.forEach { x ->
                    arr.put(Cats.objeto(if (x.id == "invest") x.copy(
                        saldoInicial = prefs.getLong("investido", 0),
                        desde = prefs.getLong("investidoDesde", 0)) else x))
                }
                Cats.aplicar(arr.toString())
                prefs.edit().putString("categorias", Cats.paraJson()).apply()
            }
            prefs.edit().putBoolean("cofrinhosV1", true).apply()
        }
        Ciclo.porMes = _plano.value.fechamentos
        if (!prefs.getBoolean("fechamentoV2", false))
            prefs.edit().putBoolean("cicloMigrado", true).putBoolean("fechamentoV2", true).putInt("fechamento", _plano.value.fechamento).apply()
        aprendidas = try {
            val o = JSONObject(prefs.getString("aprendidas", "{}") ?: "{}")
            o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
        } catch (e: Exception) { mutableMapOf() }
        pronto = true
    }

    fun novoId() = UUID.randomUUID().toString()

    fun texto(chave: String): String? = prefs.getString(chave, null)
    fun guardarTexto(chave: String, valor: String) { prefs.edit().putString(chave, valor).apply() }

    /** Saldo de um cofrinho: o que já tinha + o que guardou depois − o que resgatou. */
    fun saldoCofrinho(c: Cat, itens: List<Lanc> = _itens.value): Long =
        c.saldoInicial + itens.filter { it.cat == c.id && it.quando >= c.desde }
            .sumOf { if (it.tipo == Tipo.GASTO) it.valor else -it.valor }

    /** Cria ou altera uma categoria. */
    @Synchronized
    fun salvarCategoria(c: Cat) {
        val atual = Cats.lista
        val nova = if (atual.any { it.id == c.id }) atual.map { if (it.id == c.id) c else it }
                   else atual.filter { it.id !in Cats.FIM } + c + atual.filter { it.id in Cats.FIM }
        val arr = org.json.JSONArray()
        nova.forEach { x -> arr.put(Cats.objeto(x)) }
        Cats.aplicar(arr.toString())
        prefs.edit().putString("categorias", Cats.paraJson()).apply()
    }

    /** Exclui uma categoria criada por você; os lançamentos dela vão para Outros. */
    @Synchronized
    fun excluirCategoria(id: String) {
        val c = Cats.lista.firstOrNull { it.id == id } ?: return
        if (!c.propria) return
        val arr = org.json.JSONArray()
        Cats.lista.filter { it.id != id }.forEach { x -> arr.put(Cats.objeto(x)) }
        Cats.aplicar(arr.toString())
        prefs.edit().putString("categorias", Cats.paraJson()).apply()
        aprendidas.entries.removeAll { it.value == id }
        prefs.edit().putString("aprendidas", JSONObject(aprendidas as Map<*, *>).toString()).apply()
        if (_itens.value.any { it.cat == id }) {
            _itens.value = _itens.value.map { if (it.cat == id) it.copy(cat = "outros") else it }
            salvar()
        }
    }

    /** Categorias de gasto mais usadas nos últimos 90 dias (para os botões da notificação). */
    @Synchronized
    fun categoriasMaisUsadas(excluir: String): List<String> {
        val desde = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
        val contagem = _itens.value.filter { it.tipo == Tipo.GASTO && it.quando >= desde }
            .groupingBy { it.cat }.eachCount()
        val padrao = listOf("alim", "merc", "trans", "contas", "saude", "lazer", "casa", "obra", "outros")
        return (contagem.entries.sortedByDescending { it.value }.map { it.key } + padrao)
            .distinct().filter { id -> id != excluir && id != "receita" && id != "invest" && Cats.gastos.any { it.id == id } }
    }

    @Synchronized
    fun ehLojaFixa(chaveLoja: String?, entrada: Boolean = false) =
        chaveLoja != null && (if (entrada) "E:$chaveLoja" else chaveLoja) in lojasFixas

    /** Ajusta o dia de fechamento de um mês (null volta ao padrão). */
    @Synchronized
    fun definirFechamentoDoMes(m: java.time.YearMonth, dia: Int?) {
        val mapa = _plano.value.fechamentos.toMutableMap()
        if (dia == null) mapa.remove(m.toString()) else mapa[m.toString()] = dia
        definirPlano(_plano.value.copy(fechamentos = mapa))
    }

    @Synchronized
    fun definirPlano(p: Plano) {
        Ciclo.porMes = p.fechamentos
        _plano.value = p
        prefs.edit().putLong("renda", p.renda).putLong("fixos", p.fixos).putLong("limiteCartao", p.limiteCartao)
            .putInt("fechamento", p.fechamento).putLong("metaInvestir", p.metaInvestir)
            .putString("fechamentos", JSONObject(p.fechamentos as Map<*, *>).toString())
            .putLong("investido", p.investido).putLong("investidoDesde", p.investidoDesde).apply()
    }

    @Synchronized
    fun sugerirCategoria(chaveLoja: String, lojaMaiuscula: String): String =
        aprendidas[chaveLoja] ?: Cats.porPalavras(lojaMaiuscula) ?: "outros"

    /** Entrada: "salario" se você já marcou esse remetente como salário, senão "Outras entradas". */
    @Synchronized
    fun sugerirCategoriaEntrada(chaveLoja: String?): String =
        chaveLoja?.let { aprendidas["E:$it"] }?.takeIf { id -> Cats.lista.any { it.id == id } } ?: "receita"

    /**
     * Já existe um aviso igual (mesmo tipo e valor) capturado até 20 minutos antes ou depois?
     * Para compra parcelada, o valor total da compra também conta (o app do banco avisa o total).
     */
    @Synchronized
    fun capturadoParecido(l: Lanc): Boolean {
        val totais = totaisDosGrupos()
        return _itens.value.any {
            (it.origem == "sms" || it.origem == "notificacao") && it.tipo == l.tipo &&
                kotlin.math.abs(it.quando - l.quando) <= 20 * 60_000L &&
                (it.valor == l.valor || (it.grupo != null && totais[it.grupo] == l.valor))
        }
    }

    private fun totaisDosGrupos(): Map<String, Long> = _itens.value.filter { it.grupo != null }
        .groupBy { it.grupo!! }.mapValues { e -> e.value.sumOf { it.valor } }

    /** Todas as parcelas da mesma compra (inclusive a própria). */
    fun parcelasDe(l: Lanc): List<Lanc> =
        if (l.grupo == null) listOf(l) else _itens.value.filter { it.grupo == l.grupo }.sortedBy { it.quando }

    /**
     * Registra uma compra parcelada: a 1ª parcela no mês da compra e as outras, uma por mês, nos meses seguintes.
     * Se a mesma compra já tinha entrado inteira (aviso do app do banco ou versão antiga do app),
     * ela é trocada pelas parcelas, mantendo a categoria que você escolheu.
     * Retorna a 1ª parcela, se entrou, e o id do lançamento inteiro que foi trocado.
     */
    @Synchronized
    fun adicionarParcelado(parcelas: List<Lanc>): Pair<Lanc?, String?> {
        if (parcelas.isEmpty()) return null to null
        val chaves = _itens.value.mapNotNull { it.chave }.toSet()
        val p1 = parcelas.first()
        if (p1.chave != null && (p1.chave in chaves || p1.chave in ignoradas)) return null to null
        val total = parcelas.sumOf { it.valor }
        // A mesma compra já foi dividida (pelo aviso anterior ou por você, na mão)?
        val totais = totaisDosGrupos()
        if (_itens.value.any {
                it.grupo != null && it.origem != "previsto" && it.tipo == Tipo.GASTO && totais[it.grupo] == total &&
                    kotlin.math.abs(it.quando - p1.quando) <= 20 * 60_000L
            }) return null to null
        val inteira = _itens.value.firstOrNull {
            it.grupo == null && (it.origem == "sms" || it.origem == "notificacao") && it.tipo == Tipo.GASTO &&
                it.valor == total && kotlin.math.abs(it.quando - p1.quando) <= 20 * 60_000L
        }
        var novas = parcelas
        if (inteira != null) {
            novas = parcelas.mapIndexed { i, x ->
                x.copy(cat = inteira.cat, fixo = inteira.fixo, pendente = if (i == 0) inteira.pendente else false)
            }
            remover(inteira.id, comParcelas = false)
        }
        return (if (adicionarVarios(novas) > 0) novas.first() else null) to inteira?.id
    }

    /** Retorna true se o lançamento era novo. */
    @Synchronized
    fun adicionar(l: Lanc): Boolean = adicionarVarios(listOf(l)) == 1

    @Synchronized
    fun adicionarVarios(novos: List<Lanc>): Int {
        val atuais = _itens.value
        val chaves = atuais.mapNotNull { it.chave }.toMutableSet()
        val aceitos = mutableListOf<Lanc>()
        for (l in novos) {
            val k = l.chave
            if (k != null && (k in chaves || k in ignoradas)) continue
            if (k != null) chaves.add(k)
            aceitos.add(l)
        }
        if (aceitos.isEmpty()) return 0
        _itens.value = atuais + aceitos
        salvar()
        return aceitos.size
    }

    @Synchronized
    fun atualizar(l: Lanc, aprender: Boolean, aprenderFixo: Boolean = false) {
        var lista = _itens.value.map { if (it.id == l.id) l else it }
        val loja = l.chaveLoja
        if (aprenderFixo && loja != null) {
            val k = if (l.tipo == Tipo.ENTRADA) "E:$loja" else loja
            if (l.fixo) lojasFixas.add(k) else lojasFixas.remove(k)
            prefs.edit().putStringSet("lojasFixas", HashSet(lojasFixas)).apply()
            lista = lista.map { if (it.chaveLoja == loja && it.tipo == l.tipo) it.copy(fixo = l.fixo) else it }
        }
        // Compra parcelada: a resposta vale para as parcelas que ainda vão vir.
        if (l.grupo != null) {
            lista = lista.map {
                if (it.id != l.id && it.grupo == l.grupo && it.origem == "previsto")
                    it.copy(cat = l.cat, tipo = l.tipo, fixo = l.fixo) else it
            }
        }
        // A categoria escolhida vale só para este lançamento. Ela fica apenas como sugestão
        // para a próxima compra no mesmo lugar, e o app pergunta de novo.
        if (aprender && loja != null) {
            val k = if (l.tipo == Tipo.ENTRADA) "E:$loja" else loja
            aprendidas[k] = l.cat
            prefs.edit().putString("aprendidas", JSONObject(aprendidas as Map<*, *>).toString()).apply()
        }
        _itens.value = lista
        salvar()
    }

    /** Troca um lançamento (ou nenhum, se for novo) pelas parcelas da compra. */
    @Synchronized
    fun trocarPorParcelas(origId: String?, parcelas: List<Lanc>) {
        if (origId != null) remover(origId, comParcelas = false)
        adicionarVarios(parcelas)
    }

    /** Apagar a compra apaga também as parcelas futuras dela. */
    @Synchronized
    fun remover(id: String, comParcelas: Boolean = true) {
        val alvo = _itens.value.firstOrNull { it.id == id } ?: return
        val sair = if (comParcelas && alvo.grupo != null && alvo.origem != "previsto")
            _itens.value.filter { it.id == id || (it.grupo == alvo.grupo && it.origem == "previsto") }
        else listOf(alvo)
        sair.mapNotNull { it.chave }.forEach { ignoradas.add(it) }
        prefs.edit().putStringSet("ignoradas", HashSet(ignoradas)).apply()
        val ids = sair.map { it.id }.toSet()
        _itens.value = _itens.value.filter { it.id !in ids }
        salvar()
    }

    /** Remove vários de uma vez, sem deixar voltar pelo SMS. */
    @Synchronized
    fun removerVarios(ids: Collection<String>) {
        val alvo = ids.toSet()
        val sair = _itens.value.filter { it.id in alvo }
        sair.mapNotNull { it.chave }.forEach { ignoradas.add(it) }
        prefs.edit().putStringSet("ignoradas", HashSet(ignoradas)).apply()
        _itens.value = _itens.value.filter { it.id !in alvo }
        salvar()
    }

    @Synchronized
    fun definirOrcamento(centavos: Long) {
        _orcamento.value = centavos
        prefs.edit().putLong("orcamento", centavos).apply()
    }

    private fun carregar(): List<Lanc> = try {
        if (!arquivo.exists()) emptyList() else {
            val arr = JSONArray(arquivo.readText())
            (0 until arr.length()).map { deJson(arr.getJSONObject(it)) }
        }
    } catch (e: Exception) { emptyList() }

    private fun salvar() {
        val arr = JSONArray()
        _itens.value.forEach { arr.put(paraJson(it)) }
        val tmp = File(arquivo.parentFile, arquivo.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(arquivo)) { arquivo.writeText(arr.toString()); tmp.delete() }
    }

    private fun paraJson(l: Lanc) = JSONObject().apply {
        put("id", l.id); put("tipo", l.tipo.name); put("valor", l.valor); put("quando", l.quando)
        put("desc", l.desc); put("cat", l.cat); put("origem", l.origem)
        l.chave?.let { put("chave", it) }
        l.cartao?.let { put("cartao", it) }
        l.chaveLoja?.let { put("loja", it) }
        if (l.fixo) put("fixo", true)
        if (l.pendente) put("pendente", true)
        l.grupo?.let { put("grupo", it) }
    }

    private fun deJson(o: JSONObject) = Lanc(
        id = o.getString("id"),
        tipo = try { Tipo.valueOf(o.optString("tipo", "GASTO")) } catch (e: Exception) { Tipo.GASTO },
        valor = o.getLong("valor"),
        quando = o.getLong("quando"),
        desc = o.optString("desc"),
        cat = o.optString("cat", "outros"),
        origem = o.optString("origem", "manual"),
        chave = o.optString("chave").ifEmpty { null },
        cartao = o.optString("cartao").ifEmpty { null },
        chaveLoja = o.optString("loja").ifEmpty { null },
        fixo = o.optBoolean("fixo", false),
        pendente = o.optBoolean("pendente", false),
        grupo = o.optString("grupo").ifEmpty { null },
    )
}
