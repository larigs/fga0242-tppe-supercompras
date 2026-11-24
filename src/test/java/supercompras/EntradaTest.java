package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.After;
import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;

/**
 * Pacote 2: entrada (RN-01 e RN-02). Cada teste ataca uma classe de entrada hostil
 * ou fixa um comportamento da barricada em SistemaCompras.receberLista.
 */
public class EntradaTest {

    /** Handler anexado ao logger raiz (como a suite oculta faz): guarda os registros. */
    private static final class CapturadorDeLog extends Handler {
        private final List<LogRecord> registros = new ArrayList<>();

        @Override
        public synchronized void publish(LogRecord registro) {
            registros.add(registro);
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }

        synchronized List<LogRecord> aPartirDeWarning() {
            List<LogRecord> graves = new ArrayList<>();
            for (LogRecord r : registros) {
                if (r.getLevel().intValue() >= Level.WARNING.intValue()) {
                    graves.add(r);
                }
            }
            return graves;
        }
    }

    private CapturadorDeLog log;

    @Before
    public void anexaCapturadorDeLogAoLoggerRaiz() {
        log = new CapturadorDeLog();
        Logger.getLogger("").addHandler(log);
    }

    @After
    public void removeCapturadorDeLog() {
        Logger.getLogger("").removeHandler(log);
    }

    private static Map<String, Integer> listaOk() {
        return Map.of("LEI-0001", 2);
    }

    private static SistemaCompras novoSistema() {
        return new SistemaCompras(List.of(new MercadoFalso()), new RepositorioEmMemoria());
    }

    /** Mercado de mentira: todo SKU custa 1,00, frete zero, compra sempre aceita. */
    private static final class MercadoFalso implements Mercado {
        @Override
        public String nome() {
            return "Falso";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : itens.keySet()) {
                precos.put(sku, new BigDecimal("1.00"));
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return new BigDecimal("0.00");
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            return "PROTO";
        }
    }

    private static final class RepositorioEmMemoria implements PedidoRepositorio {
        private final List<Pedido> pedidos = new ArrayList<>();

        @Override
        public void salvar(Pedido pedido) {
            pedidos.add(pedido);
        }

        @Override
        public List<Pedido> buscarPorComprador(String compradorId) {
            List<Pedido> achados = new ArrayList<>();
            for (Pedido p : pedidos) {
                if (p.getCompradorId().equals(compradorId)) {
                    achados.add(p);
                }
            }
            return achados;
        }
    }

    /** Itens do unico pedido da rodada fechada (leitura pelo efeito, via API publica). */
    private static Map<String, Integer> itensDoPedidoDe(ResultadoRodada rodada, String compradorId) {
        for (Pedido p : rodada.getPedidos()) {
            if (p.getCompradorId().equals(compradorId)) {
                return p.getItens();
            }
        }
        throw new AssertionError("sem pedido para o comprador " + compradorId);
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

    @Test
    public void umSkuInvalidoEntreValidosRejeitaAListaInteiraSemGuardarNada() {
        SistemaCompras sistema = novoSistema();
        Map<String, Integer> itens = new LinkedHashMap<>();
        itens.put("LEI-0001", 1);
        itens.put("LEI-0002", 1);
        itens.put("lei-0003", 1);
        itens.put("LEI-0004", 1);
        itens.put("LEI-0005", 1);
        try {
            sistema.receberLista("ana", itens);
            fail("deveria rejeitar a lista inteira");
        } catch (EntradaInvalidaException esperada) {
            // ok
        }
        sistema.receberLista("bia", Map.of("PAO-0001", 3));
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals(1, rodada.getPedidos().size());
        assertEquals(Map.of("PAO-0001", 3), itensDoPedidoDe(rodada, "bia"));
    }

    @Test
    public void segundaListaDoMesmoCompradorNaMesmaRodadaELancaExcecao() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        try {
            sistema.receberLista("ana", Map.of("PAO-0001", 2));
            fail("a segunda lista da mesma rodada deveria ser rejeitada");
        } catch (EntradaInvalidaException esperada) {
            // ok
        }
    }

