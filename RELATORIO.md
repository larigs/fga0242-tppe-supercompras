# Relatório do grupo: Compras Coletivas de Supermercado

## Pacote 2 (Entrada: RN-01 e RN-02)

### Arquitetura da entrada
Antes: `SistemaCompras.receberLista` tinha uma defesa (`if (itens == null) return`), um `System.out.println` da entrada bruta e guardava a referência do mapa do chamador. Depois: `receberLista` é a barricada; `ValidadorEntrada` (regras RN-01/RN-02), `ListaDeCompras` (lista imutável, só nasce da fábrica `de(Map)`) e `rejeitar(categoria)` (log WARNING e exceção em um só ponto). Dentro da barricada nenhum método revalida.

### Smells e refatorações
| # | Smell | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|
| 1 | Responsabilidades misturadas, número mágico (3, 30) | Extract Class, Replace Magic Number with Constant | `EntradaTest` (RN-01) | 26139e9 |
| 2 | Método longo no laço de validação | Extract Method (`skuValido`, `quantidadeValida`) | testes de SKU e quantidade | 66b5988 |
| 3 | Duplicação do try/catch com log | Extract Method (`rejeitar`) | `cadaRejeicaoRegistraPeloMenosUmWarning` | 2340259 |
| 4 | Obsessão por primitivos, coleção exposta | Replace Primitive with Object, Encapsulate Collection (`ListaDeCompras`) | `listaGuardadaEImutavelParaQuemRecebeOLote` | 8151e91 |
| 5 | Logging com `System.out` | Replace Print with Logger | `listaAceitaNaoGeraWarningNemEscreveNoConsole` | f563f5a |

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Barricada, fail fast | `receberLista` | entrada inválida | classes de ataque a comprador, SKU, quantidade | validação em toda chamada |
| `matches` e `[0-9]` | `ValidadorEntrada` | `\n` no fim, dígitos Unicode | `rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio`, `rejeitaCompradorComLetrasEDigitosDeOutrosAlfabetos` | nenhum |
| Cópia defensiva em snapshot único antes de validar | `ValidadorEntrada.copiar` | TOCTOU, mapa hostil | `mapaAlteradoEmOutraThreadNuncaGuardaItemInvalido`, `mapaQueMente...`, `mapaEnorme...` | uma cópia de até 20 itens |
| Imutabilidade | `ListaDeCompras` | alteração do que foi guardado | `listaGuardadaEImutavelParaQuemRecebeOLote` | nenhum |
| Mensagem sem o valor e log em uma linha | `rejeitar` | vazamento, log injection | testes de mensagem e de log | nenhum |
| `synchronized` só em checar e gravar | `receberLista` | check-then-act | `duasThreadsDoMesmoCompradorExatamenteUmaListaEAceita` | lock curto |

### Onde não aplicamos defesa
Não revalidamos dentro de `ListaDeCompras` nem de `fecharRodada` (barricada); não capturamos `Error`; não logamos a entrada para depuração.

### Decisões e limitações
RuntimeException ao iterar o mapa vira `EntradaInvalidaException` (decisão a confirmar). `fecharRodada` não é sincronizado com `receberLista` (ciclo da rodada é do pacote 6). Teste de `fecharRodada` sem listas (RN-10) está `@Ignore` até o pacote 6.

## Pacote 4 (Dinheiro: RN-05, RN-06 e RN-09)

### Arquitetura do dinheiro
Antes: `SistemaCompras.fecharRodada` somava preços em `double`, ignorava o frete na escolha do vencedor, começava a busca com `double melhorTotal = 999999999`, arredondava com `Math.round(v * 100) / 100.0` e criava os valores com `BigDecimal.valueOf(double)` (escala 1 em `2.0`). Depois: `TotalMercado` (classe de pacote, fora do contrato) concentra a regra de dinheiro: `arredondar` (2 casas, `HALF_EVEN`), `calcular(lote, precos, frete)` (RN-05, linha a linha mais frete) e `ehMelhor` (RN-05 e RN-06, menor total e, no empate, menor `nome()`). `fecharRodada` só chama esses métodos; os pedidos são montados em `BigDecimal` escala 2 e `getPedidos()` sai ordenada por `compradorId`.

