package supercompras;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * Pacote 4: dinheiro (RN-05, RN-06 e RN-09). Cada teste monta mercados com
 * precos e frete fixos e confere o total e o vencedor de uma rodada.
 */
public class DinheiroTest {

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

    private static ResultadoRodada rodada(Map<String, Integer> lista, Mercado... mercados) {
        SistemaCompras sistema = new SistemaCompras(List.of(mercados), new RepositorioEmMemoria());
        sistema.receberLista("ana", lista);
        return sistema.fecharRodada();
    }

    // ---------- RN-05: total de um mercado ----------

    @Test
    public void totalArredondaCadaLinhaEOFreteComHalfEven() {
        // Arrange: 3 x 0,335 = 1,005 -> 1,00 (HALF_EVEN); frete 1,015 -> 1,02 (HALF_EVEN)
        Mercado unico = new MercadoFixo("Alfa", precos("ARR-0001", "0.335"), "1.015");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 3), unico);

        // Assert: 1,00 + 1,02 = 2,02 (escala 2)
        assertEquals(new BigDecimal("2.02"), r.getTotalLote());
    }

    @Test
    public void freteEntraNoTotalQueEscolheOVencedor() {
        // Arrange: Alfa tem produto mais barato, mas frete caro (1,00 + 5,00 = 6,00);
        // Beta cobra 2,00 sem frete (2,00 + 0,00 = 2,00)
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "1.00"), "5.00");
        Mercado beta = new MercadoFixo("Beta", precos("ARR-0001", "2.00"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 1), alfa, beta);

        // Assert
        assertEquals("Beta", r.getMercadoVencedor());
        assertEquals(new BigDecimal("2.00"), r.getTotalLote());
    }

    @Test
    public void vencedorUsaOTotalArredondadoLinhaALinhaENaoASomaCrua() {
        // Arrange:
        //   Alfa: 1,005 + 1,005 -> linha a linha 1,00 + 1,00 = 2,00 (soma crua 2,010)
        //   Beta: 1,006 + 1,000 -> linha a linha 1,01 + 1,00 = 2,01 (soma crua 2,006)
        // Pela soma crua Beta pareceria mais barato; pela RN-05 vence Alfa.
        Mercado beta = new MercadoFixo("Beta", precos("ARR-0001", "1.006", "FEI-0001", "1.000"), "0.00");
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "1.005", "FEI-0001", "1.005"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 1, "FEI-0001", 1), beta, alfa);

        // Assert
        assertEquals("Alfa", r.getMercadoVencedor());
        assertEquals(new BigDecimal("2.00"), r.getTotalLote());
    }

    // ---------- RN-06: desempate ----------

    @Test
    public void empateNoTotalVenceOMenorNomeMesmoInformadoDepois() {
        // Arrange: mesmo total (5,00 + 1,00 = 6,00); Beta vem antes na lista de mercados
        Mercado beta = new MercadoFixo("Beta", precos("ARR-0001", "5.00"), "1.00");
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "5.00"), "1.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 1), beta, alfa);

        // Assert
        assertEquals("Alfa", r.getMercadoVencedor());
    }

    @Test
    public void empateSoDepoisDeArredondarTambemUsaONome() {
        // Arrange: precos crus diferentes, mas iguais depois do arredondamento da RN-05
        //   Zeta: 1,004 -> 1,00     Gama: 0,996 -> 1,00   (total 1,00 para os dois)
        Mercado zeta = new MercadoFixo("Zeta", precos("ARR-0001", "1.004"), "0.00");
        Mercado gama = new MercadoFixo("Gama", precos("ARR-0001", "0.996"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 1), zeta, gama);

        // Assert
        assertEquals("Gama", r.getMercadoVencedor());
    }

    // ---------- RN-09: valores e formato do resultado ----------

    private static ResultadoRodada rodadaComTresCompradores() {
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "2.00", "FEI-0001", "3.00"), "6.00");
        SistemaCompras sistema = new SistemaCompras(List.of(alfa), new RepositorioEmMemoria());
        // enviados fora da ordem alfabetica
        sistema.receberLista("caio", Map.of("ARR-0001", 1));
        sistema.receberLista("ana", Map.of("ARR-0001", 2, "FEI-0001", 1));
        sistema.receberLista("bia", Map.of("FEI-0001", 3));
        return sistema.fecharRodada();
    }

    @Test
    public void pedidosVemOrdenadosPorComprador() {
        // Act
        ResultadoRodada r = rodadaComTresCompradores();

        // Assert
        List<String> ordem = new ArrayList<>();
        for (Pedido p : r.getPedidos()) {
            ordem.add(p.getCompradorId());
        }
        assertEquals(List.of("ana", "bia", "caio"), ordem);
    }

    @Test
    public void idDoPedidoEProtocoloHifenComprador() {
        // Act
        ResultadoRodada r = rodadaComTresCompradores();

        // Assert
        for (Pedido p : r.getPedidos()) {
            assertEquals("PROT-Alfa-" + p.getCompradorId(), p.getId());
        }
    }

    @Test
    public void todoValorMonetarioTemEscalaExatamenteDois() {
        // Act: precos e frete redondos (2,00 / 3,00 / 6,00) sao os que o legado
        // devolvia com escala 1 (ex.: 2.0)
        ResultadoRodada r = rodadaComTresCompradores();

        // Assert
        assertEquals(2, r.getTotalLote().scale());
        for (Pedido p : r.getPedidos()) {
            for (BigDecimal valor : p.getValoresPorSku().values()) {
                assertEquals(2, valor.scale());
            }
            assertEquals(2, p.getSubtotal().scale());
            assertEquals(2, p.getFrete().scale());
            assertEquals(2, p.getTotal().scale());
        }
    }

    @Test
    public void subtotalESomaDosValoresETotalESubtotalMaisFrete() {
        // Act
        ResultadoRodada r = rodadaComTresCompradores();

        // Assert
        for (Pedido p : r.getPedidos()) {
            BigDecimal soma = BigDecimal.ZERO.setScale(2);
            for (BigDecimal valor : p.getValoresPorSku().values()) {
                soma = soma.add(valor);
            }
            assertEquals(soma, p.getSubtotal());
            assertEquals(p.getSubtotal().add(p.getFrete()), p.getTotal());
        }
    }

    @Test
    public void totalDoLoteEOTotalDoVencedorPelaRn05() {
        // Act: lote = 3 x 2,00 + 4 x 3,00 = 18,00; frete 6,00
        ResultadoRodada r = rodadaComTresCompradores();

        // Assert
        assertEquals(new BigDecimal("24.00"), r.getTotalLote());
    }

    // ---------- Blindagem do pacote 4: testes de ataque ----------

    @Test
    public void loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato() {
        // Arrange: 999 x 9.999.999,99 = 9.989.999.990,01 (acima do antigo 999999999)
        Mercado caro = new MercadoFixo("Caro", precos("ARR-0001", "9999999.99"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 999), caro);

        // Assert
        assertEquals("Caro", r.getMercadoVencedor());
        assertEquals(new BigDecimal("9989999990.01"), r.getTotalLote());
    }

    @Test
    public void precoComMuitasCasasNaoPerdePrecisao() {
        // Arrange: 3 x 0,33500000000000000001 = 1,00500000000000000003 -> 1,01
        // (em double o preco vira 0,335 e o HALF_EVEN daria 1,00)
        Mercado alfa = new MercadoFixo("Alfa", precos("ARR-0001", "0.33500000000000000001"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 3), alfa);

        // Assert
        assertEquals(new BigDecimal("1.01"), r.getTotalLote());
    }

    @Test
    public void mercadoSemUmDosItensNaoVenceMesmoParecendoMaisBarato() {
        // Arrange: Barato nao tem FEI-0001; se a ausencia contasse como zero, ele venceria
        Mercado barato = new MercadoFixo("Barato", precos("ARR-0001", "1.00"), "0.00");
        Mercado completo = new MercadoFixo("Completo", precos("ARR-0001", "2.00", "FEI-0001", "2.00"), "0.00");

        // Act
        ResultadoRodada r = rodada(Map.of("ARR-0001", 1, "FEI-0001", 1), barato, completo);

        // Assert
        assertEquals("Completo", r.getMercadoVencedor());
    }

    @Test
    public void calcularComPrecoAusenteFalhaCedoComExcecaoClara() {
        // Arrange: pre-condicao violada (o SKU do lote nao tem preco)
        Map<String, Integer> lote = Map.of("ARR-0001", 1);

        try {
            // Act
            TotalMercado.calcular(lote, precos(), new BigDecimal("1.00"));
            fail("deveria rejeitar preco ausente");
        } catch (IllegalArgumentException esperado) {
            // Assert
            assertEquals("cotacao sem preco para ARR-0001", esperado.getMessage());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void calcularComFreteNuloFalhaCedo() {
        TotalMercado.calcular(Map.of("ARR-0001", 1), precos("ARR-0001", "1.00"), null);
    }
}
