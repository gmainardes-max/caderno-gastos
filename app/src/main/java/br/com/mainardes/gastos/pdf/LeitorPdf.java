package br.com.mainardes.gastos.pdf;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lê a fatura do Bradesco Cartões e o extrato da conta Bradesco a partir das letras do PDF
 * (texto + posição). Não depende de Android: recebe os caracteres já extraídos.
 */
public final class LeitorPdf {

    private LeitorPdf() {}

    /** Um caractere do PDF: x e y em pontos, y crescendo para baixo (linha de base). */
    public static final class Ch {
        public final String t;
        public final float x, y, w;
        public Ch(String t, float x, float y, float w) { this.t = t; this.x = x; this.y = y; this.w = w; }
    }

    /** Pedaço de texto contínuo numa linha (palavras separadas por espaço simples). */
    public static final class Pedaco {
        public float x0, x1;
        final StringBuilder sb = new StringBuilder();
        public String texto() { return sb.toString().trim(); }
        @Override public String toString() { return "[" + (int) x0 + "-" + (int) x1 + " " + texto() + "]"; }
    }

    public static final class Linha {
        public final float y;
        public final List<Pedaco> pedacos = new ArrayList<>();
        Linha(float y) { this.y = y; }
        public String texto() {
            StringBuilder b = new StringBuilder();
            for (Pedaco p : pedacos) { if (b.length() > 0) b.append("  "); b.append(p.texto()); }
            return b.toString();
        }
    }

    /** Um lançamento lido do PDF. */
    public static final class Item {
        public LocalDate data;
        public String desc;          // texto original (loja, nome, histórico)
        public String detalhe;       // cidade (fatura) ou complemento (extrato)
        public String historico;     // extrato: PIX ENVIADO, TARIFA BANCARIA...
        public long valor;           // centavos
        public boolean entrada;
        public String cartao;        // final do cartão (fatura)
        public int parcela, parcelas;
        @Override public String toString() {
            return data + " " + (entrada ? "+" : "-") + valor + " " + (cartao != null ? cartao + " " : "") + desc
                + (parcelas > 0 ? " (" + parcela + "/" + parcelas + ")" : "") + (detalhe != null ? " | " + detalhe : "")
                + (historico != null ? " {" + historico + "}" : "");
        }
    }

    public static final class Resultado {
        public String tipo = "desconhecido";   // "fatura", "extrato", "desconhecido"
        public final List<Item> itens = new ArrayList<>();
        public LocalDate vencimento, fechamento, referencia;
        public String titular;
        public int pagamentosIgnorados, transferenciasProprias, outrosIgnorados, estornos, pagosComCartao;
        public boolean semTexto;
    }

    // ---------------------------------------------------------------- agrupamento

    private static final float TOL_LINHA = 2.0f;
    private static final float GAP_PEDACO = 4.0f;
    private static final float GAP_ESPACO = 0.8f;