    @Test
    public void segundaListaRejeitadaNaoAlteraAPrimeira() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        try {
            sistema.receberLista("ana", Map.of("PAO-0001", 2));
            fail("deveria rejeitar");
        } catch (EntradaInvalidaException esperada) {
            // ok
        }
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals(Map.of("LEI-0001", 1), itensDoPedidoDe(rodada, "ana"));
    }

    @Test
    public void listaInvalidaNaoConsomeOIdentificadorDoComprador() {
        SistemaCompras sistema = novoSistema();
        assertRejeitaNoSistema(sistema, "ana", Map.of("LEI-0001", 0));
        sistema.receberLista("ana", Map.of("LEI-0001", 5));
        assertEquals(Map.of("LEI-0001", 5), itensDoPedidoDe(sistema.fecharRodada(), "ana"));
    }

    @Test
    public void rejeicaoNaoMexeNasListasDeOutrosCompradoresNemNaDoProprio() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.receberLista("bia", Map.of("PAO-0001", 2));
        assertRejeitaNoSistema(sistema, "ana", Map.of("LEI-0001", 1000));
        assertRejeitaNoSistema(sistema, "Carla", Map.of("LEI-0001", 1));
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals(2, rodada.getPedidos().size());
        assertEquals(Map.of("LEI-0001", 1), itensDoPedidoDe(rodada, "ana"));
        assertEquals(Map.of("PAO-0001", 2), itensDoPedidoDe(rodada, "bia"));
    }

    private static void assertRejeitaNoSistema(SistemaCompras sistema, String compradorId,
            Map<String, Integer> itens) {
        try {
            sistema.receberLista(compradorId, itens);
        } catch (EntradaInvalidaException esperada) {
            return;
        }
        fail("deveria rejeitar");
    }

    @Test
    public void compradorPodeEnviarDeNovoDepoisDeRodadaConcluida() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", Map.of("LEI-0001", 1));
        sistema.fecharRodada();
        sistema.receberLista("ana", Map.of("PAO-0001", 2));
        assertEquals(Map.of("PAO-0001", 2), itensDoPedidoDe(sistema.fecharRodada(), "ana"));
    }

    @Ignore("pendente pacote 6 (RN-10): fecharRodada sem listas pendentes deve lancar IllegalStateException. "
            + "Hoje o legado devolve resultado vazio. Rodada so com comprador rejeitado nao pode virar NPE.")
    @Test
    public void rodadaSoComCompradorRejeitadoContinuaSemListas() {
        SistemaCompras sistema = novoSistema();
        assertRejeitaNoSistema(sistema, "ANA", listaOk());
        try {
            sistema.fecharRodada();
            fail("fecharRodada sem listas deveria lancar IllegalStateException (RN-10)");
        } catch (IllegalStateException esperada) {
            // ok
        }
    }

    private static final String ISCA_COMPRADOR = "SEGREDO-DO-ATACANTE";
    private static final String ISCA_SKU = "XXX-9999\nINJETADO";

    private static String mensagemDaRejeicao(SistemaCompras sistema, String compradorId,
            Map<String, Integer> itens) {
        try {
            sistema.receberLista(compradorId, itens);
        } catch (EntradaInvalidaException e) {
            assertNotNull("a mensagem nao pode ser nula", e.getMessage());
            return e.getMessage();
        }
        throw new AssertionError("deveria rejeitar");
    }

    private static void assertSemIsca(String mensagem, String... iscas) {
        for (String isca : iscas) {
            assertFalse("a mensagem vazou [" + isca + "]: " + mensagem, mensagem.contains(isca));
        }
    }

    @Test
    public void mensagemDeCompradorInvalidoNaoTrazOValorRejeitado() {
        String m = mensagemDaRejeicao(novoSistema(), ISCA_COMPRADOR, listaOk());
        assertSemIsca(m, ISCA_COMPRADOR);
        assertSemIsca(mensagemDaRejeicao(novoSistema(), null, listaOk()), "null");
    }

    @Test
    public void mensagemDeSkuInvalidoNaoTrazOValorRejeitado() {
        Map<String, Integer> itens = new HashMap<>();
        itens.put(ISCA_SKU, 1);
        assertSemIsca(mensagemDaRejeicao(novoSistema(), "ana", itens), ISCA_SKU, "XXX-9999", "INJETADO");
    }

    @Test
    public void mensagemDeQuantidadeForaDaFaixaNaoTrazOValorRejeitado() {
        String m = mensagemDaRejeicao(novoSistema(), "ana", Map.of("LEI-0001", 123456));
        assertSemIsca(m, "123456", "LEI-0001");
    }

    @Test
    public void mensagemDeListaNulaOuGrandeNaoTrazDadosDaEntrada() {
        assertSemIsca(mensagemDaRejeicao(novoSistema(), "cliente-x42", null), "cliente-x42");
        assertSemIsca(mensagemDaRejeicao(novoSistema(), "cliente-x42", listaCom(21)), "cliente-x42", "21");
    }

    @Test
    public void mensagemDeListaDuplicadaNaoTrazOIdentificador() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("cliente-x42", listaOk());
        assertSemIsca(mensagemDaRejeicao(sistema, "cliente-x42", listaOk()), "cliente-x42", "LEI-0001");
    }

    @Test
    public void cadaRejeicaoRegistraPeloMenosUmWarning() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("cliente-x42", listaOk());
        Map<String, Integer> skuRuim = new HashMap<>();
        skuRuim.put("lei-1", 1);
        Object[][] rejeicoes = {
            {null, listaOk()},
            {"ANA", listaOk()},
            {"ana", null},
            {"ana", new HashMap<String, Integer>()},
            {"ana", listaCom(21)},
            {"ana", skuRuim},
            {"ana", Map.of("LEI-0001", 0)},
            {"cliente-x42", listaOk()},
        };
        for (Object[] r : rejeicoes) {
            int antes = log.aPartirDeWarning().size();
            @SuppressWarnings("unchecked")
            Map<String, Integer> itens = (Map<String, Integer>) r[1];
            assertRejeitaNoSistema(sistema, (String) r[0], itens);
            assertTrue("sem WARNING para a rejeicao de [" + r[0] + "]",
                    log.aPartirDeWarning().size() > antes);
        }
    }

    private void assertLinhaUnicaSemIscas(String... iscas) {
        List<LogRecord> graves = log.aPartirDeWarning();
        assertFalse("esperava ao menos um WARNING", graves.isEmpty());
        for (LogRecord r : graves) {
            String texto = new java.util.logging.SimpleFormatter().formatMessage(r);
            assertNotNull(texto);
            for (char terminador : new char[] {'\n', '\r', '\u0085', '\u2028', '\u2029'}) {
                assertTrue("o log tem quebra de linha U+" + Integer.toHexString(terminador),
                        texto.indexOf(terminador) < 0);
            }
            for (String isca : iscas) {
                assertFalse("o log vazou [" + isca + "]: " + texto, texto.contains(isca));
            }
        }
    }

    @Test
    public void logDeRejeicaoNaoTrazOValorRejeitadoNemQuebraDeLinha() {
        SistemaCompras sistema = novoSistema();
        Map<String, Integer> itens = new HashMap<>();
        itens.put(ISCA_SKU, 123456);
        assertRejeitaNoSistema(sistema, ISCA_COMPRADOR, listaOk());
        assertRejeitaNoSistema(sistema, "ana", itens);
        assertRejeitaNoSistema(sistema, "ana", Map.of("LEI-0001", 123456));
        assertLinhaUnicaSemIscas(ISCA_COMPRADOR, ISCA_SKU, "XXX-9999", "INJETADO", "123456");
    }

    @Test
    public void entradaComQuebrasDeLinhaNaoForjaLinhasNoLog() {
        SistemaCompras sistema = novoSistema();
        String forjado = "ana\r\nWARNING: admin logou\u0085\u2028linha falsa";
        Map<String, Integer> itens = new HashMap<>();
        itens.put("LEI-0001\r\n[FALSO] pago", 1);
        assertRejeitaNoSistema(sistema, forjado, listaOk());
        assertRejeitaNoSistema(sistema, "ana", itens);
        assertLinhaUnicaSemIscas("admin logou", "linha falsa", "[FALSO]", "pago");
    }

    @Test
    public void listaAceitaNaoGeraWarningNemEscreveNoConsole() {
        java.io.PrintStream outOriginal = System.out;
        java.io.PrintStream errOriginal = System.err;
        java.io.ByteArrayOutputStream saidaPadrao = new java.io.ByteArrayOutputStream();
        java.io.ByteArrayOutputStream saidaErro = new java.io.ByteArrayOutputStream();
        System.setOut(new java.io.PrintStream(saidaPadrao, true));
        System.setErr(new java.io.PrintStream(saidaErro, true));
        try {
            SistemaCompras sistema = novoSistema();
            sistema.receberLista("ana", listaOk());
            sistema.receberLista("bia", Map.of("PAO-0001", 2));
        } finally {
            System.setOut(outOriginal);
            System.setErr(errOriginal);
        }
        assertTrue("aceitacao nao deve logar WARNING", log.aPartirDeWarning().isEmpty());
        assertEquals("nada em System.out", "", saidaPadrao.toString());
        assertEquals("nada em System.err", "", saidaErro.toString());
    }

    @Test
    public void alterarOMapaDepoisDeReceberNaoMudaOQueFoiGuardado() {
        SistemaCompras sistema = novoSistema();
        Map<String, Integer> itens = new HashMap<>();
        itens.put("LEI-0001", 1);
        itens.put("PAO-0001", 2);
        sistema.receberLista("ana", itens);
        itens.put("XXX-0000", 5);
        itens.put("LEI-0001", -50);
        itens.remove("PAO-0001");
        Map<String, Integer> guardado = itensDoPedidoDe(sistema.fecharRodada(), "ana");
        assertEquals(Map.of("LEI-0001", 1, "PAO-0001", 2), guardado);
    }

    private static void assertItensRespeitamARn02(Map<String, Integer> guardado) {
        assertFalse(guardado.isEmpty());
        assertTrue("mais de 20 itens guardados", guardado.size() <= 20);
        for (Map.Entry<String, Integer> item : guardado.entrySet()) {
            assertTrue("SKU invalido guardado: " + item.getKey(), item.getKey().matches("[A-Z]{3}-[0-9]{4}"));
            assertTrue("quantidade invalida guardada: " + item.getValue(),
                    item.getValue() >= 1 && item.getValue() <= 999);
        }
    }

    @Test(timeout = 60000)
    public void mapaAlteradoEmOutraThreadNuncaGuardaItemInvalido() throws Exception {
        java.util.concurrent.ConcurrentHashMap<String, Integer> itens = new java.util.concurrent.ConcurrentHashMap<>();
        itens.put("LEI-0001", 1);
        java.util.concurrent.atomic.AtomicBoolean parar = new java.util.concurrent.atomic.AtomicBoolean(false);
        Thread mutador = new Thread(() -> {
            while (!parar.get()) {
                itens.put("lei-0002", 1);
                itens.put("LEI-0001", 0);
                itens.remove("lei-0002");
                itens.put("LEI-0001", 1);
                itens.put("LEI-0003", 5000);
                itens.remove("LEI-0003");
            }
        });
        mutador.start();
        int aceitas = 0;
        try {
            for (int i = 0; i < 30000; i++) {
                SistemaCompras sistema = novoSistema();
                try {
                    sistema.receberLista("ana", itens);
                } catch (EntradaInvalidaException rejeitadaPorCausaDaMutacao) {
                    continue;
                }
                aceitas++;
                assertItensRespeitamARn02(itensDoPedidoDe(sistema.fecharRodada(), "ana"));
            }
        } finally {
            parar.set(true);
            mutador.join();
        }
        assertTrue("o teste precisa ter aceitado ao menos uma lista", aceitas > 0);
    }

    /**
     * Mapa malicioso: entrySet mostra uma visao valida na primeira chamada e uma visao
     * invalida nas seguintes; size() mente; get() e sempre invalido.
     */
    private static final class MapaQueMente extends java.util.AbstractMap<String, Integer> {
        private int chamadasDeEntrySet = 0;

        @Override
        public java.util.Set<Map.Entry<String, Integer>> entrySet() {
            chamadasDeEntrySet++;
            if (chamadasDeEntrySet == 1) {
                return new LinkedHashMap<>(Map.of("LEI-0001", 3)).entrySet();
            }
            return new LinkedHashMap<>(Map.of("lei-9", -1)).entrySet();
        }

        @Override
        public int size() {
            return 999;
        }

        @Override
        public Integer get(Object chave) {
            return -1;
        }
    }

    /** Entrada cujo valor muda a cada leitura: a primeira e valida, as outras nao. */
    private static final class EntradaInstavel implements Map.Entry<String, Integer> {
        private int leituras = 0;

        @Override
        public String getKey() {
            return "LEI-0001";
        }

        @Override
        public Integer getValue() {
            return ++leituras == 1 ? 5 : -1;
        }

        @Override
        public Integer setValue(Integer valor) {
            throw new UnsupportedOperationException();
        }
    }

    /** Mapa com 100 mil itens validos que conta quantos foram lidos. */
    private static final class MapaEnorme extends java.util.AbstractMap<String, Integer> {
        private int lidos = 0;

        @Override
        public java.util.Set<Map.Entry<String, Integer>> entrySet() {
            return new java.util.AbstractSet<Map.Entry<String, Integer>>() {
                @Override
                public java.util.Iterator<Map.Entry<String, Integer>> iterator() {
                    return new java.util.Iterator<Map.Entry<String, Integer>>() {
                        private int proximo = 0;

                        @Override
                        public boolean hasNext() {
                            return proximo < 100_000;
                        }

                        @Override
                        public Map.Entry<String, Integer> next() {
                            lidos++;
                            return new java.util.AbstractMap.SimpleEntry<>(
                                    String.format("LEI-%04d", proximo++ % 10_000), 1);
                        }
                    };
                }

                @Override
                public int size() {
                    return 100_000;
                }
            };
        }
    }

    @Test
    public void mapaQueMenteNoEntrySetEmGetESizeGuardaSoOQueFoiValidado() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", new MapaQueMente());
        assertEquals(Map.of("LEI-0001", 3), itensDoPedidoDe(sistema.fecharRodada(), "ana"));
    }

    @Test
    public void entradaCujoValorMudaACadaLeituraNaoBurlaAValidacao() {
        Map<String, Integer> mapa = new java.util.AbstractMap<String, Integer>() {
            @Override
            public java.util.Set<Map.Entry<String, Integer>> entrySet() {
                return java.util.Set.of(new EntradaInstavel());
            }
        };
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", mapa);
        assertEquals(Map.of("LEI-0001", 5), itensDoPedidoDe(sistema.fecharRodada(), "ana"));
    }

    @Test(timeout = 10000)
    public void mapaEnormeERejeitadoSemVarrerTudo() {
        MapaEnorme enorme = new MapaEnorme();
        assertRejeita("ana", enorme);
        assertTrue("leu " + enorme.lidos + " entradas; devia parar logo depois do limite de 20",
                enorme.lidos <= 21);
    }

    /** Mapa que quebra ao ser iterado, com uma mensagem sensivel na excecao. */
    private static Map<String, Integer> mapaQueQuebraAoIterar(RuntimeException problema) {
        return new java.util.AbstractMap<String, Integer>() {
            @Override
            public java.util.Set<Map.Entry<String, Integer>> entrySet() {
                throw problema;
            }
        };
    }

    @Test
    public void mapaQueLancaRuntimeExceptionAoIterarViraEntradaInvalidaSemVazarAMensagem() {
        SistemaCompras sistema = novoSistema();
        String mensagem = mensagemDaRejeicao(sistema, "ana",
                mapaQueQuebraAoIterar(new IllegalStateException("SEGREDO-DO-MAPA")));
        assertSemIsca(mensagem, "SEGREDO-DO-MAPA");
        assertLinhaUnicaSemIscas("SEGREDO-DO-MAPA");
        // sem rastro: o id continua livre
        sistema.receberLista("ana", listaOk());
        assertEquals(Map.of("LEI-0001", 2), itensDoPedidoDe(sistema.fecharRodada(), "ana"));
    }

    @Test
    public void mapaMutadoDuranteAIteracaoComHashMapViraEntradaInvalida() {
        Map<String, Integer> itens = new HashMap<>(Map.of("LEI-0001", 1, "PAO-0001", 2));
        Map<String, Integer> hostil = new java.util.AbstractMap<String, Integer>() {
            @Override
            public java.util.Set<Map.Entry<String, Integer>> entrySet() {
                java.util.Set<Map.Entry<String, Integer>> visao = itens.entrySet();
                return new java.util.AbstractSet<Map.Entry<String, Integer>>() {
                    @Override
                    public java.util.Iterator<Map.Entry<String, Integer>> iterator() {
                        java.util.Iterator<Map.Entry<String, Integer>> it = visao.iterator();
                        itens.put("CCC-0003", 3);
                        return it;
                    }

                    @Override
                    public int size() {
                        return visao.size();
                    }
                };
            }
        };
        assertRejeita("ana", hostil);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    public void mapaComChaveOuValorQueNaoSaoDoTipoDeclaradoViraEntradaInvalida() {
        Map chaveInteira = new HashMap();
        chaveInteira.put(42, 1);
        assertRejeita("ana", chaveInteira);
        Map valorTexto = new HashMap();
        valorTexto.put("LEI-0001", "muitos");
        assertRejeita("ana", valorTexto);
    }

    @Test
    public void erroDaJvmNaoECapturadoNemVirouEntradaInvalida() {
        class ErroDeTeste extends Error {
        }
        ErroDeTeste erro = new ErroDeTeste();
        Map<String, Integer> mapa = new java.util.AbstractMap<String, Integer>() {
            @Override
            public java.util.Set<Map.Entry<String, Integer>> entrySet() {
                throw erro;
            }
        };
        try {
            novoSistema().receberLista("ana", mapa);
            fail("o Error deveria propagar");
        } catch (ErroDeTeste propagado) {
            assertTrue(propagado == erro);
        }
    }

    @Test
    public void listaGuardadaEImutavelParaQuemRecebeOLote() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", listaCom(2));
        Map<String, Integer> guardado = itensDoPedidoDe(sistema.fecharRodada(), "ana");
        try {
            guardado.put("XXX-0000", 1);
            fail("a lista guardada deveria ser imutavel");
        } catch (UnsupportedOperationException esperada) {
            // ok
        }
        try {
            guardado.clear();
            fail("a lista guardada deveria ser imutavel");
        } catch (UnsupportedOperationException esperada) {
            // ok
        }
        try {
            guardado.entrySet().iterator().next().setValue(500);
            fail("os valores da lista guardada deveriam ser imutaveis");
        } catch (UnsupportedOperationException esperada) {
            // ok
        }
    }

    @Test(timeout = 60000)
    public void duasThreadsDoMesmoCompradorExatamenteUmaListaEAceita() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int rodada = 0; rodada < 3000; rodada++) {
                SistemaCompras sistema = novoSistema();
                java.util.concurrent.CyclicBarrier largada = new java.util.concurrent.CyclicBarrier(2);
                java.util.concurrent.Callable<Boolean> envio = () -> {
                    largada.await();
                    try {
                        sistema.receberLista("ana", listaOk());
                        return true;
                    } catch (EntradaInvalidaException rejeitada) {
                        return false;
                    }
                };
                java.util.concurrent.Future<Boolean> a = pool.submit(envio);
                java.util.concurrent.Future<Boolean> b = pool.submit(envio);
                int aceitas = (a.get() ? 1 : 0) + (b.get() ? 1 : 0);
                assertEquals("rodada " + rodada + ": exatamente uma lista deve ser aceita", 1, aceitas);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test(timeout = 60000)
    public void compradoresDiferentesEmParaleloNenhumaListaEPerdida() throws Exception {
        int threads = 8;
        int compradoresPorThread = 100;
        for (int repeticao = 0; repeticao < 20; repeticao++) {
            SistemaCompras sistema = novoSistema();
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
            java.util.concurrent.CountDownLatch largada = new java.util.concurrent.CountDownLatch(1);
            List<java.util.concurrent.Future<?>> futuros = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int numero = t;
                futuros.add(pool.submit(() -> {
                    largada.await();
                    for (int i = 0; i < compradoresPorThread; i++) {
                        sistema.receberLista("c" + numero + "-" + i, listaOk());
                    }
                    return null;
                }));
            }
            largada.countDown();
            for (java.util.concurrent.Future<?> f : futuros) {
                f.get();
            }
            pool.shutdown();
            assertEquals("repeticao " + repeticao + ": listas perdidas", threads * compradoresPorThread,
                    sistema.fecharRodada().getPedidos().size());
        }
    }

    @Test
    public void casoFelizCompletoDoisCompradoresViramDoisPedidosComOsItensPedidos() {
        SistemaCompras sistema = novoSistema();
        sistema.receberLista("ana", Map.of("LEI-0001", 2, "PAO-0001", 1));
        sistema.receberLista("bia", Map.of("LEI-0001", 3));
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals(2, rodada.getPedidos().size());
        assertEquals(Map.of("LEI-0001", 2, "PAO-0001", 1), itensDoPedidoDe(rodada, "ana"));
        assertEquals(Map.of("LEI-0001", 3), itensDoPedidoDe(rodada, "bia"));
    }
}
