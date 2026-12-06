package supercompras;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Pacote 6: compra com fail-over (RN-08) e encerramento da rodada com falhas de
 * persistencia (RN-10). Os dubles ficam aqui dentro para que o pacote nao dependa
 * dos dubles de outros pacotes.
 */
public class CompraERodadaTest {

    /** O que o mercado faz quando recebe o pedido de compra. */
    private interface AoComprar {
        String comprar() throws MercadoIndisponivelException;
    }

    private static AoComprar aceita(String protocolo) {
        return () -> protocolo;
    }

    private static AoComprar indisponivel() {
        return () -> {
            throw new MercadoIndisponivelException("fora do ar");
        };
    }

    private static AoComprar quebra() {
        return () -> {
            throw new IllegalStateException("bug do mercado");
        };
    }

    /**
     * Mercado configuravel: o mesmo preco unitario para todo SKU do lote, frete fixo
     * e um comportamento na compra. Registra o que recebeu para o teste conferir.
     */
    private static final class MercadoDeTeste implements Mercado {
        private final String nome;
        private final BigDecimal preco;
        private final BigDecimal frete;
        AoComprar aoComprar;
        boolean foraDoArNaCotacao;
        Error erroNaCotacao;
        boolean alteraPrecosDepoisDeCotar;
        Runnable duranteACompra;
        final Map<String, BigDecimal> precosExtras = new HashMap<>();

        int cotacoes;
        int compras;
        Map<String, Integer> loteRecebido;
        Map<String, BigDecimal> precosRecebidos;
        private Map<String, BigDecimal> precosDevolvidos;

        MercadoDeTeste(String nome, String preco, AoComprar aoComprar) {
            this.nome = nome;
            this.preco = new BigDecimal(preco);
            this.frete = new BigDecimal("0.00");
            this.aoComprar = aoComprar;
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens)
                throws MercadoIndisponivelException {
            cotacoes++;
            if (erroNaCotacao != null) {
                throw erroNaCotacao;
            }
            if (foraDoArNaCotacao) {
                throw new MercadoIndisponivelException("fora do ar na cotacao");
            }
            Map<String, BigDecimal> precos = new HashMap<>(precosExtras);
            for (String sku : itens.keySet()) {
                precos.put(sku, preco);
            }
            precosDevolvidos = precos;
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            if (alteraPrecosDepoisDeCotar) {
                // mercado hostil: mexe no mapa que ja devolveu na cotacao
                precosDevolvidos.replaceAll((sku, p) -> new BigDecimal("0.01"));
            }
            return frete;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios)
                throws MercadoIndisponivelException {
            compras++;
            loteRecebido = itens;
            precosRecebidos = precosUnitarios;
            if (duranteACompra != null) {
                duranteACompra.run();
            }
            return aoComprar.comprar();
        }
    }

    /** Repositorio em memoria que registra a ordem das tentativas e falha sob encomenda. */
    private static final class RepositorioDeTeste implements PedidoRepositorio {
        final List<String> tentativas = new ArrayList<>();
        final List<Pedido> salvos = new ArrayList<>();
        final Map<String, RuntimeException> falhas = new HashMap<>();

        @Override
        public void salvar(Pedido pedido) {
            tentativas.add(pedido.getCompradorId());
            RuntimeException falha = falhas.get(pedido.getCompradorId());
            if (falha != null) {
                throw falha;
            }
            salvos.add(pedido);
        }

        @Override
        public List<Pedido> buscarPorComprador(String compradorId) {
            List<Pedido> achados = new ArrayList<>();
            for (Pedido p : salvos) {
                if (p.getCompradorId().equals(compradorId)) {
                    achados.add(p);
                }
            }
            return achados;
        }
    }

    /** Captura os registros de log que chegam ao logger raiz (como a suite oculta faz). */
    private static final class CapturadorDeLog extends Handler {
        final List<LogRecord> registros = new ArrayList<>();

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
    }

    private final RepositorioDeTeste repo = new RepositorioDeTeste();
    private final CapturadorDeLog log = new CapturadorDeLog();

