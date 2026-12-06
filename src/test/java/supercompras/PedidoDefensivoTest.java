package supercompras;

import static org.junit.Assert.assertEquals;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 8: o Pedido nao guarda a referencia dos mapas que recebe. Quem cria um Pedido por
 * fora (o repositorio, um teste, um chamador descuidado) nao consegue altera-lo depois pelo
 * mapa original.
 */
public class PedidoDefensivoTest {

    @Test
    public void alterarOMapaDeItensDepoisDoSetItensNaoMudaOPedido() {
        Map<String, Integer> original = new HashMap<>();
        original.put("LEI-0001", 2);
        Pedido pedido = new Pedido();
        pedido.setItens(original);

        original.put("ARR-0001", 5);
        original.put("LEI-0001", 99);

        assertEquals(1, pedido.getItens().size());
        assertEquals(Integer.valueOf(2), pedido.getItens().get("LEI-0001"));
    }

    @Test
    public void alterarOMapaDeValoresDepoisDoSetValoresPorSkuNaoMudaOPedido() {
        Map<String, BigDecimal> original = new HashMap<>();
        original.put("LEI-0001", new BigDecimal("5.00"));
        Pedido pedido = new Pedido();
        pedido.setValoresPorSku(original);

        original.put("ARR-0001", new BigDecimal("7.00"));
        original.put("LEI-0001", new BigDecimal("0.01"));

        assertEquals(1, pedido.getValoresPorSku().size());
        assertEquals(new BigDecimal("5.00"), pedido.getValoresPorSku().get("LEI-0001"));
    }
}