    /** Agrupa os caracteres de uma página em linhas e pedaços. */
    public static List<Linha> agrupar(List<Ch> chars) {
        List<Ch> vis = new ArrayList<>();
        for (Ch c : chars) if (c.t != null && !c.t.trim().isEmpty()) vis.add(c);
        vis.sort(Comparator.comparingDouble((Ch c) -> c.y).thenComparingDouble(c -> c.x));
        // Alguns PDFs desenham a mesma letra duas vezes para simular negrito.
        List<Ch> unicos = new ArrayList<>();
        for (Ch c : vis) {
            boolean dup = false;
            for (int k = unicos.size() - 1; k >= 0 && k >= unicos.size() - 4; k--) {
                Ch u = unicos.get(k);
                if (u.t.equals(c.t) && Math.abs(u.x - c.x) < 0.6f && Math.abs(u.y - c.y) < 0.6f) { dup = true; break; }
            }
            if (!dup) unicos.add(c);
        }
        vis = unicos;
        List<List<Ch>> grupos = new ArrayList<>();
        List<Float> ys = new ArrayList<>();
        for (Ch c : vis) {
            int idx = -1;
            for (int i = grupos.size() - 1; i >= 0 && i >= grupos.size() - 3; i--) {
                if (Math.abs(ys.get(i) - c.y) <= TOL_LINHA) { idx = i; break; }
            }
            if (idx < 0) { grupos.add(new ArrayList<>()); ys.add(c.y); idx = grupos.size() - 1; }
            grupos.get(idx).add(c);
        }
        List<Linha> linhas = new ArrayList<>();
        for (int g = 0; g < grupos.size(); g++) {
            List<Ch> gs = grupos.get(g);
            gs.sort(Comparator.comparingDouble(c -> c.x));
            Linha l = new Linha(ys.get(g));
            Pedaco p = null;
            float fim = 0;
            for (Ch c : gs) {
                float gap = c.x - fim;
                if (p == null || gap > GAP_PEDACO) {
                    p = new Pedaco();
                    p.x0 = c.x;
                    l.pedacos.add(p);
                    fim = c.x + c.w;
                } else {
                    if (gap > GAP_ESPACO) p.sb.append(' ');
                    fim = Math.max(fim, c.x + c.w);
                }
                p.sb.append(c.t);
                p.x1 = fim;
            }
            linhas.add(l);
        }
        linhas.sort(Comparator.comparingDouble(l -> l.y));
        return linhas;
    }

    // ---------------------------------------------------------------- utilidades

