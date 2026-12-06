package supercompras;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado.
 * (código legado: funciona "na maioria dos casos")
 */
public class SistemaCompras {
    private final List<Mercado> mercados;
    private final PedidoRepositorio repo;
    /** Listas pendentes da rodada. Guardada pela propria trava (synchronized (listas)). */
    private final Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    private static final String MSG_LISTA_DUPLICADA = "lista já enviada nesta rodada";
    private static final Logger LOG = Logger.getLogger(SistemaCompras.class.getName());

    public SistemaCompras(List<Mercado> mercados, PedidoRepositorio repo) {
        // pre-condicoes com falha cedo + copia defensiva: quem criou o sistema nao troca
        // os mercados depois (List.copyOf tambem recusa lista nula ou mercado nulo)
        this.mercados = List.copyOf(mercados);
        this.repo = Objects.requireNonNull(repo, "repositorio");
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

    /**
     * Sanitizacao para log (RN-11): texto vindo de fora (nome do mercado, protocolo)
     * pode trazer quebras de linha para forjar registros. Todo caractere de controle
     * e separador de linha Unicode vira espaco: a mensagem fica em uma linha so.
     */
    private static String umaLinha(String textoExterno) {
        return String.valueOf(textoExterno).replaceAll("[\\p{Cntrl}\\u2028\\u2029]", " ");
    }

    /**
     * Copia defensiva imediata dos precos (RN-04, RN-08): so os SKUs do lote, num
     * mapa imutavel. O que o mercado fizer depois no proprio mapa nao tem efeito, e
     * a compra recebe exatamente esta copia.
     *
     * @throws IllegalArgumentException se falta preco para algum SKU do lote
     */
    private static Map<String, BigDecimal> copiarPrecos(Map<String, Integer> lote, Map<String, BigDecimal> precos) {
        Map<String, BigDecimal> copia = new TreeMap<>();
        for (String sku : lote.keySet()) {
            BigDecimal preco = precos.get(sku);
            if (preco == null) {
                throw new IllegalArgumentException("cotacao sem preco para um SKU do lote");
            }
            copia.put(sku, preco);
        }
        return Collections.unmodifiableMap(copia);
    }

    /**
     * Fecha a rodada: cota, compra, fraciona e grava. synchronized: duas chamadas
     * simultaneas nao podem comprar o mesmo lote duas vezes. receberLista usa outra
     * trava (a de listas) e nao fica bloqueado enquanto os mercados respondem.
     */
    public synchronized ResultadoRodada fecharRodada() {
        // pre-condicao sobre o ESTADO do objeto (nao sobre argumento): sem listas nao ha rodada
        Map<String, Map<String, Integer>> pendentes;
        synchronized (listas) {
            if (listas.isEmpty()) {
                throw new IllegalStateException("nao ha listas pendentes para fechar a rodada");
            }
            // a rodada trabalha sobre esta copia, em ordem crescente de comprador
            pendentes = new TreeMap<>(listas);
        }
        // junta todas as listas
        Map<String, Integer> lote = new TreeMap<>();
        for (String c : pendentes.keySet()) {
            Map<String, Integer> l = pendentes.get(c);
            for (String sku : l.keySet()) {
                if (lote.containsKey(sku)) {
                    lote.put(sku, lote.get(sku) + l.get(sku));
                } else {
                    lote.put(sku, l.get(sku));
                }
            }
        }
        // o lote vai para sistemas externos: imutavel (RN-03, RN-08)
        lote = Collections.unmodifiableMap(lote);
        // pede cotacao pra todo mundo
        List<Cotacao> cotacoes = new ArrayList<>();
        // por identidade: equals/hashCode sao codigo do mercado, que nao e confiavel
        Set<Mercado> jaCotados = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Mercado m : mercados) {
            if (!jaCotados.add(m)) {
                continue; // RN-08: o mesmo mercado nunca e tentado duas vezes
            }
            String nome = null;
            try {
                nome = m.nome();
                Map<String, BigDecimal> precos = copiarPrecos(lote, m.cotarPrecosUnitarios(lote));
                BigDecimal frete = m.frete(lote);
                BigDecimal total = TotalMercado.calcular(lote, precos, frete);
                cotacoes.add(new Cotacao(m, nome, precos, frete, total));
            } catch (MercadoIndisponivelException | RuntimeException falha) {
                // mercado desqualificado; Error nao e capturado (RN-04)
                LOG.warning("Mercado desqualificado na cotacao: " + umaLinha(nome)
                        + " (" + falha.getClass().getSimpleName() + ")");
            }
        }
        if (cotacoes.isEmpty()) {
            throw new SemCotacaoValidaException("nenhum mercado apresentou cotacao valida");
        }
        cotacoes.sort(Cotacao.MAIS_BARATA_PRIMEIRO);
        // RN-08: fail-over da mais barata para a mais cara; para na primeira compra aceita
        Cotacao vendeu = null;
        String protocolo = null;
        for (Cotacao cotacao : cotacoes) {
            try {
                protocolo = cotacao.mercado().comprar(lote, cotacao.precos());
            } catch (MercadoIndisponivelException | RuntimeException falha) {
                // Error nao e capturado: problema da JVM nao e "mercado ruim" e deve propagar
                LOG.warning("Compra recusada pelo mercado " + umaLinha(cotacao.nome())
                        + " (" + falha.getClass().getSimpleName() + ")");
                continue;
            }
            if (protocolo != null && !protocolo.isBlank()) {
                vendeu = cotacao;
                break;
            }
            LOG.warning("Compra recusada pelo mercado " + umaLinha(cotacao.nome()) + " (protocolo vazio)");
        }
        if (vendeu == null) {
            // as listas nao foram tocadas: continuam pendentes para uma nova tentativa
            throw new CompraNaoRealizadaException("nenhum mercado com cotacao valida aceitou a compra");
        }
        // RN-10: compra confirmada encerra a rodada. Consome as listas ja, antes de gravar:
        // se o banco falhar, uma nova chamada nao pode comprar o mesmo lote de novo
        // so as listas desta rodada: quem enviou durante a compra fica para a proxima
        synchronized (listas) {
            listas.keySet().removeAll(pendentes.keySet());
        }
        Map<String, BigDecimal> melhorPrecos = vendeu.precos();
        BigDecimal melhorFrete = vendeu.frete();
        BigDecimal melhorTotal = vendeu.total();
        ResultadoRodada r = new ResultadoRodada();
        r.mercadoVencedor = vendeu.nome();
        r.protocolo = protocolo;
        // RN-07: fraciona o lote entre os compradores pelo maior resto. O frete e o
        // mesmo da cotacao que entrou no total do lote: pedir de novo ao mercado
        // poderia trazer outro valor e quebrar a soma exata.
        Map<String, Map<String, BigDecimal>> valoresPorComprador = Fracionamento.valoresPorSku(pendentes, lote, melhorPrecos);
        Map<String, BigDecimal> subtotais = Fracionamento.subtotais(valoresPorComprador);
        Map<String, BigDecimal> fretes = Fracionamento.fretes(melhorFrete, subtotais);
        // monta um pedido por comprador
        for (String c : pendentes.keySet()) {
            Map<String, Integer> l = pendentes.get(c);
            Pedido p = new Pedido();
            p.setId(protocolo + "-" + c);
            p.setCompradorId(c);
            p.setMercado(vendeu.nome());
            p.setProtocolo(protocolo);
            p.setItens(l);
            p.setValoresPorSku(valoresPorComprador.get(c));
            p.setSubtotal(subtotais.get(c));
            p.setFrete(fretes.get(c));
            p.setTotal(subtotais.get(c).add(fretes.get(c)));
            r.pedidos.add(p);
        }
        r.pedidos.sort(Comparator.comparing(Pedido::getCompradorId));
        r.totalLote = melhorTotal;
        gravar(r.pedidos, vendeu.nome(), protocolo);
        return r;
    }

    /**
     * RN-10: entrega os pedidos ao repositorio um a um, na ordem recebida (crescente
     * de comprador). A falha de um nao impede os demais; ao final, se houve falha,
     * lanca PersistenciaException com protocolo e mercado da compra ja confirmada,
     * para reconciliar. Causa = primeira falha; as demais ficam suprimidas.
     */
    private void gravar(List<Pedido> pedidos, String mercado, String protocolo) {
        PersistenciaException falhou = null;
        for (Pedido pedido : pedidos) {
            try {
                repo.salvar(pedido);
            } catch (RuntimeException falha) { // Error propaga
                if (falhou == null) {
                    falhou = new PersistenciaException("compra confirmada com protocolo " + protocolo
                            + " no mercado " + mercado + ", mas houve falha ao salvar pedidos", falha);
                } else {
                    falhou.addSuppressed(falha);
                }
            }
        }
        if (falhou != null) {
            // a excecao leva o texto literal (para reconciliar); o log, so uma linha
            LOG.severe(umaLinha(falhou.getMessage()));
            throw falhou;
        }
    }
}
