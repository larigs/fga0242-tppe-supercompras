package supercompras;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * RN-07: fraciona o lote comprado entre os compradores pelo metodo do maior
 * resto (valor de cada SKU, subtotal e frete), sem criar nem perder centavos.
 */
final class Fracionamento {

    private Fracionamento() {
    }

    /**
     * Passo 1: a linha de cada SKU do lote e repartida entre quem pediu o SKU,
     * pela quantidade pedida.
     *
     * @return identificador do comprador para (SKU para valor)
     */
    static Map<String, Map<String, BigDecimal>> valoresPorSku(Map<String, Map<String, Integer>> listas,
            Map<String, Integer> lote, Map<String, BigDecimal> precos) {
        Map<String, Map<String, BigDecimal>> valoresPorComprador = new HashMap<>();
        for (String comprador : listas.keySet()) {
            valoresPorComprador.put(comprador, new HashMap<>());
        }
        for (Map.Entry<String, Integer> linhaDoLote : lote.entrySet()) {
            String sku = linhaDoLote.getKey();
            BigDecimal linha = TotalMercado.valorDaLinha(precos.get(sku), linhaDoLote.getValue());
            Map<String, BigInteger> quantidades = new HashMap<>();
            for (Map.Entry<String, Map<String, Integer>> lista : listas.entrySet()) {
                Integer quantidade = lista.getValue().get(sku);
                if (quantidade != null) {
                    quantidades.put(lista.getKey(), BigInteger.valueOf(quantidade));
                }
            }
            for (Map.Entry<String, BigDecimal> parte : repartir(linha, quantidades).entrySet()) {
                valoresPorComprador.get(parte.getKey()).put(sku, parte.getValue());
            }
        }
        return valoresPorComprador;
    }

    /** Passo 2: subtotal de cada comprador = soma dos seus valores por SKU. */
    static Map<String, BigDecimal> subtotais(Map<String, Map<String, BigDecimal>> valoresPorComprador) {
        Map<String, BigDecimal> subtotais = new HashMap<>();
        for (Map.Entry<String, Map<String, BigDecimal>> valores : valoresPorComprador.entrySet()) {
            BigDecimal subtotal = BigDecimal.ZERO.setScale(TotalMercado.CASAS_DE_DINHEIRO);
            for (BigDecimal valor : valores.getValue().values()) {
                subtotal = subtotal.add(valor);
            }
            subtotais.put(valores.getKey(), subtotal);
        }
        return subtotais;
    }

    /** Passo 3: o frete arredondado e repartido pelo subtotal de cada comprador. */
    static Map<String, BigDecimal> fretes(BigDecimal frete, Map<String, BigDecimal> subtotais) {
        Map<String, BigInteger> subtotaisEmCentavos = new HashMap<>();
        for (Map.Entry<String, BigDecimal> subtotal : subtotais.entrySet()) {
            subtotaisEmCentavos.put(subtotal.getKey(), centavos(subtotal.getValue()));
        }
        return repartir(TotalMercado.arredondar(frete), subtotaisEmCentavos);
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
     * @throws IllegalArgumentException se o valor nao tem 2 casas ou e negativo,
     *         se algum peso e negativo ou se nenhum peso e positivo
     */
    static Map<String, BigDecimal> repartir(BigDecimal valor, Map<String, BigInteger> pesos) {
        // pre-condicoes: falha cedo em vez de devolver partes negativas ou erradas
        if (valor.scale() != TotalMercado.CASAS_DE_DINHEIRO || valor.signum() < 0) {
            throw new IllegalArgumentException("valor a repartir deve ter 2 casas e nao ser negativo");
        }
        BigInteger somaDosPesos = BigInteger.ZERO;
        for (BigInteger peso : pesos.values()) {
            if (peso.signum() < 0) {
                throw new IllegalArgumentException("peso negativo no fracionamento");
            }
            somaDosPesos = somaDosPesos.add(peso);
        }
        if (somaDosPesos.signum() == 0) {
            throw new IllegalArgumentException("fracionamento sem nenhum peso positivo");
        }
        BigInteger centavos = centavos(valor);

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
        // pos-condicao: nenhum centavo criado nem perdido
        assert soma(partes).equals(centavos) : "soma das partes diferente do valor repartido";

        Map<String, BigDecimal> emReais = new HashMap<>();
        for (Map.Entry<String, BigInteger> parte : partes.entrySet()) {
            emReais.put(parte.getKey(), new BigDecimal(parte.getValue(), TotalMercado.CASAS_DE_DINHEIRO));
        }
        return emReais;
    }

    private static BigInteger soma(Map<String, BigInteger> partes) {
        BigInteger soma = BigInteger.ZERO;
        for (BigInteger parte : partes.values()) {
            soma = soma.add(parte);
        }
        return soma;
    }

    /** Valor com 2 casas convertido para centavos inteiros. */
    private static BigInteger centavos(BigDecimal valor) {
        return valor.movePointRight(TotalMercado.CASAS_DE_DINHEIRO).toBigIntegerExact();
    }
}
