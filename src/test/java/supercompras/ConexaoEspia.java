package supercompras;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Dublê espião de {@link Connection} (pacote 7). Embrulha uma conexão real (H2) com
 * {@link Proxy} do JDK, sem Mockito, para:
 * <ul>
 * <li>contar todo {@code Statement}/{@code PreparedStatement}/{@code ResultSet} criado e
 * saber se foi fechado (RN-12, try-with-resources);</li>
 * <li>registrar se alguém tentou fechar a conexão (RN-12, o repositório não é dono dela);</li>
 * <li>injetar uma {@link SQLException} quando o SQL executado casar com um predicado
 * (falha no meio da transação, RN-12).</li>
 * </ul>
 */
final class ConexaoEspia {

    private final Connection real;
    private final Connection proxy;
    private final List<Recurso> recursos = new ArrayList<>();
    private Predicate<String> falharQuando = sql -> false;
    private int tentativasDeFecharAConexao;

    private ConexaoEspia(Connection real) {
        this.real = real;
        this.proxy = embrulhar(Connection.class, new EspiaDaConexao());
    }

    static ConexaoEspia sobre(Connection real) {
        return new ConexaoEspia(real);
    }

    /** A conexão a entregar ao código testado. */
    Connection conexao() {
        return proxy;
    }

    /** A partir de agora, todo SQL executado que casar com o predicado lança SQLException. */
    void falharQuandoSql(Predicate<String> predicado) {
        this.falharQuando = predicado;
    }

    int recursosCriados() {
        return recursos.size();
    }

    List<String> recursosAbertos() {
        List<String> abertos = new ArrayList<>();
        for (Recurso r : recursos) {
            if (!r.fechado) {
                abertos.add(r.descricao);
            }
        }
        return abertos;
    }

    boolean tentaramFecharAConexao() {
        return tentativasDeFecharAConexao > 0;
    }

    @SuppressWarnings("unchecked")
    private static <T> T embrulhar(Class<T> tipo, InvocationHandler espia) {
        return (T) Proxy.newProxyInstance(ConexaoEspia.class.getClassLoader(), new Class<?>[] {tipo}, espia);
    }

    private static Object delegar(Object alvo, Method metodo, Object[] args) throws Throwable {
        try {
            return metodo.invoke(alvo, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static final class Recurso {
        final String descricao;
        boolean fechado;

        Recurso(String descricao) {
            this.descricao = descricao;
        }
    }

    private final class EspiaDaConexao implements InvocationHandler {
        @Override
        public Object invoke(Object p, Method metodo, Object[] args) throws Throwable {
            if (metodo.getName().equals("close")) {
                // não delega: o teste continua usando a conexão real para conferir o banco
                tentativasDeFecharAConexao++;
                return null;
            }
            Object resultado = delegar(real, metodo, args);
            if (resultado instanceof Statement) {
                String sqlPreparado = args != null && args.length > 0 && args[0] instanceof String
                        ? (String) args[0] : null;
                Recurso recurso = new Recurso(metodo.getReturnType().getSimpleName()
                        + (sqlPreparado == null ? "" : " " + sqlPreparado));
                recursos.add(recurso);
                return embrulhar(metodo.getReturnType(),
                        new EspiaDeStatement((Statement) resultado, recurso, sqlPreparado));
            }
            return resultado;
        }
    }

    private final class EspiaDeStatement implements InvocationHandler {
        private final Statement real;
        private final Recurso recurso;
        private final String sqlPreparado;

        EspiaDeStatement(Statement real, Recurso recurso, String sqlPreparado) {
            this.real = real;
            this.recurso = recurso;
            this.sqlPreparado = sqlPreparado;
        }

        @Override
        public Object invoke(Object p, Method metodo, Object[] args) throws Throwable {
            String nome = metodo.getName();
            if (nome.equals("close")) {
                recurso.fechado = true;
            }
            if (nome.startsWith("execute")) {
                String sql = args != null && args.length > 0 && args[0] instanceof String
                        ? (String) args[0] : sqlPreparado;
                if (sql != null && falharQuando.test(sql)) {
                    throw new SQLException("falha injetada pelo teste");
                }
            }
            Object resultado = delegar(real, metodo, args);
            if (resultado instanceof ResultSet) {
                Recurso rs = new Recurso("ResultSet de " + recurso.descricao);
                recursos.add(rs);
                return embrulhar(ResultSet.class, new EspiaDeResultSet((ResultSet) resultado, rs));
            }
            if (nome.equals("getConnection")) {
                return proxy;
            }
            return resultado;
        }
    }

    private static final class EspiaDeResultSet implements InvocationHandler {
        private final ResultSet real;
        private final Recurso recurso;

        EspiaDeResultSet(ResultSet real, Recurso recurso) {
            this.real = real;
            this.recurso = recurso;
        }

        @Override
        public Object invoke(Object p, Method metodo, Object[] args) throws Throwable {
            if (metodo.getName().equals("close")) {
                recurso.fechado = true;
            }
            return delegar(real, metodo, args);
        }
    }
}
