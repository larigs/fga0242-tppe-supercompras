package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 5: fracionamento (RN-07). Cada teste fecha uma rodada com um mercado de
 * precos e frete fixos e confere como a linha de cada SKU e o frete foram
 * repartidos entre os compradores pelo metodo do maior resto.
 */
public class FracionamentoTest {

    /** Mercado com precos e frete fixos; sempre aceita a compra. */
    private static final class MercadoFixo implements Mercado {
        private final String nome;
        private final Map<String, BigDecimal> precos;
        private final BigDecimal frete;

        MercadoFixo(String nome, Map<String, BigDecimal> precos, String frete) {
            this.nome = nome;
            this.precos = precos;
            this.frete = new BigDecimal(frete);
        }

        @Override
        public String nome() {
            return nome;
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            return new HashMap<>(precos);
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            return frete;
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            return "PROT-" + nome;
        }
    }

    /** Mercado hostil: cobra 1,00 de frete na primeira chamada e 5,00 nas seguintes. */
    private static final class MercadoQueMudaOFrete implements Mercado {
        private int chamadasDeFrete;

        @Override
        public String nome() {
            return "Instavel";
        }

        @Override
        public Map<String, BigDecimal> cotarPrecosUnitarios(Map<String, Integer> itens) {
            return precos("ARR-0001", "1.00");
        }

        @Override
        public BigDecimal frete(Map<String, Integer> itens) {
            chamadasDeFrete++;
            return new BigDecimal(chamadasDeFrete == 1 ? "1.00" : "5.00");
        }

        @Override
        public String comprar(Map<String, Integer> itens, Map<String, BigDecimal> precosUnitarios) {
            return "PROT-Instavel";
        }
    }

    /** Repositorio em memoria: so guarda os pedidos. */
    private static final class RepositorioEmMemoria implements PedidoRepositorio {
        private final List<Pedido> pedidos = new ArrayList<>();

        @Override
        public void salvar(Pedido pedido) {
            pedidos.add(pedido);
        }

        @Override
        public List<Pedido> buscarPorComprador(String compradorId) {
            List<Pedido> doComprador = new ArrayList<>();
            for (Pedido p : pedidos) {
                if (compradorId.equals(p.getCompradorId())) {
                    doComprador.add(p);
                }
            }
            return doComprador;
        }
    }

    private static Map<String, BigDecimal> precos(String... skuEPreco) {
        Map<String, BigDecimal> mapa = new HashMap<>();
        for (int i = 0; i < skuEPreco.length; i += 2) {
            mapa.put(skuEPreco[i], new BigDecimal(skuEPreco[i + 1]));
        }
        return mapa;
    }

    private static SistemaCompras sistemaCom(Mercado mercado) {
        return new SistemaCompras(List.of(mercado), new RepositorioEmMemoria());
    }

    private static Pedido pedidoDe(ResultadoRodada r, String compradorId) {
        for (Pedido p : r.getPedidos()) {
            if (compradorId.equals(p.getCompradorId())) {
                return p;
            }
        }
        throw new AssertionError("sem pedido para " + compradorId);
    }

    private static BigDecimal valorDoSku(ResultadoRodada r, String compradorId, String sku) {
        return pedidoDe(r, compradorId).getValoresPorSku().get(sku);
    }

    // ---------- RN-07: valor de cada SKU ----------