    private static final Pattern DINHEIRO = Pattern.compile("^-?\\d{1,3}(?:\\.\\d{3})*,\\d{2}\\s*-?$");
    private static final Pattern DATA_COMPLETA = Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4})");

    static boolean ehDinheiro(String s) { return DINHEIRO.matcher(s.trim()).matches(); }

    static long centavos(String s) {
        String t = s.replace("-", "").replace(".", "").replace(",", "").trim();
        try { return Long.parseLong(t); } catch (NumberFormatException e) { return -1; }
    }

    static String norm(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }

    private static Pedaco acha(List<Linha> linhas, String contem) {
        for (Linha l : linhas) for (Pedaco p : l.pedacos) if (norm(p.texto()).contains(contem)) return p;
        return null;
    }

    // ---------------------------------------------------------------- entrada

    /** Lê o documento inteiro (uma lista de caracteres por página). */
    public static Resultado ler(List<List<Ch>> paginas) {
        List<List<Linha>> pags = new ArrayList<>();
        StringBuilder tudo = new StringBuilder();
        int total = 0;
        for (List<Ch> pg : paginas) {
            total += pg.size();
            List<Linha> ls = agrupar(pg);
            pags.add(ls);
            for (Linha l : ls) tudo.append(l.texto()).append('\n');
        }
        Resultado r = new Resultado();
        if (total < 20) { r.semTexto = true; return r; }
        String t = norm(tudo.toString()).replaceAll("\\s+", " ");
        if (t.contains("SITUACAO DO EXTRATO") && t.contains("MOEDA DE")) {
            r.tipo = "fatura_aberta";
            lerFaturaAberta(pags, t, r);
        } else if (t.contains("FATURA MENSAL") && t.contains("HISTORICO DE LANCAMENTOS")) {
            r.tipo = "fatura";
            lerFatura(pags, tudo.toString(), r);
        } else if (t.contains("EXTRATO DE:") && t.contains("HISTORICO") && t.contains("SALDO")) {
            r.tipo = "extrato";
            lerExtrato(pags, r);
        }
        return r;
    }

    // ---------------------------------------------------------------- fatura

    private static final Pattern CODIGO = Pattern.compile("(20\\d{2})(\\d{2})(\\d{2})(20\\d{2})(\\d{2})(\\d{2})");
    private static final Pattern INICIO_DATA = Pattern.compile("^(\\d{2})/(\\d{2})(?!/\\d)\\s*(.*)$");
    private static final Pattern PARCELA_FIM = Pattern.compile("^(.*?)\\s*(\\d{2})/(\\d{2})$");
    private static final Pattern CARTAO = Pattern.compile("CARTAO\\s+\\d{4}\\s+X{4}\\s+X{4}\\s+(\\d{4})");
    private static final Pattern ENCARGO = Pattern.compile("^(ENCARGOS|IOF|JUROS|MULTA|ANUIDADE|TARIFA)", Pattern.CASE_INSENSITIVE);

    private static LocalDate dataValida(String a, String m, String d) {
        try { return LocalDate.of(Integer.parseInt(a), Integer.parseInt(m), Integer.parseInt(d)); }
        catch (Exception e) { return null; }
    }

    private static void lerFatura(List<List<Linha>> pags, String texto, Resultado r) {
        // Datas de fechamento e vencimento vêm no código no topo da fatura.
        Matcher mc = CODIGO.matcher(texto.replace(" ", ""));
        while (mc.find()) {
            LocalDate f = dataValida(mc.group(1), mc.group(2), mc.group(3));
            LocalDate v = dataValida(mc.group(4), mc.group(5), mc.group(6));
            if (f != null && v != null) {
                long dias = ChronoUnit.DAYS.between(f, v);
                if (dias > 0 && dias <= 25) { r.fechamento = f; r.vencimento = v; break; }
            }
        }
        if (r.vencimento == null) {
            // Plano B: primeira data completa depois de "Vencimento".
            int i = norm(texto).indexOf("VENCIMENTO");
            if (i >= 0) {
                Matcher md = DATA_COMPLETA.matcher(texto.substring(i));
                if (md.find()) r.vencimento = dataValida(md.group(3), md.group(2), md.group(1));
            }
        }
        if (r.fechamento == null) r.fechamento = r.vencimento != null ? r.vencimento.minusDays(14) : LocalDate.now();

        String cartao = null;
        boolean dentro = false;
        float histX = 60, cidadeX = 200, limiteX = 360;

        for (List<Linha> ls : pags) {
            // Colunas da página (quando o cabeçalho aparece).
            Pedaco h = acha(ls, "HISTORICO DE LANCAMENTOS");
            if (h != null) {
                dentro = true;
                histX = h.x0;
                Pedaco c = acha(ls, "CIDADE");
                if (c != null) cidadeX = c.x0;
                Pedaco lim = acha(ls, "LIMITES");
                limiteX = lim != null ? lim.x0 - 1 : Math.max(cidadeX + 140, 340);
            }
            if (!dentro) continue;

            for (Linha l : ls) {
                List<Pedaco> esq = new ArrayList<>();
                for (Pedaco p : l.pedacos) if (p.x0 < limiteX) esq.add(p);
                if (esq.isEmpty()) continue;
                String junto = "";
                for (Pedaco p : esq) junto += p.texto() + "  ";
                Matcher mcart = CARTAO.matcher(norm(junto));
                if (mcart.find()) { cartao = mcart.group(1); continue; }
                String nj = norm(junto);
                if (nj.startsWith("TOTAL")) continue;

                // Valor em R$: o pedaço numérico mais à direita, antes da coluna lateral.
                Pedaco val = null;
                for (Pedaco p : esq) if (ehDinheiro(p.texto()) && p.x0 > cidadeX && (val == null || p.x1 > val.x1)) val = p;
                if (val == null) continue;
                String vt = val.texto();
                int iv = esq.indexOf(val);
                boolean credito = vt.endsWith("-") || (iv + 1 < esq.size() && esq.get(iv + 1).texto().equals("-"));

                // Data no começo da linha (às vezes colada na descrição).
                Pedaco primeiro = esq.get(0);
                Matcher md = INICIO_DATA.matcher(primeiro.texto());
                LocalDate data = null;
                StringBuilder desc = new StringBuilder();
                StringBuilder cidade = new StringBuilder();
                boolean encargo = false;
                if (md.matches() && primeiro.x0 < histX) {
                    int dia = Integer.parseInt(md.group(1)), mes = Integer.parseInt(md.group(2));
                    data = dataNaFatura(dia, mes, r.fechamento);
                    if (!md.group(3).isEmpty()) desc.append(md.group(3));
                } else if (ENCARGO.matcher(primeiro.texto()).find()) {
                    encargo = true;
                    data = r.fechamento.minusDays(1);
                    desc.append(primeiro.texto());
                } else {
                    continue;
                }
                if (data == null) continue;
                for (Pedaco p : esq) {
                    if (p == primeiro || p == val || ehDinheiro(p.texto()) || p.texto().equals("-")) continue;
                    if (p.x0 < cidadeX - 2) { if (desc.length() > 0) desc.append(' '); desc.append(p.texto()); }
                    else if (cidade.length() == 0 && !encargo) cidade.append(p.texto());
                }

                if (credito) {
                    String nd = norm(desc.toString());
                    if (nd.contains("PAG ") || nd.startsWith("PAGTO") || nd.contains("PAGAMENTO")) { r.pagamentosIgnorados++; continue; }
                    // Estorno: cancela a compra de mesmo valor no mesmo cartão; se ela não está nesta fatura, vira entrada.
                    long v = centavos(vt);
                    Item alvo = null;
                    for (int k = r.itens.size() - 1; k >= 0; k--) {
                        Item x = r.itens.get(k);
                        if (!x.entrada && x.valor == v && java.util.Objects.equals(x.cartao, cartao)) { alvo = x; break; }
                    }
                    r.estornos++;
                    if (alvo != null) { r.itens.remove(alvo); continue; }
                    Item e = new Item();
                    e.data = data; e.valor = v; e.entrada = true; e.cartao = cartao;
                    e.desc = "Estorno " + desc.toString().trim();
                    e.historico = "ESTORNO";
                    r.itens.add(e);
                    continue;
                }

                Item it = new Item();
                String d = desc.toString().trim().replaceAll("\\s{2,}", " ");
                Matcher mp = PARCELA_FIM.matcher(d);
                if (mp.matches()) {
                    it.parcela = Integer.parseInt(mp.group(2));
                    it.parcelas = Integer.parseInt(mp.group(3));
                    d = mp.group(1).trim();
                    if (it.parcelas < it.parcela || it.parcelas == 0) { it.parcela = 0; it.parcelas = 0; }
                }
                if (encargo) { d = d.replaceAll("(?i)sobre\\s*parcelado", "sobre parcelado"); }
                d = d.replaceAll("\\s+\\d{1,3}(?:\\.\\d{3})*,\\d{2}.*$", "").trim();
                if (d.isEmpty()) continue;
                it.desc = d;
                it.detalhe = cidade.length() > 0 ? cidade.toString() : null;
                it.valor = centavos(vt);
                if (it.valor <= 0) continue;
                it.entrada = false;
                it.cartao = cartao;
                // Parcela 2 em diante é cobrança deste ciclo, não compra nova.
                it.data = (it.parcelas > 0 && it.parcela > 1) ? r.fechamento.minusDays(1) : data;
                if (!it.data.isBefore(r.fechamento)) it.data = r.fechamento.minusDays(1);
                it.historico = encargo ? "ENCARGO" : null;
                r.itens.add(it);
            }
        }
    }

    // ---------------------------------------------------------------- fatura em aberto (app Bradesco Cartões)

    private static final Pattern CARTAO_ABERTA = Pattern.compile("X{4}\\.X{4}\\.X{4}\\.(\\d{4})");
    private static final Pattern DIA_MES = Pattern.compile("^(\\d{2})/(\\d{2})$");
    private static final Pattern PARCELA_TXT = Pattern.compile("^(.*?)\\s*(\\d{1,2})/(\\d{1,2})$");

    private static void lerFaturaAberta(List<List<Linha>> pags, String textoNorm, Resultado r) {
        Matcher md = Pattern.compile("DATA:\\s*(\\d{2})/(\\d{2})/(\\d{4})").matcher(textoNorm);
        LocalDate ref = md.find() ? dataValida(md.group(3), md.group(2), md.group(1)) : null;
        if (ref == null) ref = LocalDate.now();
        r.fechamento = null;
        r.vencimento = null;
        r.referencia = ref;

        float histX = 108, moedaX = 290, rX1 = 549, dataX1 = 100;
        String cartao = null;

        for (List<Linha> ls : pags) {
            Pedaco h = acha(ls, "HISTORICO"), mo = acha(ls, "MOEDA DE");
            if (h != null) { histX = h.x0 - 3; dataX1 = h.x0 - 5; }
            if (mo != null) moedaX = mo.x0 - 3;
            // cabeçalho "R$" da última coluna
            for (Linha l : ls) for (Pedaco p : l.pedacos) if (p.texto().equals("R$") && p.x0 > moedaX + 100) rX1 = p.x1;

            // Todos os pedaços da página com a altura da linha, e as linhas com data.
            List<float[]> datasY = new ArrayList<>();
            List<Pedaco> datas = new ArrayList<>();
            List<Float> cartoesY = new ArrayList<>();
            List<String> cartoes = new ArrayList<>();
            for (Linha l : ls) for (Pedaco p : l.pedacos) {
                Matcher mc = CARTAO_ABERTA.matcher(p.texto());
                if (mc.find()) { cartoesY.add(l.y); cartoes.add(mc.group(1)); }
                if (p.x1 <= dataX1 + 2 && DIA_MES.matcher(p.texto()).matches()) { datasY.add(new float[]{l.y}); datas.add(p); }
            }
            float totalY = Float.MAX_VALUE;
            for (Linha l : ls) for (Pedaco p : l.pedacos) if (norm(p.texto()).startsWith("TOTAL ") && l.y < totalY && p.x0 >= histX - 2 && p.x0 < moedaX) totalY = l.y;

            for (int i = 0; i < datas.size(); i++) {
                float y = datasY.get(i)[0];
                float de = i > 0 ? (datasY.get(i - 1)[0] + y) / 2 : y - 16;
                float ate = i + 1 < datas.size() ? (datasY.get(i + 1)[0] + y) / 2 : y + 16;
                de = Math.max(de, y - 16); ate = Math.min(Math.min(ate, y + 16), totalY - 1);
                // Cartão vigente: o último cabeçalho de cartão acima desta linha.
                for (int k = 0; k < cartoesY.size(); k++) if (cartoesY.get(k) < y) cartao = cartoes.get(k);

                StringBuilder desc = new StringBuilder();
                Pedaco val = null; float valDist = Float.MAX_VALUE;
                for (Linha l : ls) {
                    if (l.y < de || l.y > ate) continue;
                    for (Pedaco p : l.pedacos) {
                        String tx = p.texto();
                        if (p.x0 >= histX - 2 && p.x1 <= moedaX + 2 && !ehDinheiro(tx)) {
                            if (desc.length() > 0) desc.append(' ');
                            desc.append(tx);
                        } else if (ehDinheiro(tx) && Math.abs(p.x1 - rX1) < 20) {
                            float dd = Math.abs(l.y - y);
                            if (dd < valDist) { val = p; valDist = dd; }
                        }
                    }
                }
                if (val == null) continue;
                String d = desc.toString().trim().replaceAll("\\s{2,}", " ");
                String nd = norm(d);
                Matcher mdm = DIA_MES.matcher(datas.get(i).texto());
                if (!mdm.matches()) continue;
                LocalDate data = dataNaFatura(Integer.parseInt(mdm.group(1)), Integer.parseInt(mdm.group(2)), ref);
                if (data == null || d.isEmpty()) continue;
                String vt = val.texto();
                long v = centavos(vt);
                if (v <= 0 || nd.startsWith("SALDO ANTERIOR")) continue;

                if (vt.trim().startsWith("-") || vt.trim().endsWith("-")) {
                    if (nd.contains("PAG ") || nd.startsWith("PAGTO") || nd.contains("PAGAMENTO")) { r.pagamentosIgnorados++; continue; }
                    estornar(r, cartao, v, data, d);
                    continue;
                }

                Item it = new Item();
                Matcher mp = PARCELA_TXT.matcher(d);
                if (mp.matches()) {
                    int n = Integer.parseInt(mp.group(2)), tot = Integer.parseInt(mp.group(3));
                    if (tot >= n && n >= 1 && tot > 1) { it.parcela = n; it.parcelas = tot; d = mp.group(1).trim(); }
                }
                boolean encargo = ENCARGO.matcher(nd).find();
                it.desc = d;
                it.valor = v;
                it.cartao = cartao;
                it.historico = encargo ? "ENCARGO" : null;
                // Parcela 2 em diante é cobrança deste ciclo: entra no mês da fatura.
                it.data = (it.parcelas > 0 && it.parcela > 1) || (encargo && data.isBefore(ref.minusDays(40))) ? ref : data;
                r.itens.add(it);
            }
        }
    }

    private static void estornar(Resultado r, String cartao, long v, LocalDate data, String desc) {
        Item alvo = null;
        for (int k = r.itens.size() - 1; k >= 0; k--) {
            Item x = r.itens.get(k);
            if (!x.entrada && x.valor == v && java.util.Objects.equals(x.cartao, cartao)) { alvo = x; break; }
        }
        r.estornos++;
        if (alvo != null) { r.itens.remove(alvo); return; }
        Item e = new Item();
        e.data = data; e.valor = v; e.entrada = true; e.cartao = cartao;
        e.desc = "Estorno " + desc;
        e.historico = "ESTORNO";
        r.itens.add(e);
    }

    /** Ano da compra a partir do fechamento: compras são sempre antes do fechamento. */
    static LocalDate dataNaFatura(int dia, int mes, LocalDate fechamento) {
        try {
            LocalDate d = LocalDate.of(fechamento.getYear(), mes, dia);
            if (d.isAfter(fechamento.plusDays(5))) d = d.minusYears(1);
            return d;
        } catch (Exception e) { return null; }
    }

    // ---------------------------------------------------------------- extrato

    private static final Pattern DOCTO = Pattern.compile("^\\d{6,8}$");
    private static final Pattern NOME_PIX = Pattern.compile("^(?:REM|DES):\\s*(.*?)(?:\\s+\\d{2}/\\d{2})?$", Pattern.CASE_INSENSITIVE);

    private static void lerExtrato(List<List<Linha>> pags, Resultado r) {
        float credX = 426, debX = 490, saldoX = 555, histX = 108, docX = 300;
        LocalDate dataAtual = null;
        String titular = null;
        List<Item> saques = new ArrayList<>();

        for (List<Linha> ls : pags) {
            Pedaco c = acha(ls, "CREDITO (R$)"), d = acha(ls, "DEBITO (R$)"), s = acha(ls, "SALDO (R$)");
            Pedaco h = acha(ls, "HISTORICO"), dc = acha(ls, "DOCTO");
            if (c != null) credX = c.x1;
            if (d != null) debX = d.x1;
            if (s != null) saldoX = s.x1;
            if (h != null) histX = h.x0 - 3;
            if (dc != null) docX = dc.x0 - 6;
            Pedaco nome = acha(ls, "NOME:");
            if (nome != null && titular == null) titular = nome.texto().replaceFirst("(?i)^nome:\\s*", "").trim();

            float topoTabela = h != null ? linhaDe(ls, h) : -1;

            for (int i = 0; i < ls.size(); i++) {
                Linha l = ls.get(i);
                if (topoTabela >= 0 && l.y <= topoTabela + 0.5f) continue;
                Pedaco docto = null;
                List<Pedaco> valores = new ArrayList<>();
                for (Pedaco p : l.pedacos) {
                    String tx = p.texto();
                    if (DOCTO.matcher(tx).matches() && p.x0 >= docX - 10 && p.x1 < credX - 30) docto = p;
                    else if (ehDinheiro(tx)) valores.add(p);
                }
                // A data aparece na linha do valor (ou sozinha) na primeira coluna.
                for (Pedaco p : l.pedacos) {
                    Matcher md = DATA_COMPLETA.matcher(p.texto());
                    if (p.x0 < histX && md.matches()) dataAtual = dataValida(md.group(3), md.group(2), md.group(1));
                }
                if (docto == null || valores.isEmpty() || dataAtual == null) continue;

                // Valor do lançamento: o que está na coluna de crédito ou de débito (não o saldo).
                Pedaco val = null;
                boolean entrada = false;
                for (Pedaco p : valores) {
                    float dCred = Math.abs(p.x1 - credX), dDeb = Math.abs(p.x1 - debX), dSal = Math.abs(p.x1 - saldoX);
                    if (dSal < dCred && dSal < dDeb) continue;
                    val = p;
                    entrada = dCred < dDeb;
                    break;
                }
                if (val == null) continue;

                // Histórico: na mesma linha (coluna do histórico) ou logo acima.
                String hist = textoNaColuna(l, histX, docX);
                Linha acima = i > 0 ? ls.get(i - 1) : null;
                Linha abaixo = i + 1 < ls.size() ? ls.get(i + 1) : null;
                if (hist.isEmpty() && acima != null && l.y - acima.y < 7.5f && soTexto(acima, histX, docX))
                    hist = textoNaColuna(acima, histX, docX);
                String det = "";
                if (abaixo != null && abaixo.y - l.y < 7.5f && soTexto(abaixo, histX, docX))
                    det = textoNaColuna(abaixo, histX, docX);
                if (hist.isEmpty()) continue;

                Item it = new Item();
                it.data = dataAtual;
                it.valor = centavos(val.texto());
                it.entrada = entrada;
                it.historico = hist;
                String nh = norm(hist), nd = norm(det);
                Matcher mn = NOME_PIX.matcher(det);
                String nomePix = mn.matches() ? mn.group(1).trim() : null;
                it.desc = nomePix != null ? nomePix : (!det.isEmpty() ? det : hist);
                it.detalhe = det.isEmpty() ? null : det;
                if (it.valor <= 0) continue;

                // O que não é gasto nem renda.
                if (!entrada && nh.contains("PAGTO") && (nd.contains("BANCO BRADESCO") || nd.contains("BRADESCO CARTOES"))) {
                    r.pagamentosIgnorados++; continue;
                }
                if (entrada && nh.contains("SAQUE CARTAO")) { saques.add(it); r.outrosIgnorados++; continue; }
                if (entrada && nh.startsWith("RENTAB")) { r.outrosIgnorados++; continue; }
                if (nomePix != null && titular != null && mesmaPessoa(nomePix, titular)) { r.transferenciasProprias++; continue; }

                r.itens.add(it);
            }
        }
        r.titular = titular;
        // Saque do cartão que virou Pix: o gasto já aparece na fatura como "PIX CARTAO DE CREDITO".
        for (Item sq : saques) {
            Item alvo = null;
            for (Item x : r.itens) {
                if (!x.entrada && x.valor == sq.valor && Math.abs(ChronoUnit.DAYS.between(sq.data, x.data)) <= 1) { alvo = x; break; }
            }
            if (alvo != null) { r.itens.remove(alvo); r.pagosComCartao++; }
        }
    }

    private static float linhaDe(List<Linha> ls, Pedaco p) {
        for (Linha l : ls) if (l.pedacos.contains(p)) return l.y;
        return -1;
    }

    private static boolean soTexto(Linha l, float histX, float docX) {
        for (Pedaco p : l.pedacos) {
            if (ehDinheiro(p.texto()) || DOCTO.matcher(p.texto()).matches()) return false;
            if (p.x0 < histX && DATA_COMPLETA.matcher(p.texto()).find()) return false;
        }
        return !textoNaColuna(l, histX, docX).isEmpty();
    }

    private static String textoNaColuna(Linha l, float histX, float docX) {
        StringBuilder b = new StringBuilder();
        for (Pedaco p : l.pedacos) {
            if (p.x0 >= histX - 2 && p.x0 < docX && !ehDinheiro(p.texto()) && !DOCTO.matcher(p.texto()).matches()) {
                if (b.length() > 0) b.append(' ');
                b.append(p.texto());
            }
        }
        return b.toString().trim();
    }

    /** "Maria Souza d" (nome cortado no extrato) x "MARIA SOUZA DE OLIVEIRA" (titular da conta). */
    static boolean mesmaPessoa(String nome, String titular) {
        String[] a = norm(nome).trim().split("\\s+"), b = norm(titular).trim().split("\\s+");
        if (a.length < 2 || b.length < 2) return false;
        return a[0].equals(b[0]) && a[1].equals(b[1]);
    }
}
