package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 2: entrada (RN-01 e RN-02). Cada teste ataca uma classe de entrada hostil
 * ou fixa um comportamento da barricada em SistemaCompras.receberLista.
 */
public class EntradaTest {

    private static Map<String, Integer> listaOk() {
        return Map.of("LEI-0001", 2);
    }

    private static SistemaCompras novoSistema() {
        return new SistemaCompras(Collections.emptyList(), null);
    }

    @Test
    public void aceitaCompradorComTresCaracteres() {
        novoSistema().receberLista("ana", listaOk());
    }

    /** Afirma que a entrada e rejeitada com EntradaInvalidaException. */
    private static void assertRejeita(String compradorId, Map<String, Integer> itens) {
        try {
            novoSistema().receberLista(compradorId, itens);
        } catch (EntradaInvalidaException esperada) {
            return;
        }
        fail("deveria rejeitar comprador [" + compradorId + "]");
    }

    @Test
    public void rejeitaCompradorNulo() {
        assertRejeita(null, listaOk());
    }

    @Test
    public void rejeitaCompradorVazioOuSoEspacos() {
        assertRejeita("", listaOk());
        assertRejeita("   ", listaOk());
    }

    @Test
    public void rejeitaCompradorCurtoDemais() {
        assertRejeita("ab", listaOk());
    }

    @Test
    public void rejeitaCompradorLongoDemais() {
        assertRejeita("a".repeat(31), listaOk());
    }

    @Test
    public void aceitaCompradoresNasFronteirasEComCaracteresPermitidos() {
        String[] validos = {"abc", "a".repeat(30), "1ab", "a_b", "a.b", "a-b", "a1_.-z"};
        for (String id : validos) {
            novoSistema().receberLista(id, listaOk());
        }
    }
}
