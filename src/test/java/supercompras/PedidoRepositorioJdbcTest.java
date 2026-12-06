package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static supercompras.PedidoDeTeste.assertMesmoPedido;
import static supercompras.PedidoDeTeste.umPedido;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Pacote 7: banco (RN-11 e RN-12). Testa o PedidoRepositorioJdbc contra um H2 em
 * memória de verdade; a {@link ConexaoEspia} vigia recursos e injeta falhas.
 */
public class PedidoRepositorioJdbcTest {

    /** Conexão real, usada pelo teste para conferir o banco por fora do repositório. */
    private Connection banco;
    private ConexaoEspia espia;
    private PedidoRepositorioJdbc repositorio;

    @Before
    public void abreBancoNovoEmMemoria() throws SQLException {
        // nome único: cada teste tem o seu banco, que some quando a conexão fecha
        banco = DriverManager.getConnection("jdbc:h2:mem:repo-" + UUID.randomUUID());
        espia = ConexaoEspia.sobre(banco);
        repositorio = new PedidoRepositorioJdbc(espia.conexao());
    }

    @After
    public void fechaBanco() throws SQLException {
        banco.close();
    }

    // ---------------------------------------------------------------- caracterização

    @Test
    public void salvarEBuscarDevolveOMesmoPedidoCampoACampo() {
        Pedido pedido = umPedido().doComprador("ana")
                .comItem("LEI-0001", 2, "5.00").comItem("ARR-0002", 1, "21.90")
                .comFrete("3.10").criar();

        repositorio.salvar(pedido);
        List<Pedido> achados = repositorio.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        assertMesmoPedido(pedido, achados.get(0));
    }

    @Test
    public void compradorSemPedidosDevolveListaVazia() {
        repositorio.salvar(umPedido().doComprador("ana").criar());

        assertTrue(repositorio.buscarPorComprador("bia").isEmpty());
    }

    @Test
    public void buscaSoDevolvePedidosDoProprioComprador() {
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P1").criar());
        repositorio.salvar(umPedido().doComprador("bia").comProtocolo("P1").criar());
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P2").criar());

        List<Pedido> daAna = repositorio.buscarPorComprador("ana");

        assertEquals(2, daAna.size());
        for (Pedido p : daAna) {
            assertEquals("ana", p.getCompradorId());
        }
    }

    @Test
    public void construtorCriaOEsquemaENaoFalhaSeEleJaExistir() {
        repositorio.salvar(umPedido().doComprador("ana").criar());

        PedidoRepositorioJdbc segundo = new PedidoRepositorioJdbc(espia.conexao());

        assertEquals("o segundo construtor não pode apagar nem recriar as tabelas",
                1, segundo.buscarPorComprador("ana").size());
    }

    @Test
    public void repositorioNuncaFechaAConexaoQueNaoEDele() throws SQLException {
        repositorio.salvar(umPedido().criar());
        repositorio.buscarPorComprador("ana");

        assertFalse(espia.tentaramFecharAConexao());
        assertFalse(banco.isClosed());
    }

    // ---------------------------------------------------------------- RN-12: recursos

    @Test
    public void construtorFechaTodoStatementQueAbre() {
        assertTrue("o construtor deveria usar o banco", espia.recursosCriados() > 0);
        assertEquals(List.of(), espia.recursosAbertos());
    }

    @Test
    public void salvarFechaTodoStatementQueAbre() {
        repositorio.salvar(umPedido().comItem("LEI-0001", 1, "1.00").comItem("ARR-0002", 1, "2.00").criar());

        assertEquals(List.of(), espia.recursosAbertos());
    }

    @Test
    public void buscarFechaTodoStatementEResultSetQueAbre() {
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P1").criar());
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P2").criar());

        repositorio.buscarPorComprador("ana");

        assertEquals(List.of(), espia.recursosAbertos());
    }

    // ---------------------------------------------------------------- RN-11: dados literais e injeção

    @Test
    public void mercadoComAspasPontoEVirgulaESqlVoltaIdentico() throws SQLException {
        String mercadoHostil = "Mercado d'Ana\"; DROP TABLE pedido; --";
        Pedido pedido = umPedido().doMercado(mercadoHostil).criar();

        repositorio.salvar(pedido);
        List<Pedido> achados = repositorio.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        assertMesmoPedido(pedido, achados.get(0));
        assertEquals("a tabela tem que continuar lá", 1, contarLinhas("pedido"));
    }

