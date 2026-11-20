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
}
