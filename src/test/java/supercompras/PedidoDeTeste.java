package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Construtor de pedidos para os testes do repositório (pacote 7). Concentra num só
 * lugar o jeito de montar um {@link Pedido}: se a classe mudar (por exemplo, virar
 * imutável), só este arquivo acompanha.
 */
final class PedidoDeTeste {

    private String compradorId = "ana";
    private String mercado = "Mercado Bom";
    private String protocolo = "PROTO-1";
    private final Map<String, Integer> itens = new LinkedHashMap<>();
    private final Map<String, BigDecimal> valores = new LinkedHashMap<>();
    private BigDecimal frete = new BigDecimal("1.00");

    static PedidoDeTeste umPedido() {
        return new PedidoDeTeste();
    }

    PedidoDeTeste doComprador(String compradorId) {
        this.compradorId = compradorId;
        return this;
    }

    PedidoDeTeste doMercado(String mercado) {
        this.mercado = mercado;
        return this;
    }

    PedidoDeTeste comProtocolo(String protocolo) {
        this.protocolo = protocolo;
        return this;
    }

    PedidoDeTeste comItem(String sku, int quantidade, String valor) {
        itens.put(sku, quantidade);
        valores.put(sku, new BigDecimal(valor));
        return this;
    }

    PedidoDeTeste comFrete(String frete) {
        this.frete = new BigDecimal(frete);
        return this;
    }

    Pedido criar() {
        if (itens.isEmpty()) {
            comItem("LEI-0001", 2, "5.00");
        }
        BigDecimal subtotal = BigDecimal.ZERO.setScale(2);
        for (BigDecimal v : valores.values()) {
            subtotal = subtotal.add(v);
        }
        Pedido p = new Pedido();
        p.setId(protocolo + "-" + compradorId);
        p.setCompradorId(compradorId);
        p.setMercado(mercado);
        p.setProtocolo(protocolo);
        p.setItens(new LinkedHashMap<>(itens));
        p.setValoresPorSku(new LinkedHashMap<>(valores));
        p.setSubtotal(subtotal);
        p.setFrete(frete);
        p.setTotal(subtotal.add(frete));
        return p;
    }

    /** Compara campo a campo, inclusive a escala dos BigDecimal (equals, não compareTo). */
    static void assertMesmoPedido(Pedido esperado, Pedido obtido) {
        assertEquals("id", esperado.getId(), obtido.getId());
        assertEquals("compradorId", esperado.getCompradorId(), obtido.getCompradorId());
        assertEquals("mercado", esperado.getMercado(), obtido.getMercado());
        assertEquals("protocolo", esperado.getProtocolo(), obtido.getProtocolo());
        assertEquals("itens", esperado.getItens(), obtido.getItens());
        assertEquals("valoresPorSku", esperado.getValoresPorSku(), obtido.getValoresPorSku());
        assertEquals("subtotal", esperado.getSubtotal(), obtido.getSubtotal());
        assertEquals("frete", esperado.getFrete(), obtido.getFrete());
        assertEquals("total", esperado.getTotal(), obtido.getTotal());
    }
}
