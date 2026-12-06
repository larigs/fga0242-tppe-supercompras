package supercompras;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Dublê de mercado que mexe no que recebe (pacote 1): ao cotar, apaga o primeiro SKU
 * do mapa de itens e acrescenta um SKU que não existia. Serve para provar que o
 * sistema entrega ao mercado uma cópia, não o mapa que guarda. Se o mapa recusar a
 * escrita, segue sem alterar e {@link #alterou()} fica falso.
 */
final class MercadoQueAlteraOMapa implements Mercado {

    private final String nome;
    private boolean alterou;

    MercadoQueAlteraOMapa(String nome) {
        this.nome = nome;
    }

    boolean alterou() {
        return alterou;
    }

    @Override
    public String nome() {
        return nome;
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
        Map<String, BigDecimal> precos = new HashMap<>();
        for (String sku : itens.keySet()) {
            precos.put(sku, new BigDecimal("1.00"));
        }
        try {
            String primeiro = itens.keySet().iterator().next();
            itens.remove(primeiro);
            itens.put("INVASOR-9999", 99);
            alterou = true;
        } catch (UnsupportedOperationException recusado) {
            alterou = false;
        }
        return precos;
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) {
        return BigDecimal.ZERO;
    }

    @Override
    public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
        return "PROTO-" + nome;
    }
}
