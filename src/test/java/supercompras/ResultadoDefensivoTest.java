package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotSame;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/**
 * Programação defensiva no que a rodada devolve (RN-12): o resultado não expõe campos
 * públicos e o Pedido entregue a quem chamou não é o mesmo objeto que foi para o repositório.
 */
public class ResultadoDefensivoTest {

    /** Repositório que guarda a referência recebida, sem copiar (o pior caso para quem o usa). */
    private static final class RepositorioQueGuardaReferencia implements PedidoRepositorio {
        final List<Pedido> guardados = new ArrayList<>();

        @Override
        public void salvar(Pedido pedido) {
            guardados.add(pedido);
        }

        @Override
        public List<Pedido> buscarPorComprador(String compradorId) {
            return List.of();
        }
    }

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

    @Test
    public void resultadoRodadaNaoTemCampoPublico() {
        for (Field campo : ResultadoRodada.class.getFields()) {
            assertTrue("campo público exposto: " + campo.getName(), Modifier.isStatic(campo.getModifiers()));
        }
    }

    @Test
    public void alterarOPedidoDoResultadoNaoAlteraOQueFoiParaORepositorio() {
        RepositorioQueGuardaReferencia repo = new RepositorioQueGuardaReferencia();
        SistemaCompras sistema = new SistemaCompras(List.of(new MercadoFixo()), repo);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        ResultadoRodada resultado = sistema.fecharRodada();

        Pedido doResultado = resultado.getPedidos().get(0);
        Pedido guardado = repo.guardados.get(0);
        BigDecimal totalGuardado = guardado.getTotal();
        String mercadoGuardado = guardado.getMercado();

        assertNotSame(guardado, doResultado);
        doResultado.setTotal(new BigDecimal("999.99"));
        doResultado.setMercado("outro");

        assertEquals(totalGuardado, guardado.getTotal());
        assertEquals(mercadoGuardado, guardado.getMercado());
    }
}
