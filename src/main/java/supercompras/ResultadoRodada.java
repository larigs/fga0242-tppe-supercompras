package supercompras;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ResultadoRodada {
    private final String mercadoVencedor;
    private final String protocolo;
    private final BigDecimal totalLote;
    private final List<Pedido> pedidos;

    /** So o SistemaCompras monta o resultado; os campos nao sao expostos nem mutaveis por fora. */
    ResultadoRodada(String mercadoVencedor, String protocolo, BigDecimal totalLote, List<Pedido> pedidos) {
        this.mercadoVencedor = mercadoVencedor;
        this.protocolo = protocolo;
        this.totalLote = totalLote;
        this.pedidos = new ArrayList<>(pedidos);
    }

    public String getMercadoVencedor() { return mercadoVencedor; }
    public String getProtocolo() { return protocolo; }
    public BigDecimal getTotalLote() { return totalLote; }
    /** RN-12: quem recebe o resultado só lê; a lista devolvida não aceita alteração. */
    public List<Pedido> getPedidos() { return Collections.unmodifiableList(pedidos); }
}
