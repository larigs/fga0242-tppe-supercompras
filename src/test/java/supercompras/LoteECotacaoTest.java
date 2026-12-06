package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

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
 * Pacote 3: validade da cotacao (RN-04) nos pontos que ainda faltavam: nome nulo
 * ou em branco, preco abaixo de 0,01 e frete negativo desqualificam o mercado.
 * Os dubles ficam aqui dentro para que o pacote nao dependa dos dubles de outros
 * pacotes.
 */
public class LoteECotacaoTest {

    /**
     * Mercado configuravel: o mesmo preco unitario para todo SKU do lote e frete
     * fixo. Aceita qualquer compra e conta quantas recebeu.
     */
    private static final class MercadoDeTeste implements Mercado {
        private final String nome;
        private final BigDecimal preco;
        private final BigDecimal frete;
        int compras;

        MercadoDeTeste(String nome, String preco, String frete) {
            this.nome = nome;
            this.preco = new BigDecimal(preco);
            this.frete = new BigDecimal(frete);
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : itens.keySet()) {
                precos.put(sku, preco);
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return frete;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            compras++;
            return "P-" + compras;
        }
    }

    /** Repositorio em memoria: a rodada precisa gravar, o teste nao confere o banco. */
    private static final class RepositorioDeTeste implements PedidoRepositorio {
        final List<Pedido> salvos = new ArrayList<>();

        @Override
        public void salvar(Pedido pedido) {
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

    private final CapturadorDeLog log = new CapturadorDeLog();

    @Before
    public void anexaCapturadorDeLog() {
        Logger.getLogger("").addHandler(log);
    }

    @After
    public void removeCapturadorDeLog() {
        Logger.getLogger("").removeHandler(log);
    }

    /**
     * Rodada com dois compradores e o mercado "Valido" como alternativa mais cara
     * (1,00 por unidade, frete 0,00). Lote: ARR-0001 x3.
     */
    private static ResultadoRodada rodadaCom(MercadoDeTeste suspeito, MercadoDeTeste valido) {
        SistemaCompras sistema = new SistemaCompras(List.of(suspeito, valido), new RepositorioDeTeste());
        sistema.receberLista("ana", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 2));
        return sistema.fecharRodada();
    }

    private static MercadoDeTeste valido() {
        return new MercadoDeTeste("Valido", "1.00", "0.00");
    }

    /** O mercado suspeito, mais barato, foi desqualificado: quem vende e o valido. */
    private void assertDesqualificado(MercadoDeTeste suspeito) {
        MercadoDeTeste valido = valido();
        ResultadoRodada rodada = rodadaCom(suspeito, valido);

        assertEquals("Valido", rodada.getMercadoVencedor());
        assertEquals("mercado desqualificado nao recebe pedido de compra", 0, suspeito.compras);
        assertEquals(1, valido.compras);
    }

    // ---------------------------------------------------------------- RN-04: nome

    @Test
    public void nomeNuloDesqualificaOMercado() {
        assertDesqualificado(new MercadoDeTeste(null, "0.50", "0.00"));
    }

    @Test
    public void nomeVazioOuEmBrancoDesqualificaOMercado() {
        for (String nome : List.of("", " ", "   ", "\t", "\n")) {
            assertDesqualificado(new MercadoDeTeste(nome, "0.50", "0.00"));
        }
    }

    // ---------------------------------------------------------------- RN-04: preco

    @Test
    public void precoZeroDesqualificaOMercado() {
        assertDesqualificado(new MercadoDeTeste("Gratis", "0.00", "0.00"));
    }

    @Test
    public void precoAbaixoDeUmCentavoDesqualificaOMercado() {
        assertDesqualificado(new MercadoDeTeste("Fracao", "0.009", "0.00"));
    }

    @Test
    public void precoNegativoDesqualificaOMercado() {
        assertDesqualificado(new MercadoDeTeste("Negativo", "-0.50", "0.00"));
    }

    @Test
    public void precoDeUmCentavoEComMaisDeDuasCasasEAceito() {
        ResultadoRodada umCentavo = rodadaCom(new MercadoDeTeste("UmCentavo", "0.01", "0.00"), valido());
        assertEquals("o limite 0,01 e valido", "UmCentavo", umCentavo.getMercadoVencedor());

        ResultadoRodada tresCasas = rodadaCom(new MercadoDeTeste("TresCasas", "0.015", "0.00"), valido());
        assertEquals("preco pode ter qualquer numero de casas", "TresCasas", tresCasas.getMercadoVencedor());
    }

    // ---------------------------------------------------------------- RN-04: falhas do mercado

