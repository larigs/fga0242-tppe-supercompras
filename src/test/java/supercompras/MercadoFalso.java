package supercompras;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Dublê de mercado bem-comportado (pacote 1): o mesmo preço unitário para todo SKU,
 * frete fixo, aceita toda compra e conta quantas recebeu.
 */
final class MercadoFalso implements Mercado {

    private final String nome;
    private final BigDecimal preco;
    private final BigDecimal frete;
    private int compras;

    MercadoFalso(String nome, String preco, String frete) {
        this.nome = nome;
        this.preco = new BigDecimal(preco);
        this.frete = new BigDecimal(frete);
    }

    int compras() {
        return compras;
    }

    @Override
    public String nome() {
        return nome;
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
        Map<String, BigDecimal> precos = new HashMap<>();
        for (String sku : itens.keySet()) {
            precos.put(sku, preco);
        }
        return precos;
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) {
        return frete;
    }

    @Override
    public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
        compras++;
        return "PROTO-" + nome;
    }
}
