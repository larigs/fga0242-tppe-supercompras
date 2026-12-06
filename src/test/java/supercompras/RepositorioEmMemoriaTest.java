package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static supercompras.PedidoDeTeste.umPedido;

import java.sql.SQLException;
import java.util.List;

import org.junit.Test;

/**
 * O {@link ContratoDoRepositorio} rodado contra o dublê em memória, mais os extras que
 * só o dublê tem (falha simulada e registro de tentativas, para a RN-10).
 */
public class RepositorioEmMemoriaTest extends ContratoDoRepositorio {

    @Override
    protected PedidoRepositorio novoRepositorio() {
        return new RepositorioEmMemoria();
    }

    @Test
    public void falhaSimuladaLancaPersistenciaComSqlExceptionComoCausaENaoGuarda() {
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria().falharAoSalvar("bia");

        PersistenciaException e = assertThrows(PersistenciaException.class,
                () -> repositorio.salvar(umPedido().doComprador("bia").criar()));

        assertTrue(e.getCause() instanceof SQLException);
        assertTrue(repositorio.buscarPorComprador("bia").isEmpty());
    }

    @Test
    public void falhaDeUmCompradorNaoAtrapalhaOsOutros() {
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria().falharAoSalvar("bia");

        repositorio.salvar(umPedido().doComprador("ana").criar());
        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().doComprador("bia").criar()));
        repositorio.salvar(umPedido().doComprador("caio").criar());

        assertEquals(2, repositorio.todos().size());
    }

    @Test
    public void registraAsTentativasNaOrdemDasChamadasInclusiveAsQueFalham() {
        RepositorioEmMemoria repositorio = new RepositorioEmMemoria().falharAoSalvar("bia");

        repositorio.salvar(umPedido().doComprador("caio").criar());
        assertThrows(PersistenciaException.class, () -> repositorio.salvar(umPedido().doComprador("bia").criar()));
        repositorio.salvar(umPedido().doComprador("ana").criar());

        assertEquals(List.of("caio", "bia", "ana"), repositorio.tentativas());
    }
}
