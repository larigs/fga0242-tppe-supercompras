package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 1: garante que os dublês de mercado compartilhados (falso, hostil, lento e
 * que altera o mapa) se comportam como descrito, para que os demais pacotes possam
 * confiar neles.
 */
public class DublesDeMercadoTest {

    private static Map<String, Integer> itens() {
        Map<String, Integer> itens = new LinkedHashMap<>();
        itens.put("ARR-0001", 2);
        itens.put("FEI-0002", 1);
        return itens;
    }

    @Test
    public void mercadoFalsoCotaMesmoPrecoParaTodoSkuEFreteFixo() throws Exception {
        MercadoFalso mercado = new MercadoFalso("Mercado Bom", "2.50", "1.00");

        Map<String, BigDecimal> precos = mercado.cotarPrecosUnitarios(itens());

        assertEquals("Mercado Bom", mercado.nome());
        assertEquals(2, precos.size());
        assertEquals(new BigDecimal("2.50"), precos.get("ARR-0001"));
        assertEquals(new BigDecimal("2.50"), precos.get("FEI-0002"));
        assertEquals(new BigDecimal("1.00"), mercado.frete(itens()));
    }

    @Test
    public void mercadoFalsoContaComprasEDevolveProtocoloComONome() throws Exception {
        MercadoFalso mercado = new MercadoFalso("Mercado Bom", "2.50", "1.00");

        String protocolo = mercado.comprar(itens(), mercado.cotarPrecosUnitarios(itens()));

        assertEquals("PROTO-Mercado Bom", protocolo);
        assertEquals(1, mercado.compras());
    }

    @Test
    public void mercadoHostilLancaIndisponivelEmTodaOperacaoEContaAsChamadas() {
        MercadoForaDoAr mercado = new MercadoForaDoAr("Fora do ar");

        try {
            mercado.cotarPrecosUnitarios(itens());
            fail("cotar deveria falhar");
        } catch (MercadoIndisponivelException esperado) {
            assertFalse(esperado.getMessage().isEmpty());
        }
        try {
            mercado.frete(itens());
            fail("frete deveria falhar");
        } catch (MercadoIndisponivelException esperado) {
            assertFalse(esperado.getMessage().isEmpty());
        }
        try {
            mercado.comprar(itens(), new LinkedHashMap<String, BigDecimal>());
            fail("comprar deveria falhar");
        } catch (MercadoIndisponivelException esperado) {
            assertFalse(esperado.getMessage().isEmpty());
        }
        assertEquals("Fora do ar", mercado.nome());
        assertEquals(3, mercado.chamadas());
    }

    @Test
    public void mercadoLentoDemoraPeloMenosOTempoPedidoEDelegaAoMercadoBase() throws Exception {
        MercadoFalso base = new MercadoFalso("Mercado Bom", "2.50", "1.00");
        MercadoLento lento = new MercadoLento(base, 60);

        long inicio = System.nanoTime();
        Map<String, BigDecimal> precos = lento.cotarPrecosUnitarios(itens());
        long decorridoMs = (System.nanoTime() - inicio) / 1_000_000L;

        assertTrue("demorou " + decorridoMs + " ms", decorridoMs >= 55);
        assertEquals(new BigDecimal("2.50"), precos.get("ARR-0001"));
        assertEquals("Mercado Bom", lento.nome());
    }

    @Test
    public void mercadoLentoInterrompidoDevolveIndisponivelEPreservaAInterrupcao() {
        MercadoLento lento = new MercadoLento(new MercadoFalso("Mercado Bom", "2.50", "1.00"), 5000);

        Thread.currentThread().interrupt();
        try {
            lento.frete(itens());
            fail("deveria falhar ao ser interrompido");
        } catch (MercadoIndisponivelException esperado) {
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            // limpa a interrupção, mesmo se o teste falhar, para não contaminar os outros
            Thread.interrupted();
        }
    }

    @Test
    public void mercadoQueAlteraOMapaMexeNoMapaDeItensRecebido() throws Exception {
        MercadoQueAlteraOMapa mercado = new MercadoQueAlteraOMapa("Mexe no mapa");
        Map<String, Integer> recebido = itens();

        mercado.cotarPrecosUnitarios(recebido);

        assertFalse(recebido.equals(itens()));
        assertTrue(mercado.alterou());
    }

    @Test
    public void mercadoQueAlteraOMapaNaoQuebraQuandoOMapaERecusadoParaEscrita() throws Exception {
        MercadoQueAlteraOMapa mercado = new MercadoQueAlteraOMapa("Mexe no mapa");
        Map<String, Integer> protegido = java.util.Collections.unmodifiableMap(itens());

        Map<String, BigDecimal> precos = mercado.cotarPrecosUnitarios(protegido);

        assertFalse(mercado.alterou());
        assertEquals(2, precos.size());
        assertEquals(itens(), protegido);
    }
}
