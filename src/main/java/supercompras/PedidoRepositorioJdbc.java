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

public class PedidoRepositorioJdbc implements PedidoRepositorio {
    Connection c;

    public PedidoRepositorioJdbc(Connection c) {
        this.c = c;
        try (Statement s = c.createStatement()) {
            // mercado e protocolo vêm de sistema externo: sem limite de tamanho combinado,
            // então VARCHAR sem comprimento (máximo do H2) em vez de truncar ou recusar
            s.execute("CREATE TABLE IF NOT EXISTS pedido (id VARCHAR PRIMARY KEY, comprador_id VARCHAR(30), "
                    + "mercado VARCHAR, protocolo VARCHAR, subtotal DECIMAL(19,2), frete DECIMAL(19,2), total DECIMAL(19,2))");
            s.execute("CREATE TABLE IF NOT EXISTS pedido_item (pedido_id VARCHAR, sku VARCHAR(8), "
                    + "quantidade INT, valor DECIMAL(19,2))");
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao criar o esquema de pedidos", e);
        }
    }

    public void salvar(Pedido p) {
        try {
            salvarEmTransacao(p);
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao salvar pedido", e);
        }
    }

    /** Pedido e itens: tudo ou nada. A conexão volta ao autocommit em que foi encontrada. */
    private void salvarEmTransacao(Pedido p) throws SQLException {
        boolean autoCommitOriginal = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            inserir(p);
            c.commit();
        } catch (Throwable falha) {
            // mesmo padrão que o try-with-resources gera: a falha original sobe intacta
            // (inclusive Error) e o que der errado ao desfazer vira exceção suprimida
            desfazer(falha, autoCommitOriginal);
            throw falha;
        }
        c.setAutoCommit(autoCommitOriginal);
    }

    private void desfazer(Throwable falha, boolean autoCommitOriginal) {
        try {
            c.rollback();
        } catch (SQLException e) {
            falha.addSuppressed(e);
        }
        try {
            c.setAutoCommit(autoCommitOriginal);
        } catch (SQLException e) {
            falha.addSuppressed(e);
        }
    }

    private void inserir(Pedido p) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "INSERT INTO pedido (id, comprador_id, mercado, protocolo, subtotal, frete, total) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            s.setString(1, p.getId());
            s.setString(2, p.getCompradorId());
            s.setString(3, p.getMercado());
            s.setString(4, p.getProtocolo());
            s.setBigDecimal(5, p.getSubtotal());
            s.setBigDecimal(6, p.getFrete());
            s.setBigDecimal(7, p.getTotal());
            s.executeUpdate();
            try (PreparedStatement si = c.prepareStatement(
                    "INSERT INTO pedido_item (pedido_id, sku, quantidade, valor) VALUES (?, ?, ?, ?)")) {
                for (Map.Entry<String, Integer> e : p.getItens().entrySet()) {
                    si.setString(1, p.getId());
                    si.setString(2, e.getKey());
                    si.setInt(3, e.getValue());
                    si.setBigDecimal(4, p.getValoresPorSku().get(e.getKey()));
                    si.executeUpdate();
                }
            }
        }
    }

    public List<Pedido> buscarPorComprador(String compradorId) {
        List<Pedido> r = new ArrayList<>();
        if (!ValidadorEntrada.compradorValido(compradorId)) {
            // RN-11: fora do formato RN-01 ninguém tem pedido; nem chega ao banco
            return List.of();
        }
        try (PreparedStatement s = c.prepareStatement("SELECT * FROM pedido WHERE comprador_id = ?")) {
            s.setString(1, compradorId);
            try (ResultSet rs = s.executeQuery()) {
                while (rs.next()) {
                    Pedido p = new Pedido();
                    p.setId(rs.getString("id"));
                    p.setCompradorId(rs.getString("comprador_id"));
                    p.setMercado(rs.getString("mercado"));
                    p.setProtocolo(rs.getString("protocolo"));
                    p.setSubtotal(rs.getBigDecimal("subtotal"));
                    p.setFrete(rs.getBigDecimal("frete"));
                    p.setTotal(rs.getBigDecimal("total"));
                    Map<String, Integer> itens = new LinkedHashMap<>();
                    Map<String, BigDecimal> valores = new LinkedHashMap<>();
                    try (PreparedStatement s2 = c.prepareStatement("SELECT * FROM pedido_item WHERE pedido_id = ?")) {
                        s2.setString(1, p.getId());
                        try (ResultSet ri = s2.executeQuery()) {
                            while (ri.next()) {
                                itens.put(ri.getString("sku"), ri.getInt("quantidade"));
                                valores.put(ri.getString("sku"), ri.getBigDecimal("valor"));
                            }
                        }
                    }
                    p.setItens(Collections.unmodifiableMap(itens));
                    p.setValoresPorSku(Collections.unmodifiableMap(valores));
                    r.add(p);
                }
            }
        } catch (SQLException e) {
            throw new PersistenciaException("falha ao buscar pedidos", e);
        }
        return Collections.unmodifiableList(r);
    }
}
