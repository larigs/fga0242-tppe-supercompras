package supercompras;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RN-07: reparte um valor em centavos entre os compradores pelo metodo do
 * maior resto, sem criar nem perder centavos.
 */
final class Fracionamento {

    private Fracionamento() {
    }

    /**
     * Reparte {@code valor} proporcionalmente aos pesos de cada comprador.
     * Parte inteira de cada um: floor(T x p / S); resto: (T x p) mod S. Os
     * centavos que sobram vao um a um para o maior resto; no empate de resto,
     * para o menor identificador de comprador.
     *
     * @param valor valor a repartir, em reais com 2 casas
     * @param pesos identificador do comprador para o seu peso (quantidade ou
     *              subtotal em centavos)
     * @return identificador do comprador para a sua parte, em reais com 2 casas
     */
    static Map<String, BigDecimal> repartir(BigDecimal valor, Map<String, BigInteger> pesos) {
        BigInteger centavos = centavos(valor);
        BigInteger somaDosPesos = BigInteger.ZERO;
        for (BigInteger peso : pesos.values()) {
            somaDosPesos = somaDosPesos.add(peso);
        }

        Map<String, BigInteger> partes = new HashMap<>();
        Map<String, BigInteger> restos = new HashMap<>();
        BigInteger distribuido = BigInteger.ZERO;
        for (Map.Entry<String, BigInteger> peso : pesos.entrySet()) {
            BigInteger[] parteEResto = centavos.multiply(peso.getValue()).divideAndRemainder(somaDosPesos);
            partes.put(peso.getKey(), parteEResto[0]);
            restos.put(peso.getKey(), parteEResto[1]);
            distribuido = distribuido.add(parteEResto[0]);
        }

        // maior resto primeiro; no empate, menor identificador (String.compareTo)
        Comparator<String> porMaiorResto = Comparator.comparing(restos::get);
        List<String> fila = new ArrayList<>(pesos.keySet());
        fila.sort(porMaiorResto.reversed().thenComparing(Comparator.naturalOrder()));
        int sobra = centavos.subtract(distribuido).intValueExact();
        for (int i = 0; i < sobra; i++) {
            partes.merge(fila.get(i), BigInteger.ONE, BigInteger::add);
        }

        Map<String, BigDecimal> emReais = new HashMap<>();
        for (Map.Entry<String, BigInteger> parte : partes.entrySet()) {
            emReais.put(parte.getKey(), new BigDecimal(parte.getValue(), TotalMercado.CASAS_DE_DINHEIRO));
        }
        return emReais;
    }

    /** Valor com 2 casas convertido para centavos inteiros. */
    static BigInteger centavos(BigDecimal valor) {
        return valor.movePointRight(TotalMercado.CASAS_DE_DINHEIRO).toBigIntegerExact();
    }
}
