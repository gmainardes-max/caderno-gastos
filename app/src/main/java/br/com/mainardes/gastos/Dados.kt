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
)

/** Os números do mês, em centavos. */
data class Plano(
    val renda: Long = 1_220_000,
    val fixos: Long = 240_000,
    val limiteCartao: Long = 800_000,
    val fechamento: Int = 27,     // dia em que começa o novo ciclo da fatura; 0 = mês do calendário
    val metaInvestir: Long = 0,
    val investido: Long = 810_588,              // total já investido (informado por você)
    val investidoDesde: Long = 1_794_970_800_000, // a partir de quando somar os novos investimentos
)

data class Cat(
    val id: String,
    val nome: String,
    val cor: Long,
    val oculta: Boolean = false,   // some das opções, mas os lançamentos antigos continuam com ela
    val propria: Boolean = false,  // criada por você (pode ser excluída)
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
        Cat("invest", "Investimento", 0xFF2E8B57),
        Cat("receita", "Entrada", 0xFF1D5FA8),
    )
    private val _todas = MutableStateFlow(base)
    val todas: StateFlow<List<Cat>> = _todas
    val lista: List<Cat> get() = _todas.value

    /** Opções de categoria para gastos (sem as ocultas). */
    val gastos get() = lista.filter { it.id != "receita" && !it.oculta }
    fun get(id: String) = lista.firstOrNull { it.id == id } ?: lista.firstOrNull { it.id == "outros" } ?: base[8]

    /** Categorias que não podem ser excluídas nem ocultadas. */
    fun essencial(id: String) = id == "outros" || id == "receita"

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
                val c = Cat(o.getString("id"), o.getString("nome"), o.getLong("cor"),
                    o.optBoolean("oculta", false), o.optBoolean("propria", false))
                if (c.propria) proprias += c else mudancas[c.id] = c
            }
        } catch (e: Exception) { }
        val fabrica = base.map { mudancas[it.id] ?: it }
        val fim = setOf("outros", "invest", "receita")
        _todas.value = fabrica.filter { it.id !in fim } + proprias + fabrica.filter { it.id in fim }
    }

    internal fun paraJson(): String {
        val arr = org.json.JSONArray()
        for (c in lista) {
            val original = base.firstOrNull { it.id == c.id }
            if (c.propria || original != c) arr.put(JSONObject().apply {
                put("id", c.id); put("nome", c.nome); put("cor", c.cor)
                put("oculta", c.oculta); put("propria", c.propria)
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
        val p = Plano()
        _plano.value = Plano(
            renda = prefs.getLong("renda", p.renda),
            fixos = prefs.getLong("fixos", p.fixos),
            limiteCartao = prefs.getLong("limiteCartao", p.limiteCartao),
            fechamento = prefs.getInt("fechamento", p.fechamento).let { if (it == 0 && !prefs.getBoolean("cicloMigrado", false)) 27 else it },
            metaInvestir = prefs.getLong("metaInvestir", p.metaInvestir),
            investido = prefs.getLong("investido", p.investido),
            investidoDesde = prefs.getLong("investidoDesde", p.investidoDesde),
        )
        Cats.aplicar(prefs.getString("categorias", null))
        if (!prefs.getBoolean("cicloMigrado", false)) prefs.edit().putBoolean("cicloMigrado", true).putInt("fechamento", _plano.value.fechamento).apply()
        aprendidas = try {
            val o = JSONObject(prefs.getString("aprendidas", "{}") ?: "{}")
            o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
        } catch (e: Exception) { mutableMapOf() }
        pronto = true
    }

    fun novoId() = UUID.randomUUID().toString()

    /** Cria ou altera uma categoria. */
    @Synchronized
    fun salvarCategoria(c: Cat) {
        val atual = Cats.lista
        val nova = if (atual.any { it.id == c.id }) atual.map { if (it.id == c.id) c else it }
                   else atual.filter { it.id != "outros" && it.id != "invest" && it.id != "receita" } + c +
                        atual.filter { it.id == "outros" || it.id == "invest" || it.id == "receita" }
        val arr = org.json.JSONArray()
        nova.forEach { x ->
            arr.put(JSONObject().apply {
                put("id", x.id); put("nome", x.nome); put("cor", x.cor); put("oculta", x.oculta); put("propria", x.propria)
            })
        }
        Cats.aplicar(arr.toString())
        prefs.edit().putString("categorias", Cats.paraJson()).apply()
    }

    /** Exclui uma categoria criada por você; os lançamentos dela vão para Outros. */
    @Synchronized
    fun excluirCategoria(id: String) {
        val c = Cats.lista.firstOrNull { it.id == id } ?: return
        if (!c.propria) return
        val arr = org.json.JSONArray()
        Cats.lista.filter { it.id != id }.forEach { x ->
            arr.put(JSONObject().apply {
                put("id", x.id); put("nome", x.nome); put("cor", x.cor); put("oculta", x.oculta); put("propria", x.propria)
            })
        }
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
    fun ehLojaFixa(chaveLoja: String?) = chaveLoja != null && chaveLoja in lojasFixas

    @Synchronized
    fun definirPlano(p: Plano) {
        _plano.value = p
        prefs.edit().putLong("renda", p.renda).putLong("fixos", p.fixos).putLong("limiteCartao", p.limiteCartao)
            .putInt("fechamento", p.fechamento).putLong("metaInvestir", p.metaInvestir)
            .putLong("investido", p.investido).putLong("investidoDesde", p.investidoDesde).apply()
    }

    @Synchronized
    fun sugerirCategoria(chaveLoja: String, lojaMaiuscula: String): String =
        aprendidas[chaveLoja] ?: Cats.porPalavras(lojaMaiuscula) ?: "outros"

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
            if (l.fixo) lojasFixas.add(loja) else lojasFixas.remove(loja)
            prefs.edit().putStringSet("lojasFixas", HashSet(lojasFixas)).apply()
            lista = lista.map { if (it.chaveLoja == loja && it.tipo == Tipo.GASTO) it.copy(fixo = l.fixo) else it }
        }
        if (aprender && loja != null && l.tipo == Tipo.GASTO) {
            aprendidas[loja] = l.cat
            prefs.edit().putString("aprendidas", JSONObject(aprendidas as Map<*, *>).toString()).apply()
            lista = lista.map { if (it.chaveLoja == loja && it.tipo == Tipo.GASTO) it.copy(cat = l.cat) else it }
        }
        _itens.value = lista
        salvar()
    }

    @Synchronized
    fun remover(id: String) {
        val alvo = _itens.value.firstOrNull { it.id == id } ?: return
        alvo.chave?.let {
            ignoradas.add(it)
            prefs.edit().putStringSet("ignoradas", HashSet(ignoradas)).apply()
        }
        _itens.value = _itens.value.filter { it.id != id }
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
    )
}
