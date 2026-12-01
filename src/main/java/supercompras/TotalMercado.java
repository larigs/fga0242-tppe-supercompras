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

    private TotalMercado() {
    }

    static BigDecimal arredondar(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_EVEN);
    }

    static BigDecimal calcular(Map<String, Integer> lote, Map<String, BigDecimal> precos, BigDecimal frete) {
        BigDecimal total = arredondar(frete);
        for (Map.Entry<String, Integer> linha : lote.entrySet()) {
            BigDecimal preco = precos.get(linha.getKey());
            total = total.add(arredondar(preco.multiply(BigDecimal.valueOf(linha.getValue()))));
        }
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
