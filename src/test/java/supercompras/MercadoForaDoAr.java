package supercompras;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Dublê de mercado fora do ar (pacote 1): toda operação lança
 * {@link MercadoIndisponivelException}. Conta as chamadas recebidas.
 */
final class MercadoForaDoAr implements Mercado {

    private final String nome;
    private int chamadas;

    MercadoForaDoAr(String nome) {
        this.nome = nome;
    }

    int chamadas() {
        return chamadas;
    }

    @Override
    public String nome() {
        return nome;
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
            throws MercadoIndisponivelException {
        chamadas++;
        throw new MercadoIndisponivelException("mercado fora do ar: cotação");
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) throws MercadoIndisponivelException {
        chamadas++;
        throw new MercadoIndisponivelException("mercado fora do ar: frete");
    }

    @Override
    public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios)
            throws MercadoIndisponivelException {
        chamadas++;
        throw new MercadoIndisponivelException("mercado fora do ar: compra");
    }
}
