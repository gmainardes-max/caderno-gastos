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
)

data class Cat(val id: String, val nome: String, val cor: Long)

object Cats {
    val lista = listOf(
        Cat("alim", "Alimentação", 0xFFD9822B),
        Cat("merc", "Mercado", 0xFF3E8E5E),
        Cat("trans", "Transporte", 0xFF2F6FB3),
        Cat("casa", "Casa", 0xFF8A5CB8),
        Cat("contas", "Contas e assinaturas", 0xFFC2A11A),
        Cat("saude", "Saúde", 0xFFC8506B),
        Cat("lazer", "Lazer", 0xFF1F9AA6),
        Cat("obra", "Obra e material", 0xFF8B6B4A),
        Cat("outros", "Outros", 0xFF7D8A84),
        Cat("receita", "Entrada", 0xFF1E7A57),
    )
    val gastos get() = lista.filter { it.id != "receita" }
    fun get(id: String) = lista.firstOrNull { it.id == id } ?: lista.first { it.id == "outros" }

    /** Palavras que indicam a categoria, procuradas no nome da loja. */
    private val regras: List<Pair<String, List<String>>> = listOf(
        "trans" to listOf("POSTO", "SHELL", "IPIRANGA", "PETROBRAS", "COMBUST", "UBER", "99 ", "99APP", "ESTACION", "PEDAGIO", "SEM PARAR", "CONECTCAR", "VELOE", "AUTOPECAS", "AUTO PECAS"),
        "merc" to listOf("CONDOR", "MUFFATO", "ANGELONI", "CARREFOUR", "ATACADAO", "ASSAI", "SUPERMERC", "MERCADO", "FESTVAL", "JACOMAR", "HIPER", "BISTEK", "ATACAD", "HORTIFRUTI", "SACOLAO"),
        "alim" to listOf("RESTAUR", "LANCHON", "PADARIA", "PANIFIC", "IFOOD", "CAFE", "PIZZ", "BURGER", "MCDONALD", "MC DONALD", "CHURRASC", "SUSHI", "LANCHES", "DOCERIA", "SORVET", "BAR "),
        "saude" to listOf("DROGA", "FARMA", "PANVEL", "RAIA", "NISSEI", "PACHECO", "CLINICA", "HOSPITAL", "LABORAT", "ODONTO", "UNIMED"),
        "contas" to listOf("ANTHROPIC", "CLAUDE", "OPENAI", "NETFLIX", "SPOTIFY", "GOOGLE", "APPLE", "AMAZON PRIME", "PRIME VIDEO", "MICROSOFT", "YOUTUBE", "DISNEY", "MAX ", "VIVO", "CLARO", "TIM ", "COPEL", "SANEPAR", "COMPAGAS"),
        "obra" to listOf("LEROY", "QUERO QUERO", "QUERO-QUERO", "QUEROQUERO", "TELHA NORTE", "MADEIR", "CONSTRU", "MATERIAIS", "CIMENTO", "FERRAGENS", "TINTAS", "ELETRIC", "HIDRAUL", "VEDACIT", "IMPERMEAB"),
        "lazer" to listOf("CINEMA", "CINEMARK", "INGRESSO", "STEAM", "PLAYSTATION", "XBOX", "HOTEL", "BOOKING", "AIRBNB", "LATAM", "GOL LINHAS", "AZUL LINHAS", "TEATRO", "PARQUE"),
        "casa" to listOf("CASAS BAHIA", "MAGAZINE", "MAGALU", "TOK STOK", "TOKSTOK", "ETNA", "CAMICADO", "MOBLY", "AMERICANAS", "SHOPEE", "MERCADOLIVRE", "MERCADO LIVRE"),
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

    private var aprendidas = mutableMapOf<String, String>()
    private var ignoradas = mutableSetOf<String>()

    @Synchronized
    fun init(ctx: Context) {
        if (pronto) return
        arquivo = File(ctx.filesDir, "lancamentos.json")
        prefs = ctx.getSharedPreferences("gastos", Context.MODE_PRIVATE)
        _itens.value = carregar()
        _orcamento.value = prefs.getLong("orcamento", 0L)
        ignoradas = (prefs.getStringSet("ignoradas", emptySet()) ?: emptySet()).toMutableSet()
        aprendidas = try {
            val o = JSONObject(prefs.getString("aprendidas", "{}") ?: "{}")
            o.keys().asSequence().associateWith { o.getString(it) }.toMutableMap()
        } catch (e: Exception) { mutableMapOf() }
        pronto = true
    }

    fun novoId() = UUID.randomUUID().toString()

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
    fun atualizar(l: Lanc, aprender: Boolean) {
        var lista = _itens.value.map { if (it.id == l.id) l else it }
        val loja = l.chaveLoja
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
    )
}
