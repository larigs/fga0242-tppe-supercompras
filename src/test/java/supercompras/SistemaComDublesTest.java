package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 1: usa os dublês de mercado compartilhados contra o sistema inteiro, para
 * mostrar como cada um serve de ferramenta de teste para os outros pacotes.
 */
public class SistemaComDublesTest {

    private static SistemaCompras sistemaCom(Mercado... mercados) {
        SistemaCompras s = new SistemaCompras(List.of(mercados), new RepositorioEmMemoria());
        s.receberLista("ana", Map.of("ARR-0001", 2));
        return s;
    }

    @Test
    public void mercadoForaDoArNaoImpedeQueOutroVenda() {
        MercadoForaDoAr fora = new MercadoForaDoAr("Fora do ar");
        MercadoFalso bom = new MercadoFalso("Mercado Bom", "2.00", "1.00");

        ResultadoRodada r = sistemaCom(fora, bom).fecharRodada();

        assertEquals("Mercado Bom", r.getMercadoVencedor());
        assertEquals(1, bom.compras());
    }

    @Test
    public void todosForaDoArNaoCompramNada() {
        MercadoForaDoAr a = new MercadoForaDoAr("A");
        MercadoForaDoAr b = new MercadoForaDoAr("B");

        try {
            sistemaCom(a, b).fecharRodada();
            fail("sem cotacao valida deveria falhar");
        } catch (SemCotacaoValidaException esperado) {
            assertTrue(a.chamadas() > 0 && b.chamadas() > 0);
        }
    }

    @Test
    public void mercadoLentoAindaVendeQuandoEOUnico() {
        MercadoFalso base = new MercadoFalso("Mercado Lento", "2.00", "1.00");

        ResultadoRodada r = sistemaCom(new MercadoLento(base, 30)).fecharRodada();

        assertEquals("Mercado Lento", r.getMercadoVencedor());
        assertEquals(1, base.compras());
    }

    @Test
    public void mercadoRecebeOMapaProtegidoENaoMudaOQueFoiPedido() {
        MercadoQueAlteraOMapa mexe = new MercadoQueAlteraOMapa("Mexe no mapa");

        ResultadoRodada r = sistemaCom(mexe).fecharRodada();

        // o sistema entrega ao mercado um mapa que recusa escrita
        assertFalse(mexe.alterou());
        assertEquals(Map.of("ARR-0001", 2), r.getPedidos().get(0).getItens());
    }
}
