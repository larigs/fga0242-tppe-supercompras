package supercompras;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Dublê de mercado lento (pacote 1): espera um tempo antes de cada chamada e então
 * delega ao mercado base. Se a thread for interrompida durante a espera, a
 * interrupção é preservada e a chamada falha com {@link MercadoIndisponivelException}.
 */
final class MercadoLento implements Mercado {

    private final Mercado base;
    private final long milissegundos;

    MercadoLento(Mercado base, long milissegundos) {
        this.base = base;
        this.milissegundos = milissegundos;
    }

    private void esperar() throws MercadoIndisponivelException {
        try {
            Thread.sleep(milissegundos);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MercadoIndisponivelException("espera interrompida", e);
        }
    }

    @Override
    public String nome() {
        return base.nome();
    }

    @Override
    public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
            throws MercadoIndisponivelException {
        esperar();
        return base.cotarPrecosUnitarios(itens);
    }

    @Override
    public BigDecimal frete(Map<String, Integer> itens) throws MercadoIndisponivelException {
        esperar();
        return base.frete(itens);
    }

    @Override
    public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios)
            throws MercadoIndisponivelException {
        esperar();
        return base.comprar(itens, precosUnitarios);
    }
}
