package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
}