### Smells e refatorações
| # | Smell | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|
| 1 | Obsessão por primitivos (dinheiro em `double`) | Replace Primitive with Object (`BigDecimal` com escala 2), Extract Class (`TotalMercado`) | `totalArredondaCadaLinhaEOFreteComHalfEven`, `todoValorMonetarioTemEscalaExatamenteDois` | c94121c, eb7e24c |
| 2 | Número mágico (`999999999`, `100`, `100.0`) | Replace Magic Number with Constant (`CASAS_DE_DINHEIRO`); o "maior total possível" virou "ainda não há vencedor" | `loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato` | c94121c, 5b71a9b |
| 3 | Código morto (acumulador `double totalLote`) | Remove Dead Code | testes da RN-05 | 9e89b5a |
| 4 | Condicional complexa (total menor ou empate com nome menor) | Decompose Conditional (`TotalMercado.ehMelhor`) | `empateNoTotalVenceOMenorNomeMesmoInformadoDepois`, `empateSoDepoisDeArredondarTambemUsaONome` | c245f1a |

### TDD
| Regra | Teste(s) | Vermelho (`test:`) | Verde (`feat:`) | Refatoração |
|---|---|---|---|---|
| RN-05 | `totalArredondaCadaLinhaEOFreteComHalfEven`, `freteEntraNoTotalQueEscolheOVencedor`, `vencedorUsaOTotalArredondadoLinhaALinhaENaoASomaCrua` | d661dec | c94121c | 9e89b5a |
| RN-06 | `empateNoTotalVenceOMenorNomeMesmoInformadoDepois`, `empateSoDepoisDeArredondarTambemUsaONome` | c1ec291 | 6921f83 | c245f1a |
| RN-09 | `pedidosVemOrdenadosPorComprador`, `idDoPedidoEProtocoloHifenComprador`, `todoValorMonetarioTemEscalaExatamenteDois`, `subtotalESomaDosValoresETotalESubtotalMaisFrete`, `totalDoLoteEOTotalDoVencedorPelaRn05` | 540a84d | eb7e24c | (não precisou) |

Na RN-09, `idDoPedidoEProtocoloHifenComprador` e `totalDoLoteEOTotalDoVencedorPelaRn05` já passavam no commit vermelho: ficam como testes de caracterização.

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| `BigDecimal` e arredondamento linha a linha | `TotalMercado.calcular` | preço com muitas casas, lote de valor alto | `precoComMuitasCasasNaoPerdePrecisao`, `loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato` | contas mais lentas que `double`, irrelevante no tamanho do lote |
| Pré-condição com falha cedo (`IllegalArgumentException` com mensagem) | `TotalMercado.calcular` | preço ausente, frete nulo | `calcularComPrecoAusenteFalhaCedoComExcecaoClara`, `calcularComFreteNuloFalhaCedo`, `mercadoSemUmDosItensNaoVenceMesmoParecendoMaisBarato` | um `if` por linha do lote |
| Asserção de pós-condição (escala 2) | `TotalMercado.calcular` | erro interno de escala | coberta pelos testes da RN-05 rodando com `-ea` | nenhum em produção (assert desligado por padrão) |

### Onde não aplicamos defesa
Não revalidamos preço mínimo (0,01), frete negativo nem nome do mercado em `TotalMercado`: isso é a validação da cotação (RN-04, pacote 3), e repetir a checagem em duas camadas só esconderia de quem é a regra. `ehMelhor` não checa nulos: só é chamado com totais já calculados. A pós-condição usa `assert` e não exceção, porque falhar nela é bug do próprio método, não entrada ruim.

### Decisões e limitações
O frete ainda é dividido em partes iguais entre os compradores (comportamento do legado convertido para `BigDecimal`); o método do maior resto é a RN-07 (pacote 5), então a soma dos totais dos pedidos pode diferir do `totalLote` em centavos até a RN-07 entrar. O frete é pedido ao mercado dentro do laço de cotação e de novo depois da compra; quando o pacote 3 guardar a cotação validada (preços e frete), o segundo pedido deve sair.
