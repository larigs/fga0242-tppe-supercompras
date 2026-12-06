package supercompras;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Dublê de {@link PedidoRepositorio} para testar o SistemaCompras sem banco (pacote 7).
 * Cumpre o mesmo {@link ContratoDoRepositorio} que o JDBC: guarda uma cópia do pedido
 * (como uma linha de tabela), recusa id duplicado, devolve objetos imutáveis e ignora id
 * fora da RN-01.
 *
 * <p>Extras para os testes da RN-10 (pacote 6): {@link #falharAoSalvar} simula a falha de
 * persistência de um comprador e {@link #tentativas} registra a ordem das chamadas.
 */
final class RepositorioEmMemoria implements PedidoRepositorio {

    private final Map<String, Pedido> porId = new TreeMap<>();
    private final List<String> tentativas = new ArrayList<>();
    private final Set<String> compradoresQueFalham = new HashSet<>();

    /** A partir de agora, salvar um pedido deste comprador lança PersistenciaException. */
    RepositorioEmMemoria falharAoSalvar(String compradorId) {
        compradoresQueFalham.add(compradorId);
        return this;
    }

    /** Comprador de cada chamada a salvar, na ordem em que chegaram (inclusive as que falharam). */
    synchronized List<String> tentativas() {
        return List.copyOf(tentativas);
    }

    /** Todos os pedidos guardados, em ordem de id. */
    synchronized List<Pedido> todos() {
        List<Pedido> copias = new ArrayList<>();
        for (Pedido p : porId.values()) {
            copias.add(copiar(p));
        }
        return Collections.unmodifiableList(copias);
    }

    @Override
    public synchronized void salvar(Pedido pedido) {
        Objects.requireNonNull(pedido, "pedido");
        tentativas.add(pedido.getCompradorId());
        if (compradoresQueFalham.contains(pedido.getCompradorId())) {
            throw new PersistenciaException("falha simulada ao salvar pedido",
                    new SQLException("falha simulada pelo dublê"));
        }
        if (porId.containsKey(pedido.getId())) {
            throw new PersistenciaException("falha ao salvar pedido",
                    new SQLException("chave duplicada (simulada pelo dublê)"));
        }
        porId.put(pedido.getId(), copiar(pedido));
    }

    @Override
    public synchronized List<Pedido> buscarPorComprador(String compradorId) {
        if (!ValidadorEntrada.compradorValido(compradorId)) {
            return List.of();
        }
        List<Pedido> achados = new ArrayList<>();
        for (Pedido p : porId.values()) {
            if (p.getCompradorId().equals(compradorId)) {
                achados.add(copiar(p));
            }
        }
        return Collections.unmodifiableList(achados);
    }

    /** Cópia profunda com mapas imutáveis: nem quem salvou nem quem leu alteram o guardado. */
    private static Pedido copiar(Pedido original) {
        Pedido copia = new Pedido();
        copia.setId(original.getId());
        copia.setCompradorId(original.getCompradorId());
        copia.setMercado(original.getMercado());
        copia.setProtocolo(original.getProtocolo());
        copia.setItens(Collections.unmodifiableMap(new LinkedHashMap<String, Integer>(original.getItens())));
        copia.setValoresPorSku(
                Collections.unmodifiableMap(new LinkedHashMap<String, BigDecimal>(original.getValoresPorSku())));
        copia.setSubtotal(original.getSubtotal());
        copia.setFrete(original.getFrete());
        copia.setTotal(original.getTotal());
        copia.congelar(); // o Pedido copia os mapas ao recebe-los; congela como o repositorio JDBC
        return copia;
    }
}
