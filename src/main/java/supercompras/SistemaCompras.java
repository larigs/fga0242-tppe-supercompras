package supercompras;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    public List<Mercado> mercados;
    public PedidoRepositorio repo;
    public Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    static int contador = 0;
    private static final String MSG_LISTA_DUPLICADA = "lista já enviada nesta rodada";
    private static final Logger LOG = Logger.getLogger(SistemaCompras.class.getName());

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        this.mercados = mercados;
        this.repo = repo;
    }

    // recebe a lista de um comprador
    public void receberLista(String compradorId, Map<String, Integer> itens) {
        ListaDeCompras lista;
        try {
            ValidadorEntrada.validarComprador(compradorId);
            // snapshot ANTES de validar: o que se valida e o que se guarda e a mesma copia
            lista = ListaDeCompras.de(itens);
        } catch (EntradaInvalidaException invalida) {
            throw rejeitar(invalida.getMessage());
        }
        // check-then-act atomico: a validacao (cara) fica fora do lock; so a
        // checagem de duplicidade e a gravacao sao serializadas
        synchronized (listas) {
            if (listas.containsKey(compradorId)) {
                throw rejeitar(MSG_LISTA_DUPLICADA);
            }
            listas.put(compradorId, lista.itens());
        }
    }

    /**
     * Ponto unico de rejeicao: registra em log e devolve a excecao a lancar.
     * Recebe so a categoria generica, nunca a entrada bruta.
     */
    private EntradaInvalidaException rejeitar(String categoria) {
        LOG.warning("Entrada rejeitada: " + categoria);
        return new EntradaInvalidaException(categoria);
    }

    // fecha a rodada: cota, compra e divide
    public ResultadoRodada fecharRodada() {
        // pre-condicao sobre o ESTADO do objeto (nao sobre argumento): sem listas nao ha rodada
        synchronized (listas) {
            if (listas.isEmpty()) {
                throw new IllegalStateException("nao ha listas pendentes para fechar a rodada");
            }
        }
        contador++;
        // junta todas as listas
        Map<String, Integer> lote = new TreeMap<>();
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            for (String sku : l.keySet()) {
                if (lote.containsKey(sku)) {
                    lote.put(sku, lote.get(sku) + l.get(sku));
                } else {
                    lote.put(sku, l.get(sku));
                }
            }
        }
        // pede cotacao pra todo mundo
        Mercado vencedor = null;
        BigDecimal melhorTotal = null;
        Map<String, BigDecimal> melhorPrecos = null;
        BigDecimal melhorFrete = null;
        for (Mercado m : mercados) {
            BigDecimal total;
            Map<String, BigDecimal> precos = null;
            BigDecimal frete;
            try {
                precos = m.cotarPrecosUnitarios(lote);
                frete = m.frete(lote);
                total = TotalMercado.calcular(lote, precos, frete);
            } catch (Throwable t) {
                System.out.println("erro no mercado " + m.nome());
                continue;
            }
            if (vencedor == null || TotalMercado.ehMelhor(total, m.nome(), melhorTotal, vencedor.nome())) {
                melhorTotal = total;
                vencedor = m;
                melhorPrecos = precos;
                melhorFrete = frete;
            }
        }
        // compra
        String protocolo = null;
        try {
            protocolo = vencedor.comprar(lote, melhorPrecos);
        } catch (Exception e) {
            e.printStackTrace();
        }
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = vencedor.nome();
        r.protocolo = protocolo;
        // RN-07: fraciona o lote entre os compradores pelo maior resto. O frete e o
        // mesmo da cotacao que entrou no total do lote: pedir de novo ao mercado
        // poderia trazer outro valor e quebrar a soma exata.
        Map<String, Map<String, BigDecimal>> valoresPorComprador = Fracionamento.valoresPorSku(listas, lote, melhorPrecos);
        Map<String, BigDecimal> subtotais = Fracionamento.subtotais(valoresPorComprador);
        Map<String, BigDecimal> fretes = Fracionamento.fretes(melhorFrete, subtotais);
        // monta um pedido por comprador
        for (String c : listas.keySet()) {
            Map<String, Integer> l = listas.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(vencedor.nome());
            p.setProtocolo(protocolo);
            p.setItens(l);
            p.setValoresPorSku(valoresPorComprador.get(c));
            p.setSubtotal(subtotais.get(c));
            p.setFrete(fretes.get(c));
            p.setTotal(subtotais.get(c).add(fretes.get(c)));
            r.pedidos.add(p);
            repo.salvar(p);
        }
        r.pedidos.sort(Comparator.comparing(Pedido::getCompradorId));
        r.totalLote = melhorTotal;
        listas.clear();
        return r;
    }
}