    @Test
    public void protocoloComAspasEComentarioSqlVoltaIdentico() {
        String protocoloHostil = "X'); DELETE FROM pedido_item; /*";
        Pedido pedido = umPedido().comProtocolo(protocoloHostil).criar();

        repositorio.salvar(pedido);
        List<Pedido> achados = repositorio.buscarPorComprador("ana");

        assertEquals(1, achados.size());
        assertMesmoPedido(pedido, achados.get(0));
    }

    @Test
    public void textoComUnicodeEControleVoltaIdentico() {
        Pedido pedido = umPedido().doMercado("Pão & Açúcar é 🛒\ttab").comProtocolo("Ω-١٢٣").criar();

        repositorio.salvar(pedido);

        assertMesmoPedido(pedido, repositorio.buscarPorComprador("ana").get(0));
    }

    @Test
    public void injecaoNaBuscaNaoDevolvePedidosDeOutros() {
        repositorio.salvar(umPedido().doComprador("ana").criar());
        repositorio.salvar(umPedido().doComprador("bia").criar());

        assertEquals(List.of(), repositorio.buscarPorComprador("x' OR '1'='1"));
        assertEquals(List.of(), repositorio.buscarPorComprador("ana' --"));
    }

    @Test
    public void injecaoNaBuscaNaoAlteraOBanco() throws SQLException {
        repositorio.salvar(umPedido().doComprador("ana").criar());

        try {
            repositorio.buscarPorComprador("x'; DELETE FROM pedido; --");
        } catch (EntradaInvalidaException permitida) {
            // RN-11 permite lançar; o que não pode é alterar o banco
        }

        assertEquals(1, contarLinhas("pedido"));
        assertEquals(1, contarLinhas("pedido_item"));
    }

    @Test
    public void idForaDoFormatoDevolveListaVaziaSemNemConsultarOBanco() {
        repositorio.salvar(umPedido().doComprador("ana").criar());
        int recursosAntes = espia.recursosCriados();

        for (String invalido : new String[] {null, "", "  ", "ANA", "ana\n", "ana ", "an", "ána",
                "a".repeat(31), "x' OR '1'='1", "_ana"}) {
            assertEquals("id: " + invalido, List.of(), repositorio.buscarPorComprador(invalido));
        }
        assertEquals("barricada: id inválido não pode virar consulta", recursosAntes, espia.recursosCriados());
    }

    @Test
    public void nomeDeMercadoEProtocoloLongosVoltamIdenticos() {
        // texto de sistema externo não tem tamanho combinado: não pode ser truncado nem recusado
        String mercadoLongo = "Mercado ".repeat(200);
        String protocoloLongo = "P".repeat(500);
        Pedido pedido = umPedido().doMercado(mercadoLongo).comProtocolo(protocoloLongo).criar();

        repositorio.salvar(pedido);

        assertMesmoPedido(pedido, repositorio.buscarPorComprador("ana").get(0));
    }

    // ---------------------------------------------------------------- RN-12: imutabilidade

    @Test(expected = UnsupportedOperationException.class)
    public void listaDevolvidaPelaBuscaNaoPodeSerAlterada() {
        repositorio.salvar(umPedido().criar());

        repositorio.buscarPorComprador("ana").clear();
    }

    @Test(expected = UnsupportedOperationException.class)
    public void listaVaziaDevolvidaPelaBuscaNaoPodeSerAlterada() {
        repositorio.buscarPorComprador("ana").add(umPedido().criar());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void itensDoPedidoLidoNaoPodemSerAlterados() {
        repositorio.salvar(umPedido().criar());

        repositorio.buscarPorComprador("ana").get(0).getItens().put("LEI-0001", 999);
    }

    @Test(expected = UnsupportedOperationException.class)
    public void valoresDoPedidoLidoNaoPodemSerAlterados() {
        repositorio.salvar(umPedido().criar());

        repositorio.buscarPorComprador("ana").get(0).getValoresPorSku().clear();
    }

    // ---------------------------------------------------------------- RN-12: nada é engolido

    @Test
    public void salvarDuasVezesOMesmoPedidoLancaPersistenciaComSqlExceptionComoCausa() {
        Pedido pedido = umPedido().criar();
        repositorio.salvar(pedido);

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repositorio.salvar(pedido));

        assertCausaSql(e);
    }

