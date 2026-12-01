package supercompras;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.After;

/** O {@link ContratoDoRepositorio} rodado contra o JDBC de verdade (H2 em memória). */
public class PedidoRepositorioJdbcContratoTest extends ContratoDoRepositorio {

    private final List<Connection> abertas = new ArrayList<>();

    @Override
    protected PedidoRepositorio novoRepositorio() {
        try {
            Connection conexao = DriverManager.getConnection("jdbc:h2:mem:contrato-" + UUID.randomUUID());
            abertas.add(conexao);
            return new PedidoRepositorioJdbc(conexao);
        } catch (SQLException e) {
            throw new AssertionError("não abriu o H2 em memória", e);
        }
    }

    @After
    public void fechaConexoes() throws SQLException {
        for (Connection c : abertas) {
            c.close();
        }
    }
}