    @Test
    public void linhaDoSkuERepartidaPeloMaiorRestoComoNoApendice() {
        // Arrange: 7 x 1,4285714 = 9,9999998 -> linha de 10,00 (1000 centavos);
        // pesos 1, 2 e 4, como no apendice do enunciado
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "1.4285714"), "0.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("ana", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 2));
        sistema.receberLista("caio", Map.of("ARR-0001", 4));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: partes 142, 285 e 571 (restos 6, 5 e 3); os 2 centavos vao para ana e bia
        assertEquals(new BigDecimal("1.43"), valorDoSku(r, "ana", "ARR-0001"));
        assertEquals(new BigDecimal("2.86"), valorDoSku(r, "bia", "ARR-0001"));
        assertEquals(new BigDecimal("5.71"), valorDoSku(r, "caio", "ARR-0001"));
    }

    @Test
    public void centavoQueSobraVaiParaQuemTemMaiorRestoMesmoComIdentificadorMaior() {
        // Arrange: 3 x 0,335 = 1,005 -> linha de 1,00 (100 centavos), pesos ana 1 e bia 2
        //   ana: 100 x 1 / 3 = 33, resto 1     bia: 100 x 2 / 3 = 66, resto 2
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "0.335"), "0.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("ana", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 2));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: sobra 1 centavo e ele vai para bia (maior resto), nao para ana
        assertEquals(new BigDecimal("0.33"), valorDoSku(r, "ana", "ARR-0001"));
        assertEquals(new BigDecimal("0.67"), valorDoSku(r, "bia", "ARR-0001"));
    }

    @Test
    public void empateDeRestoDaOCentavoAoMenorIdentificadorEmQualquerOrdem() {
        // Arrange: linha de 1,00 entre tres compradores de peso 1 (33 cada, resto 1 cada);
        // listas enviadas fora da ordem alfabetica
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "0.335"), "0.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("caio", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 1));
        sistema.receberLista("ana", Map.of("ARR-0001", 1));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: o centavo que sobra vai para ana (menor identificador)
        assertEquals(new BigDecimal("0.34"), valorDoSku(r, "ana", "ARR-0001"));
        assertEquals(new BigDecimal("0.33"), valorDoSku(r, "bia", "ARR-0001"));
        assertEquals(new BigDecimal("0.33"), valorDoSku(r, "caio", "ARR-0001"));
    }

    @Test
    public void somaDosValoresDeCadaSkuEExatamenteALinhaDoLote() {
        // Arrange:
        //   ARR-0001: 3 x 0,335 = 1,005 -> 1,00 (ana, bia e caio com 1 cada)
        //   FEI-0001: 7 x 0,333 = 2,331 -> 2,33 (ana com 2, caio com 5)
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "0.335", "FEI-0001", "0.333"), "0.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("ana", Map.of("ARR-0001", 1, "FEI-0001", 2));
        sistema.receberLista("bia", Map.of("ARR-0001", 1));
        sistema.receberLista("caio", Map.of("ARR-0001", 1, "FEI-0001", 5));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert
        Map<String, BigDecimal> somaPorSku = new HashMap<>();
        for (Pedido p : r.getPedidos()) {
            for (Map.Entry<String, BigDecimal> valor : p.getValoresPorSku().entrySet()) {
                somaPorSku.merge(valor.getKey(), valor.getValue(), BigDecimal::add);
            }
        }
        assertEquals(new BigDecimal("1.00"), somaPorSku.get("ARR-0001"));
        assertEquals(new BigDecimal("2.33"), somaPorSku.get("FEI-0001"));
    }

    // ---------- RN-07: frete ----------

    @Test
    public void freteERepartidoProporcionalAoSubtotal() {
        // Arrange: subtotais ana 1,00 e bia 2,00; frete 1,00 (100 centavos)
        //   ana: 100 x 100 / 300 = 33, resto 100     bia: 100 x 200 / 300 = 66, resto 200
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "1.00"), "1.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("ana", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 2));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: bia paga o dobro do frete de ana e leva o centavo que sobra
        assertEquals(new BigDecimal("0.33"), pedidoDe(r, "ana").getFrete());
        assertEquals(new BigDecimal("0.67"), pedidoDe(r, "bia").getFrete());
        assertEquals(new BigDecimal("1.33"), pedidoDe(r, "ana").getTotal());
        assertEquals(new BigDecimal("2.67"), pedidoDe(r, "bia").getTotal());
    }

    @Test
    public void empateDeRestoNoFreteDaOCentavoAoMenorIdentificador() {
        // Arrange: tres subtotais de 1,00 e frete de 1,00 (33 cada, resto igual);
        // listas enviadas fora da ordem alfabetica
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "1.00"), "1.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("caio", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 1));
        sistema.receberLista("ana", Map.of("ARR-0001", 1));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert
        assertEquals(new BigDecimal("0.34"), pedidoDe(r, "ana").getFrete());
        assertEquals(new BigDecimal("0.33"), pedidoDe(r, "bia").getFrete());
        assertEquals(new BigDecimal("0.33"), pedidoDe(r, "caio").getFrete());
    }

    @Test
    public void somaDosTotaisDosPedidosEExatamenteOTotalDoLote() {
        // Arrange: linhas 1,00 (ARR-0001) e 2,33 (FEI-0001), frete 1,00
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "0.335", "FEI-0001", "0.333"), "1.00");
        SistemaCompras sistema = sistemaCom(alfa);
        sistema.receberLista("ana", Map.of("ARR-0001", 1, "FEI-0001", 2));
        sistema.receberLista("bia", Map.of("ARR-0001", 1));
        sistema.receberLista("caio", Map.of("ARR-0001", 1, "FEI-0001", 5));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: 1,00 + 2,33 + 1,00 = 4,33, sem criar nem perder centavo
        BigDecimal somaDosTotais = BigDecimal.ZERO.setScale(2);
        for (Pedido p : r.getPedidos()) {
            somaDosTotais = somaDosTotais.add(p.getTotal());
        }
        assertEquals(new BigDecimal("4.33"), r.getTotalLote());
        assertEquals(r.getTotalLote(), somaDosTotais);
    }

    // ---------- Blindagem do pacote 5: testes de ataque ----------

    @Test
    public void mercadoQueMudaOFreteDepoisDaCotacaoNaoQuebraASomaExata() {
        // Arrange: o total do lote usa o frete da cotacao (1,00); se o sistema pedir
        // o frete de novo, o mercado devolve 5,00
        SistemaCompras sistema = sistemaCom(new MercadoQueMudaOFrete());
        sistema.receberLista("ana", Map.of("ARR-0001", 1));
        sistema.receberLista("bia", Map.of("ARR-0001", 2));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert: 3,00 + 1,00 = 4,00, e o frete repartido e o mesmo 1,00
        BigDecimal somaDosTotais = BigDecimal.ZERO.setScale(2);
        for (Pedido p : r.getPedidos()) {
            somaDosTotais = somaDosTotais.add(p.getTotal());
        }
        assertEquals(new BigDecimal("4.00"), r.getTotalLote());
        assertEquals(r.getTotalLote(), somaDosTotais);
    }

    @Test
    public void loteDeValorAltoERepartidoSemEstouroNemCentavoPerdido() {
        // Arrange: linha 999 x 9.999.999,99 = 9.989.999.990,01 e frete 9.999.999,99;
        // no frete, centavos x subtotal em centavos passa de 10^20 (estouraria um long)
        Mercado caro = new MercadoFixo("Caro", precos("ARR-0001", "9999999.99"), "9999999.99");
        SistemaCompras sistema = sistemaCom(caro);
        sistema.receberLista("ana", Map.of("ARR-0001", 333));
        sistema.receberLista("bia", Map.of("ARR-0001", 333));
        sistema.receberLista("caio", Map.of("ARR-0001", 333));

        // Act
        ResultadoRodada r = sistema.fecharRodada();

        // Assert
        BigDecimal somaDosTotais = BigDecimal.ZERO.setScale(2);
        for (Pedido p : r.getPedidos()) {
            somaDosTotais = somaDosTotais.add(p.getTotal());
        }
        assertEquals(new BigDecimal("9999999990.00"), r.getTotalLote());
        assertEquals(r.getTotalLote(), somaDosTotais);
    }

    @Test
    public void repartirValorComMaisDeDuasCasasFalhaCedoComExcecaoClara() {
        // Arrange: pre-condicao violada (valor ainda nao arredondado)
        Map<String, BigInteger> pesos = Map.of("ana", BigInteger.ONE);

        try {
            // Act
            Fracionamento.repartir(new BigDecimal("1.005"), pesos);
            fail("deveria rejeitar valor fora da escala de dinheiro");
        } catch (IllegalArgumentException esperado) {
            // Assert
            assertEquals("valor a repartir deve ter 2 casas e nao ser negativo", esperado.getMessage());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void repartirValorNegativoFalhaCedo() {
        Fracionamento.repartir(new BigDecimal("-1.00"), Map.of("ana", BigInteger.ONE));
    }

    @Test(expected = IllegalArgumentException.class)
    public void repartirSemNenhumPesoPositivoFalhaCedo() {
        Fracionamento.repartir(new BigDecimal("1.00"), Map.of("ana", BigInteger.ZERO));
    }

    @Test(expected = IllegalArgumentException.class)
    public void repartirComPesoNegativoFalhaCedo() {
        // sem a pre-condicao, ana ficaria com -1,00 e bia com 2,00 e a soma ainda "fecharia"
        Fracionamento.repartir(new BigDecimal("1.00"), Map.of("ana", BigInteger.ONE.negate(), "bia", BigInteger.TWO));
    }
}
