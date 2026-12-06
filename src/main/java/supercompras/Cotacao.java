package supercompras;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.Map;

/**
 * Cotacao de um mercado para o lote, ja com o total da RN-05. O nome e lido uma
 * vez, na cotacao: o mesmo valor serve para ordenar, para o resultado e para o log.
 */
record Cotacao(Mercado mercado, String nome, Map<String, BigDecimal> precos, BigDecimal frete, BigDecimal total) {

    /** RN-05 e RN-06: menor total primeiro; no empate, menor nome (String.compareTo). */
    static final Comparator<Cotacao> MAIS_BARATA_PRIMEIRO =
            Comparator.comparing(Cotacao::total).thenComparing(Cotacao::nome);
}