    @Before
    public void anexaCapturadorDeLog() {
        Logger.getLogger("").addHandler(log);
    }

    @After
    public void removeCapturadorDeLog() {
        Logger.getLogger("").removeHandler(log);
    }

    private SistemaCompras sistemaCom(Mercado... mercados) {
        return new SistemaCompras(List.of(mercados), repo);
    }

    /**
     * Tres compradores, enviados fora de ordem alfabetica. Lote: LEI-0001 x3 e
     * PAO-0001 x4 (7 unidades), entao o total do mercado e 7 x preco + frete.
     */
    private static void receberListas(SistemaCompras sistema) {
        sistema.receberLista("caio", Map.of("PAO-0001", 1));
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        sistema.receberLista("bia", Map.of("LEI-0001", 1, "PAO-0001", 3));
    }

    // ---------------------------------------------------------------- RN-10: rodada

    @Test
    public void fecharRodadaSemNenhumaListaLancaIllegalStateException() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        SistemaCompras sistema = sistemaCom(barato);

        assertThrows(IllegalStateException.class, sistema::fecharRodada);
        assertEquals("sem listas nenhum mercado e consultado", 0, barato.cotacoes);
    }

    @Test
    public void fecharRodadaLogoDepoisDeUmaRodadaBemSucedidaLancaIllegalStateException() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        SistemaCompras sistema = sistemaCom(barato);
        receberListas(sistema);
        sistema.fecharRodada();

        assertThrows(IllegalStateException.class, sistema::fecharRodada);
        assertEquals("as listas foram consumidas: nao ha segunda compra", 1, barato.compras);
    }

    // ---------------------------------------------------------------- RN-08: fail-over

    private static BigDecimal somaDosTotais(ResultadoRodada rodada) {
        BigDecimal soma = new BigDecimal("0.00");
        for (Pedido p : rodada.getPedidos()) {
            soma = soma.add(p.getTotal());
        }
        return soma;
    }

    @Test
    public void maisBaratoIndisponivelCompraNoSeguinteENuncaChamaOTerceiro() {
        MercadoDeTeste caro = new MercadoDeTeste("Caro", "3.00", aceita("P-CARO"));
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", indisponivel());
        MercadoDeTeste medio = new MercadoDeTeste("Medio", "2.00", aceita("P-MEDIO"));
        SistemaCompras sistema = sistemaCom(caro, barato, medio); // a ordem informada nao importa
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Medio", rodada.getMercadoVencedor());
        assertEquals("P-MEDIO", rodada.getProtocolo());
        assertEquals("total de quem vendeu, nao do mais barato", new BigDecimal("14.00"), rodada.getTotalLote());
        assertEquals(1, barato.compras);
        assertEquals(1, medio.compras);
        assertEquals("depois da primeira compra aceita ninguem mais e chamado", 0, caro.compras);
        for (Pedido p : rodada.getPedidos()) {
            assertEquals("Medio", p.getMercado());
            assertEquals("P-MEDIO", p.getProtocolo());
            assertEquals("P-MEDIO-" + p.getCompradorId(), p.getId());
        }
        assertEquals(rodada.getTotalLote(), somaDosTotais(rodada));
    }

    @Test
    public void runtimeExceptionProtocoloNuloOuEmBrancoTambemSaoFalhaDeCompra() {
        // mesmo total: a ordem de tentativa e a do nome (RN-06)
        MercadoDeTeste quebrado = new MercadoDeTeste("A-quebrado", "1.00", quebra());
        MercadoDeTeste nulo = new MercadoDeTeste("B-nulo", "1.00", aceita(null));
        MercadoDeTeste branco = new MercadoDeTeste("C-branco", "1.00", aceita(" \t "));
        MercadoDeTeste bom = new MercadoDeTeste("D-bom", "1.00", aceita("P-BOM"));
        SistemaCompras sistema = sistemaCom(bom, branco, nulo, quebrado);
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("D-bom", rodada.getMercadoVencedor());
        assertEquals("P-BOM", rodada.getProtocolo());
        assertEquals(1, quebrado.compras);
        assertEquals(1, nulo.compras);
        assertEquals(1, branco.compras);
        assertEquals(1, bom.compras);
    }

    @Test
    public void primeiraCompraAceitaEncerraENuncaCompraDeDoisMercados() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-BARATO"));
        MercadoDeTeste medio = new MercadoDeTeste("Medio", "2.00", aceita("P-MEDIO"));
        SistemaCompras sistema = sistemaCom(medio, barato);
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Barato", rodada.getMercadoVencedor());
        assertEquals(1, barato.compras);
        assertEquals(0, medio.compras);
    }

    @Test
    public void semNenhumaCotacaoValidaLancaSemCotacaoValidaEAsListasContinuamPendentes() {
        MercadoDeTeste foraDoAr = new MercadoDeTeste("ForaDoAr", "1.00", aceita("P-1"));
        foraDoAr.foraDoArNaCotacao = true;
        SistemaCompras sistema = sistemaCom(foraDoAr);
        receberListas(sistema);

        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
        assertEquals("sem cotacao valida nao se tenta comprar", 0, foraDoAr.compras);

        // o mercado volta: as mesmas listas ainda estao la e a rodada fecha
        foraDoAr.foraDoArNaCotacao = false;
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals(3, rodada.getPedidos().size());
    }

    @Test
    public void semNenhumMercadoLancaSemCotacaoValida() {
        SistemaCompras sistema = sistemaCom();
        receberListas(sistema);

        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
    }

    @Test
    public void nenhumaCompraAceitaLancaCompraNaoRealizadaEAsListasContinuamPendentes() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", indisponivel());
        MercadoDeTeste medio = new MercadoDeTeste("Medio", "2.00", quebra());
        SistemaCompras sistema = sistemaCom(barato, medio);
        receberListas(sistema);

        assertThrows(CompraNaoRealizadaException.class, sistema::fecharRodada);
        assertEquals("nada e gravado sem compra", 0, repo.tentativas.size());

        // nova tentativa com as mesmas listas: agora o barato aceita
        barato.aoComprar = aceita("P-2");
        ResultadoRodada rodada = sistema.fecharRodada();
        assertEquals("Barato", rodada.getMercadoVencedor());
        assertEquals(3, rodada.getPedidos().size());
        assertEquals("uma tentativa por rodada", 2, barato.compras);
    }

    @Test
    public void mesmoMercadoInformadoDuasVezesECotadoETentadoUmaVezSo() {
        MercadoDeTeste falho = new MercadoDeTeste("Falho", "1.00", indisponivel());
        MercadoDeTeste bom = new MercadoDeTeste("Bom", "2.00", aceita("P-BOM"));
        SistemaCompras sistema = sistemaCom(falho, falho, bom);
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Bom", rodada.getMercadoVencedor());
        assertEquals("nunca tente o mesmo mercado duas vezes", 1, falho.compras);
        assertEquals(1, falho.cotacoes);
    }

    @Test
    public void errorLancadoNaCompraPropagaSemTentarOutroMercado() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", () -> {
            throw new InternalError("simula problema da JVM");
        });
        MercadoDeTeste medio = new MercadoDeTeste("Medio", "2.00", aceita("P-MEDIO"));
        SistemaCompras sistema = sistemaCom(barato, medio);
        receberListas(sistema);

        assertThrows(InternalError.class, sistema::fecharRodada);
        assertEquals("Error nao e 'mercado ruim': nao ha fail-over", 0, medio.compras);
    }

    @Test
    public void errorLancadoNaCotacaoPropaga() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        barato.erroNaCotacao = new InternalError("simula problema da JVM");
        SistemaCompras sistema = sistemaCom(barato);
        receberListas(sistema);

        assertThrows(InternalError.class, sistema::fecharRodada);
    }

    @Test
    public void compraRecebeLoteEPrecosImutaveisSoComOsSkusDoLote() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        barato.precosExtras.put("ZZZ-9999", new BigDecimal("5.00")); // chave extra e ignorada
        SistemaCompras sistema = sistemaCom(barato);
        receberListas(sistema);

        sistema.fecharRodada();

        assertEquals(Map.of("LEI-0001", 3, "PAO-0001", 4), barato.loteRecebido);
        assertEquals(Map.of("LEI-0001", new BigDecimal("1.00"), "PAO-0001", new BigDecimal("1.00")),
                barato.precosRecebidos);
        assertThrows(UnsupportedOperationException.class, () -> barato.loteRecebido.put("LEI-0001", 999));
        assertThrows(UnsupportedOperationException.class,
                () -> barato.precosRecebidos.put("LEI-0001", new BigDecimal("0.01")));
    }

    @Test
    public void precoAlteradoPeloMercadoDepoisDaCotacaoNaoTemEfeito() {
        MercadoDeTeste hostil = new MercadoDeTeste("Hostil", "1.00", aceita("P-1"));
        hostil.alteraPrecosDepoisDeCotar = true; // troca tudo para 0,01 durante o frete()
        SistemaCompras sistema = sistemaCom(hostil);
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("vale o preco do instante da cotacao", new BigDecimal("1.00"),
                hostil.precosRecebidos.get("LEI-0001"));
        assertEquals(new BigDecimal("7.00"), rodada.getTotalLote());
    }

    // ---------------------------------------------------------------- RN-10: persistencia

    @Test
    public void pedidosSaoSalvosUmAUmEmOrdemCrescenteDeComprador() {
        SistemaCompras sistema = sistemaCom(new MercadoDeTeste("Barato", "1.00", aceita("P-1")));
        receberListas(sistema); // chegam caio, ana, bia

        sistema.fecharRodada();

        assertEquals(List.of("ana", "bia", "caio"), repo.tentativas);
    }

    @Test
    public void falhaAoSalvarUmPedidoNaoImpedeOsDemaisEViraPersistenciaExceptionComContexto() {
        RuntimeException primeira = new PersistenciaException("banco caiu", new java.sql.SQLException("simulada"));
        RuntimeException segunda = new IllegalStateException("outra falha");
        repo.falhas.put("ana", primeira);
        repo.falhas.put("caio", segunda);
        String nomeHostil = "Mercado \"Barato\"; DROP TABLE pedido;--";
        SistemaCompras sistema = sistemaCom(new MercadoDeTeste(nomeHostil, "1.00", aceita("PROTO-77")));
        receberListas(sistema);

        PersistenciaException e = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertEquals("todos sao tentados, em ordem", List.of("ana", "bia", "caio"), repo.tentativas);
        assertEquals(1, repo.salvos.size());
        assertEquals("bia", repo.salvos.get(0).getCompradorId());
        assertTrue("mensagem traz o protocolo", e.getMessage().contains("PROTO-77"));
        assertTrue("mensagem traz o nome do mercado, literal", e.getMessage().contains(nomeHostil));
        assertSame("causa e a primeira falha original", primeira, e.getCause());
        assertArrayEquals("as demais ficam suprimidas", new Throwable[] {segunda}, e.getSuppressed());
    }

    @Test
    public void falhaDePersistenciaEncerraARodadaSemPermitirSegundaCompra() {
        repo.falhas.put("bia", new PersistenciaException("banco caiu", new java.sql.SQLException("simulada")));
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        SistemaCompras sistema = sistemaCom(barato);
        receberListas(sistema);

        assertThrows(PersistenciaException.class, sistema::fecharRodada);

        // a compra foi confirmada: as listas foram consumidas e nao ha como comprar de novo
        assertThrows(IllegalStateException.class, sistema::fecharRodada);
        assertEquals(1, barato.compras);
    }

    // ---------------------------------------------------------------- ciclo da rodada

    private static List<String> compradores(ResultadoRodada rodada) {
        List<String> ids = new ArrayList<>();
        for (Pedido p : rodada.getPedidos()) {
            ids.add(p.getCompradorId());
        }
        return ids;
    }

    @Test
    public void listaRecebidaDuranteACompraFicaParaAProximaRodada() {
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-1"));
        SistemaCompras sistema = sistemaCom(barato);
        sistema.receberLista("ana", Map.of("LEI-0001", 2));
        // enquanto o mercado processa a compra, chega a lista da bia
        barato.duranteACompra = () -> sistema.receberLista("bia", Map.of("PAO-0001", 1));

        ResultadoRodada primeira = sistema.fecharRodada();

        assertEquals(List.of("ana"), compradores(primeira));
        assertEquals(Map.of("LEI-0001", 2), barato.loteRecebido);

        barato.duranteACompra = null;
        ResultadoRodada segunda = sistema.fecharRodada();
        assertEquals("a lista da bia nao se perdeu", List.of("bia"), compradores(segunda));
    }

    // ---------------------------------------------------------------- log seguro (RN-11)

    private void assertLogEmUmaLinhaSo(Level nivelMinimo, int minimoDeRegistros) {
        int registros = 0;
        for (LogRecord r : log.registros) {
            if (r.getLevel().intValue() >= nivelMinimo.intValue()) {
                registros++;
                String mensagem = r.getMessage();
                assertFalse("log injection: " + mensagem, mensagem.contains("\n") || mensagem.contains("\r"));
            }
        }
        assertTrue("esperava pelo menos " + minimoDeRegistros + " registros de " + nivelMinimo,
                registros >= minimoDeRegistros);
    }

    @Test
    public void falhaDeMercadoVaiParaOLogEmUmaLinhaENadaVaiParaOConsole() {
        MercadoDeTeste foraNaCotacao = new MercadoDeTeste("Hostil\nINFO: forjado", "1.00", aceita("P-X"));
        foraNaCotacao.foraDoArNaCotacao = true;
        MercadoDeTeste recusaACompra = new MercadoDeTeste("Recusa\r\nSEVERE: forjado", "1.00", indisponivel());
        MercadoDeTeste bom = new MercadoDeTeste("Bom", "2.00", aceita("P-BOM"));
        SistemaCompras sistema = sistemaCom(foraNaCotacao, recusaACompra, bom);
        receberListas(sistema);

        PrintStream out = System.out;
        PrintStream err = System.err;
        ByteArrayOutputStream console = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(console));
            System.setErr(new PrintStream(console));
            sistema.fecharRodada();
        } finally {
            System.setOut(out);
            System.setErr(err);
        }

        assertEquals("System.out e System.err nao sao logging", "", console.toString());
        assertLogEmUmaLinhaSo(Level.WARNING, 2); // um da cotacao e um da compra
    }

    @Test
    public void falhaDePersistenciaVaiParaOLogEmUmaLinhaMasAExcecaoGuardaONomeLiteral() {
        repo.falhas.put("ana", new PersistenciaException("banco caiu", new java.sql.SQLException("simulada")));
        String nomeHostil = "Mercado\nSEVERE: forjado";
        SistemaCompras sistema = sistemaCom(new MercadoDeTeste(nomeHostil, "1.00", aceita("P-1")));
        receberListas(sistema);

        PersistenciaException e = assertThrows(PersistenciaException.class, sistema::fecharRodada);

        assertTrue("a excecao e para reconciliar: nome literal", e.getMessage().contains(nomeHostil));
        assertLogEmUmaLinhaSo(Level.SEVERE, 1);
    }

    // ---------------------------------------------------------------- construcao

    @Test
    public void alterarAListaDeMercadosDepoisDeCriarOSistemaNaoMudaAsCotacoes() {
        MercadoDeTeste caro = new MercadoDeTeste("Caro", "3.00", aceita("P-CARO"));
        MercadoDeTeste barato = new MercadoDeTeste("Barato", "1.00", aceita("P-BARATO"));
        List<Mercado> mercados = new ArrayList<>(List.of(caro));
        SistemaCompras sistema = new SistemaCompras(mercados, repo);
        mercados.add(barato); // quem criou o sistema tenta trocar os mercados depois
        receberListas(sistema);

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Caro", rodada.getMercadoVencedor());
        assertEquals(0, barato.cotacoes);
    }

    @Test
    public void sistemaSemListaDeMercadosOuSemRepositorioFalhaNaCriacao() {
        assertThrows(NullPointerException.class, () -> new SistemaCompras(null, repo));
        assertThrows(NullPointerException.class, () -> new SistemaCompras(List.of(), null));
    }
}
