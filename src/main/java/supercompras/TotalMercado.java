package supercompras;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * RN-05: total de um mercado para o lote.
 * total = soma por SKU de arredondar(preco x quantidade) + arredondar(frete),
 * com 2 casas e HALF_EVEN, linha a linha.
 */
final class TotalMercado {

    static final int CASAS_DE_DINHEIRO = 2;

    private TotalMercado() {
    }

    static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(CASAS_DE_DINHEIRO, RoundingMode.HALF_EVEN);
    }

    /** Valor de uma linha do lote: arredondar(preco x quantidade), RN-05. */
    static BigDecimal valorDaLinha(BigDecimal preco, int quantidade) {
        return arredondar(preco.multiply(BigDecimal.valueOf(quantidade)));
    }

    /**
     * Pre-condicao: a cotacao ja passou pela RN-04 (todo SKU do lote tem preco e o
     * frete nao e nulo). Se vier quebrada, falha cedo com IllegalArgumentException,
     * que desqualifica o mercado em vez de gerar um total errado.
     */
    static BigDecimal calcular(Map<String, Integer> lote, Map<String, BigDecimal> precos, BigDecimal frete) {
        if (frete == null) {
            throw new IllegalArgumentException("cotacao sem frete");
        }
        BigDecimal total = arredondar(frete);
        for (Map.Entry<String, Integer> linha : lote.entrySet()) {
            BigDecimal preco = precos.get(linha.getKey());
            if (preco == null) {
                throw new IllegalArgumentException("cotacao sem preco para " + linha.getKey());
            }
            total = total.add(valorDaLinha(preco, linha.getValue()));
        }
        // pos-condicao: soma de valores com 2 casas continua com 2 casas
        assert total.scale() == CASAS_DE_DINHEIRO : "total fora da escala de dinheiro";
        return total;
    }

    /**
     * RN-05 e RN-06: o candidato e melhor se tem total menor ou, empatado,
     * nome menor (String.compareTo). Nao depende da ordem dos mercados.
     */
    static boolean ehMelhor(BigDecimal total, String nome, BigDecimal melhorTotal, String melhorNome) {
        int comparacao = total.compareTo(melhorTotal);
        return comparacao < 0 || (comparacao == 0 && nome.compareTo(melhorNome) < 0);
    }
}