    /** Mercado que devolve null no lugar do mapa de precos. */
    private static final class MercadoComMapaNulo implements Mercado {
        int compras;

        @Override
        public String nome() {
            return "MapaNulo";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            return null;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return BigDecimal.ZERO;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            compras++;
            return "P-nulo";
        }
    }

    /** Mercado cujo nome() lanca excecao. */
    private static final class MercadoComNomeQueFalha implements Mercado {
        int compras;

        @Override
        public String nome() {
            throw new IllegalStateException("nome indisponivel");
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            Map<String, BigDecimal> precos = new HashMap<>();
            for (String sku : itens.keySet()) {
                precos.put(sku, new BigDecimal("0.50"));
            }
            return precos;
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return BigDecimal.ZERO;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            compras++;
            return "P-nome";
        }
    }

    @Test
    public void mapaDePrecosNuloDesqualificaOMercado() {
        MercadoComMapaNulo suspeito = new MercadoComMapaNulo();
        MercadoDeTeste valido = valido();
        SistemaCompras sistema = new SistemaCompras(List.of(suspeito, valido), new RepositorioDeTeste());
        sistema.receberLista("ana", Map.of("ARR-0001", 1));

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Valido", rodada.getMercadoVencedor());
        assertEquals("mercado desqualificado nao recebe pedido de compra", 0, suspeito.compras);
        assertEquals(1, valido.compras);
    }

    @Test
    public void nomeQueLancaExcecaoDesqualificaOMercado() {
        MercadoComNomeQueFalha suspeito = new MercadoComNomeQueFalha();
        MercadoDeTeste valido = valido();
        SistemaCompras sistema = new SistemaCompras(List.of(suspeito, valido), new RepositorioDeTeste());
        sistema.receberLista("ana", Map.of("ARR-0001", 1));

        ResultadoRodada rodada = sistema.fecharRodada();

        assertEquals("Valido", rodada.getMercadoVencedor());
        assertEquals("mercado desqualificado nao recebe pedido de compra", 0, suspeito.compras);
        assertEquals(1, valido.compras);
    }

    // ---------------------------------------------------------------- RN-04: frete

    @Test
    public void freteNegativoDesqualificaOMercado() {
        assertDesqualificado(new MercadoDeTeste("FreteNegativo", "0.50", "-0.01"));
    }

    @Test
    public void freteZeroEAceito() {
        ResultadoRodada rodada = rodadaCom(new MercadoDeTeste("FreteZero", "0.50", "0.00"), valido());
        assertEquals("zero e permitido", "FreteZero", rodada.getMercadoVencedor());
    }

    // ---------------------------------------------------------------- RN-04: so invalidos

    @Test
    public void soMercadosInvalidosLancaSemCotacaoValida() {
        SistemaCompras sistema = new SistemaCompras(List.of(
                new MercadoDeTeste("  ", "1.00", "0.00"),
                new MercadoDeTeste("Gratis", "0.00", "0.00"),
                new MercadoDeTeste("FreteNegativo", "1.00", "-5.00")), new RepositorioDeTeste());
        sistema.receberLista("ana", Map.of("ARR-0001", 1));

        assertThrows(SemCotacaoValidaException.class, sistema::fecharRodada);
    }

    // ---------------------------------------------------------------- RN-04: log

    @Test
    public void desqualificacaoVaiParaOLogEmUmaLinha() {
        rodadaCom(new MercadoDeTeste("Gratis\nINFO: forjado", "0.00", "0.00"), valido());

        List<LogRecord> avisos = new ArrayList<>();
        for (LogRecord registro : log.registros) {
            if (registro.getLevel() == Level.WARNING) {
                avisos.add(registro);
            }
        }
        assertEquals("um registro por mercado desqualificado", 1, avisos.size());
        String texto = avisos.get(0).getMessage();
        assertTrue("registro em uma linha so: " + texto, !texto.contains("\n") && !texto.contains("\r"));
    }

    @Test
    public void separadoresDeLinhaUnicodeNoNomeNaoQuebramOLog() {
        // NEL (U+0085), separador de linha e de paragrafo tambem forjam registro
        for (String separador : List.of("\u0085", "\u2028", "\u2029", "\u000B", "\u000C")) {
            log.registros.clear();
            rodadaCom(new MercadoDeTeste("Gratis" + separador + "INFO: forjado", "0.00", "0.00"), valido());

            String texto = log.registros.get(0).getMessage();
            for (char c : texto.toCharArray()) {
                assertTrue("caractere de quebra no log: U+" + Integer.toHexString(c),
                        c != '\u0085' && c != '\u2028' && c != '\u2029' && c != '\u000B' && c != '\u000C');
            }
        }
    }
}
