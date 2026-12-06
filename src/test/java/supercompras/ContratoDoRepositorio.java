package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static supercompras.PedidoDeTeste.assertMesmoPedido;
import static supercompras.PedidoDeTeste.umPedido;

import java.util.List;

import org.junit.Test;

/**
 * Pacote 7: o que TODO {@link PedidoRepositorio} tem que cumprir (RN-11 e RN-12, a parte
 * que não depende de JDBC). Rodado contra o JDBC de verdade e contra o dublê em memória,
 * garante que o dublê usado nos testes do SistemaCompras se comporta como o banco.
 *
 * <p>O nome não termina em "Test" de propósito: a classe é abstrata e o test.sh só roda
 * as subclasses concretas.
 */
public abstract class ContratoDoRepositorio {

    /** Um repositório novo e vazio a cada chamada. */
    protected abstract PedidoRepositorio novoRepositorio();

    @Test
    public void devolveOPedidoSalvoCampoACampo() {
        PedidoRepositorio repositorio = novoRepositorio();
        Pedido pedido = umPedido().comItem("LEI-0001", 3, "7.50").comItem("ARR-0002", 1, "21.90").criar();

        repositorio.salvar(pedido);

        List<Pedido> achados = repositorio.buscarPorComprador("ana");
        assertEquals(1, achados.size());
        assertMesmoPedido(pedido, achados.get(0));
    }

    @Test
    public void soDevolvePedidosDoComprador() {
        PedidoRepositorio repositorio = novoRepositorio();
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P1").criar());
        repositorio.salvar(umPedido().doComprador("bia").comProtocolo("P1").criar());
        repositorio.salvar(umPedido().doComprador("ana").comProtocolo("P2").criar());

        assertEquals(2, repositorio.buscarPorComprador("ana").size());
        assertEquals(1, repositorio.buscarPorComprador("bia").size());
        assertTrue(repositorio.buscarPorComprador("caio").isEmpty());
    }

    @Test
    public void textoHostilVoltaIdentico() {
        PedidoRepositorio repositorio = novoRepositorio();
        Pedido pedido = umPedido().doMercado("M'; DROP TABLE pedido; --").comProtocolo("P\"1;").criar();

        repositorio.salvar(pedido);

        assertMesmoPedido(pedido, repositorio.buscarPorComprador("ana").get(0));
    }

    @Test
    public void idForaDaRn01NaoDevolvePedidoDeNinguem() {
        PedidoRepositorio repositorio = novoRepositorio();
        repositorio.salvar(umPedido().doComprador("ana").criar());

        for (String invalido : new String[] {null, "", "ANA", "ana\n", "x' OR '1'='1"}) {
            assertEquals("id: " + invalido, List.of(), repositorio.buscarPorComprador(invalido));
        }
    }

    @Test
    public void mesmoPedidoDuasVezesLancaPersistencia() {
        PedidoRepositorio repositorio = novoRepositorio();
        Pedido pedido = umPedido().criar();
        repositorio.salvar(pedido);

        PersistenciaException e = assertThrows(PersistenciaException.class, () -> repositorio.salvar(pedido));

        assertTrue(e.getCause() instanceof java.sql.SQLException);
        assertEquals(1, repositorio.buscarPorComprador("ana").size());
    }

    @Test
    public void listaEMapasDevolvidosSaoImutaveis() {
        PedidoRepositorio repositorio = novoRepositorio();
        repositorio.salvar(umPedido().criar());
        List<Pedido> achados = repositorio.buscarPorComprador("ana");
        Pedido lido = achados.get(0);

        assertThrows(UnsupportedOperationException.class, () -> achados.clear());
        assertThrows(UnsupportedOperationException.class, () -> lido.getItens().put("LEI-0001", 9));
        assertThrows(UnsupportedOperationException.class, () -> lido.getValoresPorSku().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> repositorio.buscarPorComprador("bia").add(lido));
    }

    @Test
    public void alterarOPedidoDepoisDeSalvarNaoMudaOQueFoiGuardado() {
        PedidoRepositorio repositorio = novoRepositorio();
        Pedido pedido = umPedido().comItem("LEI-0001", 2, "5.00").criar();
        repositorio.salvar(pedido);

        pedido.getItens().put("LEI-0001", 999);
        pedido.setMercado("outro");

        Pedido lido = repositorio.buscarPorComprador("ana").get(0);
        assertEquals(Integer.valueOf(2), lido.getItens().get("LEI-0001"));
        assertEquals("Mercado Bom", lido.getMercado());
    }
}
