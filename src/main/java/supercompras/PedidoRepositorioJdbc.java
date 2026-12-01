package supercompras;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Repositório de pedidos em banco relacional (RN-11 e RN-12).
 * <ul>
 * <li>Todo SQL é constante e todo dado vai como parâmetro ({@code ?}): nada é concatenado.</li>
 * <li>Todo {@code Statement}/{@code ResultSet} é aberto em try-with-resources.</li>
 * <li>Não é dono da conexão: nunca a fecha. Só mexe no autocommit durante {@link #salvar}
 * e o devolve ao valor encontrado em qualquer caminho.</li>
 * <li>Toda {@link SQLException} vira {@link PersistenciaException} com ela como causa.</li>
 * </ul>
 */
public class PedidoRepositorioJdbc implements PedidoRepositorio {

    // mercado e protocolo vêm de sistema externo: sem limite de tamanho combinado, então
    // VARCHAR sem comprimento (máximo do H2) em vez de truncar ou recusar. comprador_id e
    // sku têm o tamanho exato das RN-01/RN-02, como segunda linha de defesa.
    private static final String CRIAR_TABELA_PEDIDO = "CREATE TABLE IF NOT EXISTS pedido ("
            + "id VARCHAR PRIMARY KEY, comprador_id VARCHAR(30), mercado VARCHAR, protocolo VARCHAR, "
            + "subtotal DECIMAL(19,2), frete DECIMAL(19,2), total DECIMAL(19,2))";
    private static final String CRIAR_TABELA_ITEM = "CREATE TABLE IF NOT EXISTS pedido_item ("
            + "pedido_id VARCHAR, sku VARCHAR(8), quantidade INT, valor DECIMAL(19,2))";

    private static final String INSERIR_PEDIDO = "INSERT INTO pedido "
            + "(id, comprador_id, mercado, protocolo, subtotal, frete, total) VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String INSERIR_ITEM = "INSERT INTO pedido_item "
            + "(pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)";

    private static final String BUSCAR_POR_COMPRADOR = "SELECT id, comprador_id, mercado, protocolo, "
            + "subtotal, frete, total FROM pedido WHERE comprador_id = ?";
    private static final String BUSCAR_ITENS = "SELECT sku, quantidade, valor FROM pedido_item WHERE pedido_id = ?";

    private final Connection conexao;

    /** Cria o esquema se ele não existir. A conexão continua sendo de quem a passou. */
    public PedidoRepositorioJdbc(Connection conexao) {
        this.conexao = Objects.requireNonNull(conexao, "conexao");
        try {
            criarEsquema();
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao criar o esquema de pedidos", e);
        }
    }

    private void criarEsquema() throws SQLException {
        try (Statement ddl = conexao.createStatement()) {
            ddl.execute(CRIAR_TABELA_PEDIDO);
            ddl.execute(CRIAR_TABELA_ITEM);
        }
    }

    // ------------------------------------------------------------------ salvar

    @Override
    public void salvar(Pedido pedido) {
        try {
            salvarEmTransacao(pedido);
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao salvar pedido", e);
        }
    }

    /** Pedido e itens: tudo ou nada. A conexão volta ao autocommit em que foi encontrada. */
    private void salvarEmTransacao(Pedido pedido) throws SQLException {
        boolean autoCommitOriginal = conexao.getAutoCommit();
        conexao.setAutoCommit(false);
        try {
            inserirPedido(pedido);
            inserirItens(pedido);
            conexao.commit();
        } catch (Throwable falha) {
            // mesmo padrão que o try-with-resources gera: a falha original sobe intacta
            // (inclusive Error) e o que der errado ao desfazer vira exceção suprimida
            desfazer(falha, autoCommitOriginal);
            throw falha;
        }
        conexao.setAutoCommit(autoCommitOriginal);
    }

    private void desfazer(Throwable falha, boolean autoCommitOriginal) {
        try {
            conexao.rollback();
        } catch (SQLException e) {
            falha.addSuppressed(e);
        }
        try {
            conexao.setAutoCommit(autoCommitOriginal);
        } catch (SQLException e) {
            falha.addSuppressed(e);
        }
    }

    private void inserirPedido(Pedido pedido) throws SQLException {
        try (PreparedStatement insert = conexao.prepareStatement(INSERIR_PEDIDO)) {
            insert.setString(1, pedido.getId());
            insert.setString(2, pedido.getCompradorId());
            insert.setString(3, pedido.getMercado());
            insert.setString(4, pedido.getProtocolo());
            insert.setBigDecimal(5, pedido.getSubtotal());
            insert.setBigDecimal(6, pedido.getFrete());
            insert.setBigDecimal(7, pedido.getTotal());
            insert.executeUpdate();
        }
    }

    private void inserirItens(Pedido pedido) throws SQLException {
        Map<String, BigDecimal> valores = pedido.getValoresPorSku();
        try (PreparedStatement insert = conexao.prepareStatement(INSERIR_ITEM)) {
            for (Map.Entry<String, Integer> item : pedido.getItens().entrySet()) {
                insert.setString(1, pedido.getId());
                insert.setString(2, item.getKey());
                insert.setInt(3, item.getValue());
                insert.setBigDecimal(4, valores.get(item.getKey()));
                insert.executeUpdate();
            }
        }
    }

    // ------------------------------------------------------------------ buscar

    @Override
    public List<Pedido> buscarPorComprador(String compradorId) {
        if (!ValidadorEntrada.compradorValido(compradorId)) {
            // RN-11: fora do formato RN-01 ninguém tem pedido; nem chega ao banco
            return List.of();
        }
        try {
            return Collections.unmodifiableList(consultarPorComprador(compradorId));
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao buscar pedidos", e);
        }
    }

    private List<Pedido> consultarPorComprador(String compradorId) throws SQLException {
        List<Pedido> pedidos = new ArrayList<>();
        try (PreparedStatement consulta = conexao.prepareStatement(BUSCAR_POR_COMPRADOR)) {
            consulta.setString(1, compradorId);
            try (ResultSet linhas = consulta.executeQuery()) {
                while (linhas.next()) {
                    Pedido pedido = lerCabecalho(linhas);
                    lerItens(pedido);
                    pedidos.add(pedido);
                }
            }
        }
        return pedidos;
    }

    private void lerItens(Pedido pedido) throws SQLException {
        Map<String, Integer> itens = new LinkedHashMap<>();
        Map<String, BigDecimal> valores = new LinkedHashMap<>();
        try (PreparedStatement consulta = conexao.prepareStatement(BUSCAR_ITENS)) {
            consulta.setString(1, pedido.getId());
            try (ResultSet linhas = consulta.executeQuery()) {
                while (linhas.next()) {
                    itens.put(linhas.getString("sku"), linhas.getInt("quantidade"));
                    valores.put(linhas.getString("sku"), linhas.getBigDecimal("valor"));
                }
            }
        }
        pedido.setItens(Collections.unmodifiableMap(itens));
        pedido.setValoresPorSku(Collections.unmodifiableMap(valores));
    }

    private static Pedido lerCabecalho(ResultSet linha) throws SQLException {
        Pedido pedido = new Pedido();
        pedido.setId(linha.getString("id"));
        pedido.setCompradorId(linha.getString("comprador_id"));
        pedido.setMercado(linha.getString("mercado"));
        pedido.setProtocolo(linha.getString("protocolo"));
        pedido.setSubtotal(linha.getBigDecimal("subtotal"));
        pedido.setFrete(linha.getBigDecimal("frete"));
        pedido.setTotal(linha.getBigDecimal("total"));
        return pedido;
    }
}
