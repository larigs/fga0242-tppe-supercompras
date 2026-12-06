package supercompras;

import java.math.BigDecimal;
import java.util.*;
import java.util.logging.Logger;

/**
 * Compras coletivas de supermercado: recebe as listas (barricada da entrada) e,
 * ao fechar a rodada, agrupa o lote, cota, compra com fail-over, fraciona e grava.
 */
public class SistemaCompras {
    private final List<Mercado> mercados;
    private final PedidoRepositorio repo;
    /** Listas pendentes da rodada. Guardada pela propria trava (synchronized (listas)). */
    private final Map<String, Map<String, Integer>> listas = new LinkedHashMap<>();
    private static final String MSG_LISTA_DUPLICADA = "lista já enviada nesta rodada";
    private static final Logger LOG = Logger.getLogger(SistemaCompras.class.getName());
    /** RN-04: menor preco unitario aceito na cotacao. */
    private static final BigDecimal PRECO_MINIMO = new BigDecimal("0.01");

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
        return String.valueOf(textoExterno).replaceAll("[\\p{Cntrl}\\u0085\\u2028\\u2029]", " ");
    }

    /**
     * Copia defensiva imediata dos precos (RN-04, RN-08): so os SKUs do lote, num
     * mapa imutavel. O que o mercado fizer depois no proprio mapa nao tem efeito, e
     * a compra recebe exatamente esta copia.
     *
     * @throws IllegalArgumentException se falta preco para algum SKU do lote ou se
     *         algum preco e menor que 0,01 (RN-04)
     */
    private static Map<String, BigDecimal> copiarPrecos(Map<String, Integer> lote, Map<String, BigDecimal> precos) {
        Map<String, BigDecimal> copia = new TreeMap<>();
        for (String sku : lote.keySet()) {
            BigDecimal preco = precos.get(sku);
            if (preco == null) {
                throw new IllegalArgumentException("cotacao sem preco para um SKU do lote");
            }
            if (preco.compareTo(PRECO_MINIMO) < 0) {
                throw new IllegalArgumentException("cotacao com preco abaixo de 0,01");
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
        Map<String, Map<String, Integer>> pendentes = listasPendentes();
        Map<String, Integer> lote = agruparLote(pendentes);
        Compra compra = comprar(lote, cotar(lote));
        // RN-10: compra confirmada encerra a rodada. Consome as listas ja, antes de gravar:
        // se o banco falhar, uma nova chamada nao pode comprar o mesmo lote de novo
        consumir(pendentes);
        Cotacao vendeu = compra.cotacao();
        String protocolo = compra.protocolo();
        Fracao fracao = fracionar(pendentes, lote, vendeu);
        Map<String, Map<String, BigDecimal>> valoresPorComprador = fracao.valores();
        Map<String, BigDecimal> subtotais = fracao.subtotais();
        Map<String, BigDecimal> fretes = fracao.fretes();
        List<Pedido> pedidos = new ArrayList<>();
        // monta um pedido por comprador
        for (String c : pendentes.keySet()) {
            pedidos.add(montarPedido(c, pendentes.get(c), vendeu, protocolo,
                    valoresPorComprador.get(c), subtotais.get(c), fretes.get(c)));
        }
        pedidos.sort(Comparator.comparing(Pedido::getCompradorId));
        gravar(pedidos, vendeu.nome(), protocolo);
        // RN-12: o repositorio fica com os originais; quem chamou recebe copias
        List<Pedido> entregues = new ArrayList<>();
        for (Pedido p : pedidos) {
            entregues.add(copiar(p));
        }
        return new ResultadoRodada(vendeu.nome(), protocolo, vendeu.total(), entregues);
    }

    private static Pedido copiar(Pedido o) {
        Pedido c = new Pedido();
        c.setId(o.getId());
        c.setCompradorId(o.getCompradorId());
        c.setMercado(o.getMercado());
        c.setProtocolo(o.getProtocolo());
        c.setItens(o.getItens());
        c.setValoresPorSku(o.getValoresPorSku());
        c.setSubtotal(o.getSubtotal());
        c.setFrete(o.getFrete());
        c.setTotal(o.getTotal());
        c.congelar();
        return c;
    }

    /** O que o fracionamento (RN-07) devolve para cada comprador: valores por SKU, subtotal e frete. */
    private record Fracao(Map<String, Map<String, BigDecimal>> valores, Map<String, BigDecimal> subtotais,
            Map<String, BigDecimal> fretes) {
    }

    /**
     * RN-07: fraciona o lote entre os compradores pelo maior resto. O frete e o mesmo da
     * cotacao que entrou no total do lote: pedir de novo ao mercado poderia trazer outro
     * valor e quebrar a soma exata.
     */
    private static Fracao fracionar(Map<String, Map<String, Integer>> pendentes, Map<String, Integer> lote,
            Cotacao vendeu) {
        Map<String, Map<String, BigDecimal>> valores = Fracionamento.valoresPorSku(pendentes, lote, vendeu.precos());
        Map<String, BigDecimal> subtotais = Fracionamento.subtotais(valores);
        Map<String, BigDecimal> fretes = Fracionamento.fretes(vendeu.frete(), subtotais);
        return new Fracao(valores, subtotais, fretes);
    }

    /** Monta o pedido de um comprador a partir do que o fracionamento (RN-07) devolveu para ele. */
    private static Pedido montarPedido(String comprador, Map<String, Integer> itens, Cotacao vendeu,
            String protocolo, Map<String, BigDecimal> valores, BigDecimal subtotal, BigDecimal frete) {
        Pedido p = new Pedido();
        p.setId(protocolo + "-" + comprador);
        p.setCompradorId(comprador);
        p.setMercado(vendeu.nome());
        p.setProtocolo(protocolo);
        p.setItens(itens);
        p.setValoresPorSku(valores);
        p.setSubtotal(subtotal);
        p.setFrete(frete);
        p.setTotal(subtotal.add(frete));
        // RN-12: quem recebe o pedido nao altera os itens nem os valores
        p.congelar();
        return p;
    }

    /** Compra confirmada: a cotacao de quem vendeu e o protocolo devolvido. */
    private record Compra(Cotacao cotacao, String protocolo) {
    }

    /**
     * Copia das listas pendentes, em ordem crescente de comprador, tirada sob a
     * trava de receberLista. A rodada inteira trabalha sobre esta copia.
     *
     * @throws IllegalStateException se nao ha listas pendentes (RN-10). Pre-condicao
     *         sobre o ESTADO do objeto, nao sobre um argumento.
     */
    private Map<String, Map<String, Integer>> listasPendentes() {
        synchronized (listas) {
            if (listas.isEmpty()) {
                throw new IllegalStateException("nao ha listas pendentes para fechar a rodada");
            }
            return new TreeMap<>(listas);
        }
    }

    /** RN-03: soma por SKU de todas as listas. Imutavel: vai para sistemas externos. */
    private static Map<String, Integer> agruparLote(Map<String, Map<String, Integer>> pendentes) {
        Map<String, Integer> lote = new TreeMap<>();
        for (Map<String, Integer> lista : pendentes.values()) {
            for (Map.Entry<String, Integer> item : lista.entrySet()) {
                lote.merge(item.getKey(), item.getValue(), Integer::sum);
            }
        }
        return Collections.unmodifiableMap(lote);
    }

    /**
     * Pede cotacao a cada mercado (uma vez por instancia) e devolve as validas, da
     * mais barata para a mais cara (RN-05, RN-06).
     *
     * @throws SemCotacaoValidaException se nenhum mercado cotou (RN-08)
     */
    private List<Cotacao> cotar(Map<String, Integer> lote) {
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
                if (nome == null || nome.isBlank()) {
                    throw new IllegalArgumentException("mercado sem nome");
                }
                Map<String, BigDecimal> precos = copiarPrecos(lote, m.cotarPrecosUnitarios(lote));
                BigDecimal frete = m.frete(lote);
                if (frete == null || frete.signum() < 0) {
                    throw new IllegalArgumentException("frete nulo ou negativo");
                }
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
        return cotacoes;
    }

    /**
     * RN-08: fail-over da mais barata para a mais cara; para na primeira compra
     * aceita. Falha = MercadoIndisponivelException, RuntimeException ou protocolo
     * nulo/em branco. Error nao e capturado: problema da JVM nao e "mercado ruim".
     *
     * @throws CompraNaoRealizadaException se nenhum mercado aceitou; as listas nao
     *         foram tocadas e continuam pendentes para uma nova tentativa
     */
    private static Compra comprar(Map<String, Integer> lote, List<Cotacao> cotacoes) {
        for (Cotacao cotacao : cotacoes) {
            String protocolo;
            try {
                protocolo = cotacao.mercado().comprar(lote, cotacao.precos());
            } catch (MercadoIndisponivelException | RuntimeException falha) {
                LOG.warning("Compra recusada pelo mercado " + umaLinha(cotacao.nome())
                        + " (" + falha.getClass().getSimpleName() + ")");
                continue;
            }
            if (protocolo != null && !protocolo.isBlank()) {
                return new Compra(cotacao, protocolo);
            }
            LOG.warning("Compra recusada pelo mercado " + umaLinha(cotacao.nome()) + " (protocolo vazio)");
        }
        throw new CompraNaoRealizadaException("nenhum mercado com cotacao valida aceitou a compra");
    }

    /** Remove so as listas desta rodada: quem enviou durante a compra fica para a proxima. */
    private void consumir(Map<String, Map<String, Integer>> pendentes) {
        synchronized (listas) {
            listas.keySet().removeAll(pendentes.keySet());
        }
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
