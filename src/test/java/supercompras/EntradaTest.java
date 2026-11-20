package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

    private static void assertRejeitaTodos(String... compradores) {
        for (String id : compradores) {
            assertRejeita(id, listaOk());
        }
    }

    @Test
    public void rejeitaCompradorComMaiusculaOuAcento() {
        assertRejeitaTodos("Ana", "ANA", "jo\u00e3o", "a\u00e7\u00e3o");
    }

    @Test
    public void rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio() {
        // "$" no fim de um regex com find aceitaria o \n final: por isso matches.
        assertRejeitaTodos("ana\n", "ana\nbob", "ana\r", "ana\r\n", "ana\u0085", "ana\u2028");
    }

    @Test
    public void rejeitaCompradorComecandoPorSimbolo() {
        assertRejeitaTodos("_ab", ".ab", "-ab");
    }

    @Test
    public void rejeitaCompradorComEspacoOuSimboloFora() {
        assertRejeitaTodos("ab cd", "a@b", "ana;drop", "a' OR '1'='1", "ana;DROP TABLE pedido;--", "ana\u0000");
    }

    @Test
    public void rejeitaCompradorComLetrasEDigitosDeOutrosAlfabetos() {
        // full-width "ana" e digitos arabe-indicos: \d aceitaria estes ultimos, [0-9] nao.
        assertRejeitaTodos("\uff41\uff4e\uff41", "\u0661\u0662\u0663", "ab\u0663", "\u0430\u0431\u0432");
    }

    @Test
    public void rejeitaCompradorGigantesco() {
        assertRejeita("a".repeat(1_000_000), listaOk());
    }

    @Test
    public void rejeitaMapaNulo() {
        assertRejeita("ana", null);
    }

    private static Map<String, Integer> listaCom(int quantidadeDeItens) {
        Map<String, Integer> itens = new LinkedHashMap<>();
        for (int i = 0; i < quantidadeDeItens; i++) {
            itens.put(String.format("LEI-%04d", i), 1);
        }
        return itens;
    }

    @Test
    public void rejeitaMapaVazio() {
        assertRejeita("ana", new HashMap<>());
    }

    @Test
    public void rejeitaListaComMaisDeVinteItens() {
        assertRejeita("ana", listaCom(21));
    }

    @Test
    public void aceitaListaComUmEComVinteItens() {
        novoSistema().receberLista("ana", listaCom(1));
        novoSistema().receberLista("ana", listaCom(20));
    }

    @Test
    public void rejeitaChaveNulaNoMapa() {
        Map<String, Integer> itens = new HashMap<>();
        itens.put(null, 1);
        assertRejeita("ana", itens);
    }

    @Test
    public void rejeitaValorNuloNoMapa() {
        Map<String, Integer> itens = new HashMap<>();
        itens.put("LEI-0001", null);
        assertRejeita("ana", itens);
    }

    private static void assertSkuRejeitado(String sku) {
        Map<String, Integer> itens = new HashMap<>();
        itens.put(sku, 1);
        assertRejeita("ana", itens);
    }

    @Test
    public void rejeitaSkuComFormatoErrado() {
        String[] invalidos = {"lei-0001", "LEI0001", "LEI-001", "LEI-00001", "LE-0001", "LEIT-0001",
            "LEI-000A", "", "LEI_0001", "LEI--0001"};
        for (String sku : invalidos) {
            assertSkuRejeitado(sku);
        }
    }

    @Test
    public void rejeitaSkuComQuebraDeLinhaOuEspacoNasBordas() {
        assertSkuRejeitado("LEI-0001\n");
        assertSkuRejeitado("\nLEI-0001");
        assertSkuRejeitado(" LEI-0001");
        assertSkuRejeitado("LEI-0001 ");
    }

    @Test
    public void rejeitaSkuComLetrasOuDigitosDeOutrosAlfabetos() {
        assertSkuRejeitado("L\u00c9I-0001");
        assertSkuRejeitado("LEI-\u0660\u0660\u0660\u0661");
        assertSkuRejeitado("\uff2c\uff25\uff29-0001");
    }

    @Test
    public void aceitaSkuNoFormatoDaRegra() {
        Map<String, Integer> itens = new HashMap<>();
        itens.put("LEI-0001", 1);
        itens.put("ZZZ-9999", 1);
        novoSistema().receberLista("ana", itens);
    }

    private static void assertQuantidadeRejeitada(int quantidade) {
        assertRejeita("ana", Map.of("LEI-0001", quantidade));
    }

    @Test
    public void rejeitaQuantidadeZeroOuNegativa() {
        assertQuantidadeRejeitada(0);
        assertQuantidadeRejeitada(-1);
        assertQuantidadeRejeitada(Integer.MIN_VALUE);
    }

    @Test
    public void rejeitaQuantidadeAcimaDeNovecentosENoventaENove() {
        assertQuantidadeRejeitada(1000);
        assertQuantidadeRejeitada(Integer.MAX_VALUE);
    }

    @Test
    public void aceitaQuantidadesNasFronteirasUmENovecentosENoventaENove() {
        novoSistema().receberLista("ana", Map.of("LEI-0001", 1));
        novoSistema().receberLista("ana", Map.of("LEI-0001", 999));
    }
}
