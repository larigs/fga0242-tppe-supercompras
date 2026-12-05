package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

/**
 * Pacote 7: RN-12 no que a rodada devolve. Quem recebe o {@link ResultadoRodada} não
 * consegue alterar a lista de pedidos nem os mapas de cada pedido
 * ({@code UnsupportedOperationException}).
 */
public class ResultadoImutavelTest {

    /** Mercado com preço e frete fixos; sempre aceita a compra. */
    private static final class MercadoFixo implements Mercado {
        @Override
        public String nome() {
            return "Mercado Fixo";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : itens.keySet()) {
                precos.put(sku, new BigDecimal("2.50"));
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return new BigDecimal("3.00");
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            return "PROTO-1";
        }
    }

    private ResultadoRodada resultado;

    @Before
    public void fechaUmaRodadaComDoisCompradores() {
        SistemaCompras sistema = new SistemaCompras(List.of(new MercadoFixo()), new RepositorioEmMemoria());
        sistema.receberLista("ana", Map.of("LEI-0001", 2, "ARR-0002", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 1));
        resultado = sistema.fecharRodada();
    }

    @Test
    public void listaDePedidosNaoAceitaAdicionarRemoverNemTrocar() {
        List<Pedido> pedidos = resultado.getPedidos();
        Pedido primeiro = pedidos.get(0);

        assertThrows(UnsupportedOperationException.class, () -> pedidos.add(primeiro));
        assertThrows(UnsupportedOperationException.class, () -> pedidos.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> pedidos.set(0, primeiro));
        assertThrows(UnsupportedOperationException.class, () -> pedidos.clear());
        assertThrows(UnsupportedOperationException.class, () -> pedidos.sort(null));
        assertEquals(2, resultado.getPedidos().size());
    }

    @Test
    public void valoresPorSkuDeCadaPedidoNaoAceitamAlteracao() {
        for (Pedido pedido : resultado.getPedidos()) {
            Map<String, BigDecimal> valores = pedido.getValoresPorSku();
            assertThrows(UnsupportedOperationException.class, () -> valores.put("LEI-0001", BigDecimal.ONE));
            assertThrows(UnsupportedOperationException.class, () -> valores.remove("LEI-0001"));
            assertThrows(UnsupportedOperationException.class, () -> valores.clear());
            assertThrows(UnsupportedOperationException.class,
                    () -> valores.entrySet().iterator().next().setValue(BigDecimal.ZERO));
        }
    }

    @Test
    public void itensDeCadaPedidoNaoAceitamAlteracao() {
        // já vale desde o pacote 2 (ListaDeCompras imutável): fica como caracterização
        for (Pedido pedido : resultado.getPedidos()) {
            Map<String, Integer> itens = pedido.getItens();
            assertThrows(UnsupportedOperationException.class, () -> itens.put("LEI-0001", 999));
            assertThrows(UnsupportedOperationException.class, () -> itens.clear());
        }
    }

    @Test
    public void valoresContinuamCorretosDepoisDasTentativasDeAlterar() {
        Pedido ana = resultado.getPedidos().get(0);
        try {
            ana.getValoresPorSku().put("LEI-0001", new BigDecimal("0.01"));
        } catch (UnsupportedOperationException esperado) {
            // a tentativa é barrada; o valor abaixo continua o do fracionamento
        }
        assertEquals("ana", ana.getCompradorId());
        assertEquals(new BigDecimal("5.00"), ana.getValoresPorSku().get("LEI-0001"));
        assertEquals(new BigDecimal("2.50"), ana.getValoresPorSku().get("ARR-0002"));
    }
}