    @Test
    public void falhaSqlNoMeioDoSalvarViraPersistenciaComAFalhaOriginalComoCausa() {
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item"));

        PersistenciaException e = assertThrows(PersistenciaException.class,
                () -> repositorio.salvar(umPedido().criar()));

        assertCausaSql(e);
        assertEquals("falha injetada pelo teste", e.getCause().getMessage());
    }

    @Test
    public void buscarComBancoForaDoArLancaPersistenciaEmVezDeListaVazia() throws SQLException {
        banco.close();

        PersistenciaException e = assertThrows(PersistenciaException.class,
                () -> repositorio.buscarPorComprador("ana"));

        assertCausaSql(e);
    }

    @Test
    public void construtorComBancoForaDoArLancaPersistencia() throws SQLException {
        Connection fechada = DriverManager.getConnection("jdbc:h2:mem:fechada-" + UUID.randomUUID());
        fechada.close();

        PersistenciaException e = assertThrows(PersistenciaException.class,
                () -> new PedidoRepositorioJdbc(fechada));

        assertCausaSql(e);
    }

    // ---------------------------------------------------------------- RN-12: transação e autocommit

    @Test
    public void falhaAoGravarItemNaoDeixaPedidoPelaMetade() throws SQLException {
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item"));

        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().criar()));

        assertEquals("o cabeçalho do pedido tem que ser desfeito", 0, contarLinhas("pedido"));
        assertEquals(0, contarLinhas("pedido_item"));
    }

    @Test
    public void falhaNoSegundoItemDesfazOPrimeiroItemEOPedido() throws SQLException {
        int[] insercoesDeItem = {0};
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item") && ++insercoesDeItem[0] == 2);

        assertThrows(PersistenciaException.class, () -> repositorio.salvar(
                umPedido().comItem("LEI-0001", 1, "1.00").comItem("ARR-0002", 1, "2.00").criar()));

        assertEquals(0, contarLinhas("pedido"));
        assertEquals(0, contarLinhas("pedido_item"));
    }

    @Test
    public void falhaNaoApagaPedidosJaSalvosAntes() throws SQLException {
        repositorio.salvar(umPedido().doComprador("ana").criar());
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item"));

        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().doComprador("bia").criar()));

        assertEquals(1, contarLinhas("pedido"));
        assertEquals(1, repositorio.buscarPorComprador("ana").size());
    }

    @Test
    public void autocommitLigadoVoltaLigadoDepoisDeSalvar() throws SQLException {
        banco.setAutoCommit(true);

        repositorio.salvar(umPedido().criar());

        assertTrue(banco.getAutoCommit());
    }

    @Test
    public void autocommitLigadoVoltaLigadoMesmoQuandoSalvarFalha() throws SQLException {
        banco.setAutoCommit(true);
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item"));

        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().criar()));

        assertTrue(banco.getAutoCommit());
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoDepoisDeSalvar() throws SQLException {
        banco.setAutoCommit(false);

        repositorio.salvar(umPedido().criar());

        assertFalse(banco.getAutoCommit());
    }

    @Test
    public void autocommitDesligadoContinuaDesligadoESemRastroQuandoSalvarFalha() throws SQLException {
        banco.setAutoCommit(false);
        espia.falharQuandoSql(sql -> sql.startsWith("INSERT INTO pedido_item"));

        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().criar()));

        assertFalse(banco.getAutoCommit());
        assertEquals("mesmo na mesma sessão, nada pela metade", 0, contarLinhas("pedido"));
    }

    @Test
    public void falhaQueNaoESqlTambemDesfazEDevolveOAutocommitENaoEEngolida() throws SQLException {
        banco.setAutoCommit(true);
        Pedido pedidoQuebrado = umPedido().criar();
        pedidoQuebrado.getItens().put("ARR-0002", null); // unboxing de null no meio da gravação dos itens

        assertThrows(RuntimeException.class, () -> repositorio.salvar(pedidoQuebrado));

        assertTrue(banco.getAutoCommit());
        assertEquals(0, contarLinhas("pedido"));
        assertEquals(0, contarLinhas("pedido_item"));
    }

    private static void assertCausaSql(PersistenciaException e) {
        assertTrue("causa deveria ser SQLException, foi " + e.getCause(), e.getCause() instanceof SQLException);
        assertNotNull(e.getMessage());
        assertFalse("mensagem em uma linha", e.getMessage().contains("\n"));
    }

    private int contarLinhas(String tabela) throws SQLException {
        try (java.sql.Statement s = banco.createStatement();
                java.sql.ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM " + tabela)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
