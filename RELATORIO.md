# Relatório do grupo: Compras Coletivas de Supermercado

## Pacote 1 (*Build*, caracterização)

### *Build*

* `build.sh`: Compila o código principal e os testes (Java 17).
* `test.sh`: Compila e executa **todos** os testes de `src/test/java` (classes *Test, via `build.sh`), com asserções habilitadas (-ea).
* `libs/`: Bibliotecas externas em `.jar`, fora dos *commits* por `.gitignore`.

### Base

* **Ponto de partida**: o legado do professor ([ade97c0](https://github.com/larigs/fga0242-tppe-supercompras/commit/ade97c0edb973016033938f16142b5e24b38fd4f), enunciado limpo em [28491cc](https://github.com/larigs/fga0242-tppe-supercompras/commit/28491ccbd57914aca733ffcfef3a28d578ac2400)), sem testes próprios.
* **Resultado**: a rede de segurança é feita de testes de caracterização escritos junto de cada pacote, mais a prova por mutação de que eles conseguem falhar.

### Testes de caracterização

| Área | O que registra do legado | *Commit* | Autoria |
|------|--------------------------|----------|---------|
| Entrada (RN-01) | Comprador de 3 caracteres aceito; fronteiras de 3 e 30 e símbolos permitidos | 95308c7, 09c6c3c | Larissa |
| Entrada (RN-02) | Fronteiras válidas de 1 e 20 itens e de quantidade 1 e 999; SKU válido | 2c1e259, c6114f2, 71b1b1b | Larissa |
| Lista pendente | Segunda lista rejeitada não altera a primeira | 63b58d8 | Larissa |
| Rodada | Reenvio após rodada concluída (fecharRodada já limpava as listas) | 0c5967c | Larissa |
| Rodada | *Caso feliz* completo, dois compradores viram dois pedidos | 2dbf705 | Larissa |
| Entrada hostil | Mapa que "mente" em `entrySet`, `get` e `size`; `Error` propaga | 6254265, a46277e | Larissa e Thiago Tonin |
| Repositório JDBC | Ida e volta, filtro por comprador, esquema idempotente, conexão nunca fechada | b556214 | Victor |
| Compra (RN-08) | Primeira compra aceita encerra e nunca compra de dois mercados | d0aaa55 | João Victor |
| Compra (RN-08) | `Error` na compra propaga | de72a9c | João Victor |

### Prova de que os testes conseguem falhar

Conforme documentado na página [`docs/pacote2-MUTACOES.md`](docs/pacote2-MUTACOES.md) (*commit* [dc9e57e](https://github.com/larigs/fga0242-tppe-supercompras/commit/dc9e57e83aca4a17c37bfc7f1bca8b647c269175)), cada teste que já nascia verde – com sucesso – foi submetido a uma quebra proposital da regra, e o teste alvo ficou vermelho – falho –. A mutação nunca foi *commitada*. Dá para repetir na defesa em cerca de 10 s.

### Dublês

* `ConexaoEspia`: *proxy* do JDK sobre H2. Conta recursos abertos e injeta `SQLException`.
* `PedidoDeTeste`, `RepositorioEmMemoria` e `ContratoDoRepositorio`: os mesmos testes rodam contra o JDBC e contra o dublê.
* `MercadoFalso`: mesmo preço para todo SKU, frete fixo, aceita toda compra e conta quantas recebeu.
* `MercadoForaDoAr`: o mercado hostil que simula indisponibilidade; toda operação lança `MercadoIndisponivelException` e as chamadas são contadas. Outros comportamentos hostis (mapa nulo, nome que falha, frete que muda) ficam como dublês locais de `LoteECotacaoTest` e `FracionamentoTest`.
* `MercadoLento`: espera um tempo antes de cada chamada e delega a outro mercado; se a thread for interrompida, preserva a interrupção e falha com `MercadoIndisponivelException`.
* `MercadoQueAlteraOMapa`: tenta apagar e acrescentar SKUs no mapa de itens que recebe, para provar que o sistema não entrega o mapa que guarda.
* Os quatro ficam em `src/test`, são verificados por `DublesDeMercadoTest` e usados contra o sistema inteiro em `SistemaComDublesTest`.

### *Smells* encontrados no legado e onde foram resolvidos

| # | *Smell* | Onde estava | Refatoração / Correção | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Exposição de estruturas internas | `ResultadoRodada`, pedidos lidos do repositório | Refatoração: *Encapsulate Collection* | `ResultadoImutavelTest`, `listaDevolvidaPelaBusca...` | d3bd411, 00064d1 |
| 2 | Campos públicos | `ResultadoRodada`, `SistemaCompras` | Refatoração: *Encapsulate Field* | `ResultadoDefensivoTest` (parte de `ResultadoRodada`); suíte inteira e `ContratoApiTest`, sem teste alterado (parte de `SistemaCompras`/93426fb) | b9e5f2e (Vermelho) → c3f8a43 (Verde), parte de `ResultadoRodada`; 93426fb (parte de `SistemaCompras`) |
| 3 | Exceções *engolidas* | `PedidoRepositorioJdbc` | **Correção** (muda comportamento, RN-12): `PersistenciaException` com causa | `buscarComBancoForaDoAr...`, `construtorComBancoForaDoAr...`, `salvarDuasVezes...` | adb9669 (Vermelho) → fc65fe7 (Verde) |
| 4 | Método longo | `salvar()`, `buscarPorComprador()` | Refatoração: *Extract Method* | `PedidoRepositorioJdbcTest` (transação, ida e volta) | bb3b207 |
| 5 | Responsabilidades misturadas | `salvar()`, `buscarPorComprador()` | Refatoração: *Extract Method* | `PedidoRepositorioJdbcTest` (transação, ida e volta) | bb3b207 |
| 6 | Constantes mágicas (*strings* literais anônimas de SQL no meio do código) | `PedidoRepositorioJdbc` | Refatoração: *Replace Magic Literal with Symbolic Constant* | Testes da RN-11 | bb3b207 |
| 7 | Constantes mágicas (número `999999999`) | `SistemaCompras` | Refatoração: *Replace Magic Number with Symbolic Constant* | `loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato` | c94121c, 5b71a9b |
| 8 | Consulta N+1 | `buscarPorComprador` | Refatoração: *Substitute Algorithm* (`LEFT JOIN`) | `buscarFechaTodo...`, `buscaSoDevolvePedidosDoProprioComprador` | 2eb7e29 |
| 9 | Estado estático / código morto (`contador` escrito mas nunca lido) | `SistemaCompras` | Refatoração: *Remove Dead Code* | Suíte verde (nada lia o contador) | 142526d |
| 10 | Obsessão por primitivos (dinheiro em `double`) | `SistemaCompras` | Refatoração: *Replace Primitive with Object* | `totalArredondaCadaLinhaEOFreteComHalfEven`, `todoValorMonetarioTemEscalaExatamenteDois` | c94121c, eb7e24c |
| 11 | Código de *debug* em produção (`println`) | `SistemaCompras` | Refatoração: *Replace Print with Logger* | `listaAceitaNaoGeraWarningNemEscreveNoConsole` | f563f5a |
| 12 | Comentário mentiroso (desatualizado) | `SistemaCompras` | Refatoração: atualização do comentário (sem nome de catálogo) | — | 9a717f1 |
| 13 | `null` como sinal de erro | `SistemaCompras` | **Correção** (muda comportamento): `SemCotacaoValidaException` e `CompraNaoRealizadaException` no lugar de `NullPointerException` (RN-08) | `LoteECotacaoTest`, `CompraERodadaTest` | 0ec8f41 |
| 14 | `catch (Throwable)` em `fecharRodada()` | `SistemaCompras` | **Correção** (muda comportamento): capturar só `MercadoIndisponivelException` e `RuntimeException`; `Error` propaga (RN-04, RN-08) | `errorLancadoNaCompraPropagaSemTentarOutroMercado`, `errorLancadoNaCotacaoPropaga` | b819940 |
| 15 | Responsabilidades misturadas | `SistemaCompras` | Refatoração: *Extract Method* (`listasPendentes`, `agruparLote`, `cotar`, `comprar`, `consumir`, `fracionar`, `montarPedido`) | Suíte de `CompraERodadaTest`, `FracionamentoTest` e `LoteECotacaoTest` (nenhum teste alterado) | 943a340, fbafb2b, 7e6cfd1 |

### Limitações
* A prova por mutação tem página própria só no pacote 2 ([`docs/pacote2-MUTACOES.md`](docs/pacote2-MUTACOES.md)). Os pacotes 3, 6 e 8 registram as mutações no próprio texto da seção. Só os testes do JDBC ([`b556214`](https://github.com/larigs/fga0242-tppe-supercompras/commit/b556214bb96dae477b4912c0178ebbfb9113f691)) não passaram por ela.
* Não há caracterização do fecharRodada legado como um todo (cotação, total, fracionamento): os pacotes 3 a 6 foram feitos por TDD direto.
* Os testes dos pacotes 2 a 6 já existentes mantêm os dublês de mercado que declararam dentro da própria classe de teste; os compartilhados valem para os testes novos e não substituíram aqueles.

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
| 1 | Obsessão por primitivos (dinheiro em `double`) | *Replace Primitive with Object* (`BigDecimal` com escala 2), Extract Class (`TotalMercado`) | `totalArredondaCadaLinhaEOFreteComHalfEven`, `todoValorMonetarioTemEscalaExatamenteDois` | c94121c, eb7e24c |
| 2 | Número mágico (`999999999`, `100`, `100.0`) | *Replace Magic Number with Symbolic Constant* (`CASAS_DE_DINHEIRO`); o "maior total possível" virou "ainda não há vencedor" | `loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato` | c94121c, 5b71a9b |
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

## Pacote 5 (Fracionamento: RN-07)

### Arquitetura do fracionamento
Antes: `fecharRodada` calculava o valor de cada comprador com o preço vezes a quantidade dele, arredondado por comprador (a soma dos pedidos podia passar ou faltar centavos em relação à linha do lote), dividia o frete em partes iguais e pedia o frete ao mercado uma segunda vez depois da compra, dentro de um `catch` vazio. Depois: `Fracionamento` (classe de pacote, fora do contrato) faz os três passos da RN-07: `valoresPorSku` (a linha do lote de cada SKU é repartida pela quantidade pedida), `subtotais` e `fretes` (o frete arredondado é repartido pelo subtotal). Os dois usam `repartir(valor, pesos)`, o método do maior resto em centavos (`BigInteger`): parte inteira, resto, sobra entregue um a um ao maior resto e, no empate, ao menor `compradorId`. O frete repartido é o mesmo da cotação vencedora (`melhorFrete`), guardado junto com os preços. `fecharRodada` só chama esses métodos e monta os pedidos.

### Smells e refatorações
| # | Smell | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|
| 1 | Código duplicado (`arredondar(preço × quantidade)` em `TotalMercado.calcular` e no fracionamento) | Extract Method (`TotalMercado.valorDaLinha`) | testes da RN-05 (`DinheiroTest`) e da RN-07 (`FracionamentoTest`) | 1beed54 |
| 2 | Método longo e responsabilidades misturadas (`fecharRodada` cotava, comprava, fracionava e montava pedidos) | Extract Method e Move Method (`Fracionamento.valoresPorSku`, `subtotais`, `fretes`) | `FracionamentoTest` inteiro, `subtotalESomaDosValoresETotalESubtotalMaisFrete` | 547e44d |

### TDD
| Regra | Teste(s) | Vermelho (`test:`) | Verde (`feat:`/`fix:`) | Refatoração |
|---|---|---|---|---|
| RN-07 (valor por SKU) | `linhaDoSkuERepartidaPeloMaiorRestoComoNoApendice`, `centavoQueSobraVaiParaQuemTemMaiorRestoMesmoComIdentificadorMaior`, `empateDeRestoDaOCentavoAoMenorIdentificadorEmQualquerOrdem`, `somaDosValoresDeCadaSkuEExatamenteALinhaDoLote` | afe9542 | d08168b | 1beed54, 547e44d |
| RN-07 (frete) | `freteERepartidoProporcionalAoSubtotal`, `empateDeRestoNoFreteDaOCentavoAoMenorIdentificador`, `somaDosTotaisDosPedidosEExatamenteOTotalDoLote` | a48c5c8 | 14f478e | 547e44d |
| RN-07 (frete da cotação) | `mercadoQueMudaOFreteDepoisDaCotacaoNaoQuebraASomaExata` | 165da81 | 38bd4d0 | (não precisou) |
| RN-07 (pré-condições) | `repartirValorComMaisDeDuasCasasFalhaCedoComExcecaoClara`, `repartirValorNegativoFalhaCedo`, `repartirSemNenhumPesoPositivoFalhaCedo`, `repartirComPesoNegativoFalhaCedo` | 40b9e6d | 1de0f6a | (não precisou) |

`linhaDoSkuERepartidaPeloMaiorRestoComoNoApendice` já passava no commit vermelho (no exemplo do apêndice o arredondamento por comprador coincide com o maior resto): fica como teste de caracterização. `loteDeValorAltoERepartidoSemEstouroNemCentavoPerdido` também já passava, porque `repartir` nasceu com `BigInteger`; é o teste que ataca essa escolha.

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Pré-condição com falha cedo (`IllegalArgumentException` com mensagem) | `Fracionamento.repartir` | valor fora da escala 2, valor negativo, peso negativo, nenhum peso positivo | `repartirValorComMaisDeDuasCasasFalhaCedoComExcecaoClara`, `repartirValorNegativoFalhaCedo`, `repartirComPesoNegativoFalhaCedo`, `repartirSemNenhumPesoPositivoFalhaCedo` | um laço sobre os pesos |
| Asserção de pós-condição (soma das partes igual ao valor) | `Fracionamento.repartir` | erro interno no algoritmo | coberta pelos testes da RN-07 rodando com `-ea` | nenhum em produção (assert desligado por padrão) |
| Aritmética inteira em centavos sem estouro (`BigInteger`) | `Fracionamento.repartir` | lote de valor alto (centavos × subtotal passa de 10^20) | `loteDeValorAltoERepartidoSemEstouroNemCentavoPerdido` | contas mais lentas que `long`, irrelevante no tamanho do lote |
| Um só frete por rodada (não perguntar duas vezes ao sistema externo) | `fecharRodada` (`melhorFrete`) | mercado que muda o frete depois da cotação | `mercadoQueMudaOFreteDepoisDaCotacaoNaoQuebraASomaExata` | nenhum (uma chamada a menos ao mercado) |

### Onde não aplicamos defesa
`valoresPorSku` não revalida quantidades nem preços: as listas já passaram pela barricada (RN-02) e a cotação é validada na RN-04 (pacote 3). Os mapas recebidos por `Fracionamento` não são copiados: vêm de dentro do sistema, não do chamador. O desempate usa `String.compareTo` e não `Collator`: pela RN-01 o identificador só tem ASCII minúsculo, dígitos, `_`, `.` e `-`, então a ordem de `String` já é a ordem pedida. A pós-condição usa `assert` e não exceção, porque falhar nela é bug do próprio método, não entrada ruim.

### Decisões e limitações
Para o frete repartido ser o mesmo que entrou no `totalLote`, o laço de cotação passou a guardar o frete do vencedor (`melhorFrete`); isso resolve a limitação registrada no pacote 4 e encosta no código do pacote 3, que deve manter esse valor quando guardar a cotação validada. Com preço mínimo de 0,01 (RN-04), todo comprador tem subtotal de pelo menos 1 centavo, então a pré-condição "nenhum peso positivo" não dispara no fluxo normal; enquanto a RN-04 não estiver pronta, um mercado com todos os preços zerados faz `fecharRodada` lançar `IllegalArgumentException`. Os mapas de `getValoresPorSku()` ainda são `HashMap` mutáveis: a imutabilidade dos objetos devolvidos é a RN-12 (pacote 7).

## Pacote 6 (Compra e rodada: RN-08 e RN-10)

### Arquitetura da compra e da rodada
Antes: `fecharRodada` guardava só a melhor cotação e comprava só dela; se a compra falhava, um `catch (Exception) { e.printStackTrace(); }` seguia com `protocolo == null` e gerava pedidos `"null-ana"`; sem cotação válida, `NullPointerException`; sem listas, quebrava no fracionamento; gravava cada pedido dentro do laço (a primeira falha abortava as demais) e só limpava as listas no fim, então uma falha de banco deixava o lote pendente e a chamada seguinte **comprava de novo**. Depois: `fecharRodada` é uma sequência de passos com nome: `listasPendentes` (cópia sob a trava de `receberLista`, `IllegalStateException` se vazia), `agruparLote` (imutável), `cotar` (um `record Cotacao` por mercado, nome lido uma vez, preços copiados só dos SKUs do lote, ordenadas por `Cotacao.MAIS_BARATA_PRIMEIRO`), `comprar` (fail-over até a primeira compra aceita, devolve o `record Compra`), `consumir` (remove só as listas desta rodada) e `gravar` (todos os pedidos, falhas agregadas numa `PersistenciaException`).

### Smells e refatorações
| # | Smell | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|
| 1 | Método longo, responsabilidades misturadas (`fecharRodada`) | Extract Method (`listasPendentes`, `agruparLote`, `cotar`, `comprar`, `consumir`, `gravar`), Substitute Algorithm (`Map.merge` no lote) | `CompraERodadaTest` inteiro e os testes dos pacotes 2, 4 e 5 | 943a340 |
| 2 | Exceção engolida (`printStackTrace`, `catch (Throwable)`) e `null` como sinal (`vencedor`, `protocolo`) | Replace Error Code with Exception (`SemCotacaoValidaException`, `CompraNaoRealizadaException`), captura só do que se sabe tratar, `record Compra` | `semNenhumaCotacaoValida...`, `nenhumaCompraAceita...`, `errorLancadoNaCotacaoPropaga` | 0ec8f41, b819940, 943a340 |
| 3 | Estado estático (`static int contador`, nunca lido) | Remove Dead Code | suíte inteira | 142526d |
| 4 | Campos públicos (`mercados`, `repo`, `listas`) | Encapsulate Field (`private final`) | suíte inteira | 93426fb |
| 5 | Código morto (`TotalMercado.ehMelhor` depois do `Comparator`) | Remove Dead Code | testes de desempate do `DinheiroTest` | de0911e |
| 6 | Saída no console (`System.out.println` com o nome do mercado) | Replace Print with Logger | `falhaDeMercadoVaiParaOLogEmUmaLinhaENadaVaiParaOConsole` | 6429f12 |
| 7 | Comentário que mente ("funciona na maioria dos casos") | Rewrite Comment | — | 9a717f1 |

### TDD
| Regra | Teste(s) | Vermelho (`test:`) | Verde (`feat:`/`fix:`) | Refatoração |
|---|---|---|---|---|
| RN-10 (sem listas) | `fecharRodadaSemNenhumaListaLancaIllegalStateException`, `fecharRodadaLogoDepoisDeUmaRodadaBemSucedidaLancaIllegalStateException`, `EntradaTest.rodadaSoComCompradorRejeitadoContinuaSemListas` (sem `@Ignore`) | 4a01567 | 3be8bf8 | 943a340 |
| RN-08 (fail-over) | `maisBaratoIndisponivelCompraNoSeguinteENuncaChamaOTerceiro`, `runtimeExceptionProtocoloNuloOuEmBrancoTambemSaoFalhaDeCompra`, `primeiraCompraAceitaEncerraENuncaCompraDeDoisMercados` | d0aaa55 | a3fbefe | de0911e, 943a340 |
| RN-08 (exceções, listas pendentes) | `semNenhumaCotacaoValida...`, `semNenhumMercadoLancaSemCotacaoValida`, `nenhumaCompraAceitaLancaCompraNaoRealizada...` | 4b5d7c8 | 0ec8f41 | 943a340 |
| RN-08 (mesmo mercado) | `mesmoMercadoInformadoDuasVezesECotadoETentadoUmaVezSo` | f738158 | 8e05954 | 943a340 |
| RN-08 (`Error` propaga) | `errorLancadoNaCompraPropagaSemTentarOutroMercado`, `errorLancadoNaCotacaoPropaga` | de72a9c | b819940 | (não precisou) |
| RN-08 (lote e preços imutáveis) | `compraRecebeLoteEPrecosImutaveisSoComOsSkusDoLote`, `precoAlteradoPeloMercadoDepoisDaCotacaoNaoTemEfeito` | c879be9 | 70444cb | 943a340 |
| RN-10 (persistência) | `pedidosSaoSalvosUmAUmEmOrdemCrescenteDeComprador`, `falhaAoSalvarUmPedidoNaoImpedeOsDemaisEViraPersistenciaExceptionComContexto` | 7c14d31 | fb65ea7 | (não precisou) |
| RN-10 (listas consumidas) | `falhaDePersistenciaEncerraARodadaSemPermitirSegundaCompra` | 619e480 | cca39b5 | 943a340 |
| Ciclo da rodada | `listaRecebidaDuranteACompraFicaParaAProximaRodada` | 6e327f9 | 80ed3f1 | 943a340 |
| RN-11 (log) | `falhaDeMercadoVaiParaOLogEmUmaLinhaENadaVaiParaOConsole`, `falhaDePersistenciaVaiParaOLogEmUmaLinhaMasAExcecaoGuardaONomeLiteral` | d1d70c0 | 6429f12 | (não precisou) |
| Construtor | `alterarAListaDeMercadosDepoisDeCriarOSistemaNaoMudaAsCotacoes`, `sistemaSemListaDeMercadosOuSemRepositorioFalhaNaCriacao` | 1bdcf7e | a86b9c2 | 93426fb |

`primeiraCompraAceitaEncerraENuncaCompraDeDoisMercados` e `errorLancadoNaCompraPropagaSemTentarOutroMercado` já passavam ao nascer (caracterização). Prova de que conseguem falhar (mutação não commitada): trocar o `catch (MercadoIndisponivelException | RuntimeException)` de `comprar` por `catch (Throwable)` derruba o teste do `Error`; trocar o `return new Compra(...)` por "compra de todos e devolve a última" derruba o de dois mercados (e mais dois).

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Pré-condição de estado (`IllegalStateException`) | `listasPendentes` | fechar sem listas, fechar duas vezes | os dois testes de RN-10 sem listas | um `if` sob a trava |
| Pré-condição com falha cedo + cópia defensiva | construtor (`List.copyOf`, `Objects.requireNonNull`) | trocar mercados depois de criar, nulos | `alterarAListaDeMercados...`, `sistemaSemListaDeMercados...` | cópia de uma lista pequena |
| Cópia defensiva imediata e imutável | `copiarPrecos`, `agruparLote` | mercado que muda o próprio mapa depois de cotar; mercado que tenta alterar o lote ou os preços na compra | `precoAlteradoPeloMercado...`, `compraRecebeLoteEPrecosImutaveis...` | um `TreeMap` por mercado |
| Capturar só o que se sabe tratar (`Error` propaga) | `cotar`, `comprar`, `gravar` | `InternalError` vindo do mercado | `errorLancadoNaCompra...`, `errorLancadoNaCotacao...` | nenhum |
| Exceção com contexto (causa e suprimidas) | `gravar` | banco que falha para dois compradores | `falhaAoSalvarUmPedido...` | nenhum |
| Identidade em vez de `equals` | `cotar` (`IdentityHashMap`) | mesma instância duas vezes; `equals`/`hashCode` do mercado não são confiáveis | `mesmoMercadoInformadoDuasVezes...` | nenhum |
| Log seguro (uma linha, sem console) | `umaLinha` em `cotar`, `comprar`, `gravar` | nome de mercado com `\n` e `\r\n` forjando registros | os dois testes de log | um `replaceAll` por registro |
| Exclusão mútua | `fecharRodada` `synchronized`; `listas` com trava própria | lista enviada durante a compra; duas rodadas ao mesmo tempo | `listaRecebidaDuranteACompraFicaParaAProximaRodada` | `fecharRodada` serializado (a rodada é rara) |

### Onde não aplicamos defesa
`comprar` não revalida a cotação nem as listas: elas já passaram por `cotar` e pela barricada da entrada. O nome do mercado vai **literal** na mensagem da `PersistenciaException` (é ela que permite reconciliar a compra); só o log é saneado. Não há timeout para mercado lento: a RN não pede e exigiria threads; o tempo é limitado pela suíte. Não capturamos exceção checada lançada às escondidas por um mercado (sneaky throw): a RN fala em `MercadoIndisponivelException` e `RuntimeException`.

### Decisões e limitações
"Mesmo mercado" = mesma instância (identidade); dois objetos diferentes com o mesmo nome são dois mercados. As listas são consumidas logo após a compra confirmada, antes de fracionar e gravar: se o fracionamento ou o banco falharem, a compra já existe e não pode ser repetida (por isso a exceção leva protocolo e mercado). A validação completa da cotação (preço ≥ 0,01, frete ≥ 0, nome em branco) é da RN-04 (pacote 3); o pacote 6 só trouxe o que a RN-08 exige (preços copiados só do lote, `Error` propagando na cotação). Enquanto a RN-04 não entra, um mercado com preço zero é comprado e o fracionamento lança `IllegalArgumentException` depois da compra.

## Pacote 3 (Lote e cotação: RN-03 e RN-04)

### Arquitetura da cotação
Antes (já com o pacote 6): `cotar` lia o nome do mercado, copiava só os preços dos SKUs do lote (`copiarPrecos`), pedia o frete e calculava o total; `MercadoIndisponivelException` e `RuntimeException` desqualificavam o mercado com um aviso no log em uma linha, e `Error` propagava. O lote já era entregue imutável (RN-03) e preço ausente ou frete nulo já desqualificavam. Faltava o resto da RN-04: um mercado com nome nulo ou em branco, preço abaixo de 0,01 ou frete negativo era cotado normalmente e, por ser o mais barato, vencia; com preço zero ou frete negativo a compra era feita e a rodada terminava em `IllegalArgumentException` no `Fracionamento`. Depois: as três condições são conferidas onde o valor é lido. O nome, logo depois de `nome()`; o preço, em `copiarPrecos`, junto com a checagem de preço ausente (`PRECO_MINIMO = 0.01`); o frete, logo depois de `frete(lote)`. Cada uma lança `IllegalArgumentException`, que cai no mesmo `catch` de desqualificação: há um só caminho para "mercado ruim", com o mesmo registro em log.

### Smells e refatorações
Nenhuma refatoração neste pacote: a mudança são três condições dentro de métodos que o pacote 6 já tinha extraído (`cotar` e `copiarPrecos`).

### TDD
| Regra | Teste(s) | Vermelho (`test:`) | Verde (`feat:`/`fix:`) | Refatoração |
|---|---|---|---|---|
| RN-04 (nome) | `nomeNuloDesqualificaOMercado`, `nomeVazioOuEmBrancoDesqualificaOMercado` | 1e0a456 | 76e54bf | (não precisou) |
| RN-04 (preço) | `precoZeroDesqualificaOMercado`, `precoAbaixoDeUmCentavoDesqualificaOMercado`, `precoNegativoDesqualificaOMercado`, `precoDeUmCentavoEComMaisDeDuasCasasEAceito` | 1e0a456 | 76e54bf | (não precisou) |
| RN-04 (frete) | `freteNegativoDesqualificaOMercado`, `freteZeroEAceito` | 1e0a456 | 76e54bf | (não precisou) |
| RN-04 (só inválidos) | `soMercadosInvalidosLancaSemCotacaoValida` | 1e0a456 | 76e54bf | (não precisou) |
| RN-04 (log) | `desqualificacaoVaiParaOLogEmUmaLinha` | 1e0a456 | 76e54bf | (não precisou) |

`precoDeUmCentavoEComMaisDeDuasCasasEAceito` e `freteZeroEAceito` já passavam ao nascer: são os limites aceitos pela regra (caracterização). Prova de que conseguem falhar (mutação não commitada): trocar `preco.compareTo(PRECO_MINIMO) < 0` por `<= 0` derruba só o teste de um centavo; trocar `frete.signum() < 0` por `<= 0` derruba o de frete zero (e todos os testes que usam frete zero); trocar `nome.isBlank()` por `nome.isEmpty()` derruba os testes de nome em branco.

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Validação na fronteira com o sistema externo (nome, preço mínimo, frete não negativo) | `cotar`, `copiarPrecos` | mercado com nome nulo ou em branco, preço zero, negativo ou fração de centavo, frete negativo | os testes de nome, preço e frete do `LoteECotacaoTest` | uma comparação por SKU e duas por mercado |
| Log seguro na desqualificação (uma linha; mecanismo do pacote 6) | `umaLinha` em `cotar` | nome de mercado com `\n` forjando registro | `desqualificacaoVaiParaOLogEmUmaLinha` | um `replaceAll` por registro |

### Onde não aplicamos defesa
Não há limite superior para preço nem para frete: a RN-04 não pede, e um valor alto só torna o mercado mais caro. O nome não é validado além de nulo e em branco (pode ter qualquer caractere): ele só vai para o resultado, para o banco (RN-11, pacote 7) e para o log saneado. O motivo exato da desqualificação fica na mensagem da exceção e não vai para o log, que registra só o nome saneado e o tipo da exceção, como o pacote 6 já fazia.

### Decisões e limitações
O nome é conferido antes de pedir os preços: um mercado sem nome nem chega a ser cotado. A checagem de frete nulo em `TotalMercado.calcular` continua como pré-condição para outros chamadores, mas no fluxo da rodada o frete chega a ela já validado. Com a RN-04 completa, todo comprador tem subtotal de pelo menos 1 centavo e o frete nunca é negativo, então a limitação registrada nos pacotes 5 e 6 (`IllegalArgumentException` no fracionamento depois da compra com preço zero) deixa de acontecer.

## Pacote 7 (Banco: RN-11 e RN-12)

### Arquitetura do repositório
Antes: `PedidoRepositorioJdbc` concatenava todo dado no SQL, nunca fechava `Statement` nem `ResultSet`, gravava cada `INSERT` em autocommit (pedido pela metade na falha), engolia toda `SQLException` com `printStackTrace` (buscar com o banco fora do ar devolvia lista vazia) e fazia uma consulta de itens por pedido (N+1). Depois: SQL só em constantes, dado só como parâmetro; `salvar` → `salvarEmTransacao` (commit, ou `desfazer` com rollback e autocommit restaurado); `buscarPorComprador` barra id fora da RN-01 antes do banco e lê tudo numa consulta com `LEFT JOIN`; pedidos lidos têm lista e mapas imutáveis. Do lado da rodada, `ResultadoRodada.getPedidos()` devolve visão imutável e cada pedido montado em `fecharRodada` recebe uma cópia imutável dos valores por SKU (`Map.copyOf`). Para testes: `ConexaoEspia` (Proxy do JDK sobre uma conexão H2 real: conta recursos abertos, flagra quem fecha a conexão e injeta `SQLException`), `RepositorioEmMemoria` (dublê para o `SistemaCompras`) e `ContratoDoRepositorio`, que roda os mesmos testes contra o JDBC e contra o dublê.

### TDD
| Regra | Testes | Vermelho (`test:`) | Verde (`feat:`/`fix:`) |
|---|---|---|---|
| RN-12 recursos | `construtorFechaTodoStatementQueAbre`, `salvarFecha...`, `buscarFechaTodoStatementEResultSetQueAbre` | 6f870cd | a5797f1 |
| RN-11 parametrização | `mercadoComAspasPontoEVirgulaESqlVoltaIdentico`, `protocoloComAspasEComentarioSqlVoltaIdentico`, `injecaoNaBuscaNaoDevolvePedidosDeOutros`, `injecaoNaBuscaNaoAlteraOBanco` | c9d64e2 | b9abd4a |
| RN-11 id inválido | `idForaDoFormatoDevolveListaVaziaSemNemConsultarOBanco` | 0b8872b | 2b13d41 |
| RN-12 nada é engolido | `salvarDuasVezes...`, `falhaSqlNoMeioDoSalvar...`, `buscarComBancoForaDoAr...`, `construtorComBancoForaDoAr...` | adb9669 | fc65fe7 |
| RN-12 transação e autocommit | `falhaAoGravarItemNaoDeixaPedidoPelaMetade`, `falhaNoSegundoItem...`, `autocommit...` (4), `falhaQueNaoESqlTambemDesfaz...` | 729c7ef (+d878212, conserto do teste) | f53c2a5 |
| RN-11 texto longo literal | `nomeDeMercadoEProtocoloLongosVoltamIdenticos` | 762ae23 | 465741a |
| RN-12 imutabilidade (busca) | `listaDevolvidaPelaBusca...`, `itensDoPedidoLido...`, `valoresDoPedidoLido...` | 762ae23 | 00064d1 |
| RN-12 imutabilidade (rodada) | `listaDePedidosNaoAceitaAdicionarRemoverNemTrocar`, `valoresPorSkuDeCadaPedidoNaoAceitamAlteracao`, `valoresContinuamCorretosDepoisDasTentativasDeAlterar` | 6109c47 | d3bd411 |

Na rodada, `itensDeCadaPedidoNaoAceitamAlteracao` já passava no commit vermelho (a `ListaDeCompras` do pacote 2 já é imutável): fica como teste de caracterização.

Caracterização antes de mexer: b556214 (ida e volta, filtro por comprador, esquema idempotente, conexão nunca fechada: passavam no legado).

### Smells e refatorações
| # | Smell | Onde estava | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Nome misterioso (`c`, `p`, `s`, `s2`, `rs`, `ri`, `r`) | todo o `PedidoRepositorioJdbc` | Rename Field/Variable | `PedidoRepositorioJdbcTest` inteiro | bb3b207 |
| 2 | Campo não privado e mutável (`Connection c`) | campo da classe | Encapsulate Field (`private final`, `requireNonNull`) | caracterização | bb3b207 |
| 3 | Literal mágico (SQL no meio do código) | construtor, `salvar`, `buscarPorComprador` | Replace Magic Literal with Symbolic Constant | testes de RN-11 | bb3b207 |
| 4 | Método longo | `salvar`, `buscarPorComprador` | Extract Method (`criarEsquema`, `inserirPedido`, `inserirItens`, `lerCabecalho`...) | testes de transação e de ida e volta | bb3b207 |
| 5 | Consulta N+1 com `Statement` aninhado dentro do laço | `buscarPorComprador` | Substitute Algorithm (`LEFT JOIN` + `lerPedidos`) | `buscarFechaTodo...`, `buscaSoDevolvePedidosDoProprioComprador` | 2eb7e29 |
| 6 | Regra duplicada em potencial (RN-01 no repositório) | `ValidadorEntrada.validarComprador` | Extract Method (`compradorValido`) | `EntradaTest` | b33602f |

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Consulta parametrizada | todos os `INSERT`/`SELECT` | `x' OR '1'='1`, `'; DELETE FROM pedido; --`, aspas no nome do mercado | `injecaoNaBusca...`, `mercadoComAspas...` | nenhum (até ajuda o banco a reaproveitar o plano) |
| Barricada antes do SQL | `buscarPorComprador` | id fora da RN-01 | `idForaDoFormato...SemNemConsultarOBanco` (conta recursos criados) | uma regex por busca |
| `try-with-resources` | todo `Statement`/`ResultSet` | vazamento em sucesso e em falha | `...FechaTodoStatement...` com `ConexaoEspia` | nenhum |
| Transação tudo-ou-nada | `salvarEmTransacao`/`desfazer` | falha no 1º ou 2º item, falha que não é SQL | `falhaAoGravarItem...`, `falhaNoSegundoItem...`, `falhaQueNaoESql...` | um commit por pedido |
| Devolver o estado que encontrou | autocommit restaurado em todo caminho | conexão chega com autocommit ligado ou desligado | `autocommit...` (4 testes) | duas chamadas JDBC |
| Exceção com contexto e causa | `PersistenciaException(msg, SQLException)` | erro engolido, banco fora do ar parecendo "sem pedidos" | `buscarComBancoForaDoAr...`, `construtorComBancoForaDoAr...` | o chamador tem que tratar |
| Exceções suprimidas | `desfazer` | rollback que também falha esconderia a causa | (padrão do próprio try-with-resources; sem teste dedicado) | nenhum |
| Imutabilidade / cópia | pedidos lidos; dublê guarda cópia | quem recebe altera o que leu | `listaDevolvida...`, `itensDoPedidoLido...`, `alterarOPedidoDepoisDeSalvar...` | uma cópia por leitura |
| Imutabilidade do resultado | `ResultadoRodada.getPedidos()`, valores por SKU em `fecharRodada` | quem recebe a rodada faz `add`, `sort`, `put` | `ResultadoImutavelTest` | uma visão por chamada e uma cópia por pedido |
| Não ser dono do recurso | nunca `conexao.close()` | repositório fechando a conexão de outro | `repositorioNuncaFechaAConexaoQueNaoEDele` | nenhum |

### Onde não aplicamos defesa
`salvar` não revalida o `Pedido` (RN-01, RN-02, escala 2): ele nasce dentro da barricada, no `SistemaCompras`; a suíte oculta nunca constrói `Pedido`. O repositório não registra log: lança a exceção e quem decide é o chamador (logar e relançar duplicaria a mensagem). Não sanitizamos o nome do mercado antes de gravar: o requisito é guardar **literalmente**; a proteção é o parâmetro, não a limpeza.

### Decisões e limitações
* `buscarPorComprador` com id inválido devolve **lista vazia** (a RN-11 aceita isso ou `EntradaInvalidaException`): o contrato de `PedidoRepositorio` diz "lista vazia se não houver", e por definição ninguém com id fora da RN-01 tem pedido.
* Se a conexão chega com autocommit **desligado**, `salvar` ainda faz `commit` (ou `rollback` na falha), o que confirma também o trabalho pendente de quem chamou. Alternativa seria um `Savepoint` sem commit; ficamos com o commit porque a RN-12 pede o pedido gravado "em uma transação" e o `SistemaCompras` nunca abre transação própria.
* `catch (Throwable)` em `salvarEmTransacao` só para desfazer e relançar a mesma falha (é o que o compilador gera para o try-with-resources); `Error` não é tratado nem convertido.
* O esquema é criado com `CREATE TABLE IF NOT EXISTS`: se já houver uma tabela `pedido` antiga com colunas menores, ela não é alterada.
* `EntradaTest`, `DinheiroTest` e `FracionamentoTest` ainda têm um `RepositorioEmMemoria` interno; podem passar a usar o dublê compartilhado (pacote 1/8).
* `ResultadoRodada` continua com campos públicos (`pedidos` incluído): o getter protege quem lê pelo contrato, mas o encapsulamento dos campos (Encapsulate Field, `refactor:` sem tocar teste) fica para o pacote 8, depois do merge deste pacote, para não brigar no mesmo método.
* A RN-12 pede também falha de persistência tratada na rodada (`PersistenciaException` com protocolo e mercado): isso é a RN-10, do pacote 6. O `RepositorioEmMemoria` já tem `falharAoSalvar` e `tentativas` para esses testes.
* Os commits do pacote foram feitos sobre uma main antiga e reaplicados (cherry-pick) sobre a main com os pacotes 4 e 5; o ciclo vermelho/verde foi conferido de novo commit a commit na base nova. Depois a main (com os pacotes 3 e 6) foi trazida para a branch por merge, e não por rebase, para os hashes desta seção continuarem valendo; o único conflito foi neste relatório.

## Pacote 8 (Qualidade: `fecharRodada` em passos e cópia defensiva no `Pedido`)

### Arquitetura do fechamento da rodada
Antes: depois do pacote 6, `fecharRodada` já chamava `listasPendentes`, `agruparLote`, `cotar`, `comprar`, `consumir` e `gravar`, mas ainda tinha no meio o fracionamento (três chamadas a `Fracionamento`, com três cópias `melhor*` da cotação só para renomear) e um laço que montava cada `Pedido` com nove setters e calculava o total. Depois: `fecharRodada` só orquestra (`listasPendentes`, `agruparLote`, `comprar`, `consumir`, `fracionar`, `montarPedido`, `gravar`). `fracionar` devolve um `record Fracao` (valores por SKU, subtotais e fretes de cada comprador) e `montarPedido` devolve o `Pedido` pronto.

### Smells e refatorações
| # | Smell | Onde estava | Refatoração | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Método longo, com Feature Envy (o laço do `fecharRodada` montava o `Pedido` com nove setters e calculava o total só com dados do pedido) | `SistemaCompras.fecharRodada` | Extract Method (`montarPedido`) | testes dos pacotes 2 a 7 (169, sem alteração): `DinheiroTest` (RN-09: id e total do pedido), `FracionamentoTest`, `ResultadoImutavelTest` | fbafb2b |
| 2 | Método longo, parte 2 (fracionamento misturado com a montagem do resultado, e variáveis `melhorPrecos`, `melhorFrete`, `melhorTotal` que só repetiam a cotação) | `SistemaCompras.fecharRodada` | Extract Method (`fracionar`, `record Fracao`), Inline Temp (`melhor*`) | `FracionamentoTest`, `DinheiroTest` (169, sem alteração) | 7e6cfd1 |

### TDD
| Regra | Teste(s) | Vermelho (`test:`) | Verde (`feat:`) | Refatoração |
|---|---|---|---|---|
| RN-12 (o `Pedido` não guarda a referência do mapa recebido) | `alterarOMapaDeItensDepoisDoSetItensNaoMudaOPedido`, `alterarOMapaDeValoresDepoisDoSetValoresPorSkuNaoMudaOPedido` (em `PedidoDefensivoTest`) | 7493b30 | 13cca74 | (não precisou) |

No vermelho a classe compila e os dois testes falham (o `Pedido` guardava a referência). Prova de que conseguem falhar com a defesa pronta (mutação não commitada): voltar os setters para `this.itens = itens` e `this.valoresPorSku = v` derruba os dois.

### Defesas
| Técnica | Onde | Ataque | Teste | Custo |
|---|---|---|---|---|
| Cópia defensiva na entrada | `Pedido.setItens`, `Pedido.setValoresPorSku` | quem cria o `Pedido` por fora altera o mapa original depois de entregá-lo | `alterarOMapaDeItensDepois...`, `alterarOMapaDeValoresDepois...` | uma cópia por setter |
| Imutabilidade na saída (`Pedido.congelar`) | `montarPedido` e `PedidoRepositorioJdbc.lerPedidos` | quem recebe o resultado da rodada ou o pedido lido altera os mapas | `ResultadoImutavelTest`, `PedidoRepositorioJdbcTest` (mapas lidos), `RepositorioEmMemoriaTest` | uma visão por mapa |

### Onde não aplicamos defesa
O setter não valida o conteúdo dos mapas (SKU, quantidade, valor): o `Pedido` nasce dentro do `SistemaCompras`, depois da barricada da entrada (RN-01 e RN-02) e do fracionamento (RN-07), e o repositório só devolve o que ele mesmo gravou. `Pedido.congelar` não é chamado por quem monta um `Pedido` de teste: lá os mapas continuam alteráveis de propósito, para os testes provarem que o repositório guarda cópia.

### Decisões e limitações
A cópia do setter é um `LinkedHashMap` mutável, e não `Map.copyOf`, por dois motivos. Os testes do repositório (`PedidoRepositorioJdbcContratoTest`, `PedidoRepositorioJdbcTest`) alteram `getItens()` de um pedido montado por setters para provar que o repositório guardou uma cópia, e `Map.copyOf` não deixaria. E `Map.copyOf` não garante a ordem de iteração, que o `LinkedHashMap` mantém. A imutabilidade da RN-12 passou a depender de quem entrega o pedido chamar `congelar()` (`montarPedido` e `lerPedidos`); antes dependia de o `Pedido` guardar o mapa imutável que recebia. Para isso, `lerPedidos` passou a entregar os mapas ao pedido prontos, no fim de cada grupo de linhas, e o dublê `RepositorioEmMemoria` (apoio de teste, sem alterar nenhum método de teste) chama `congelar()` como o JDBC. Limitações: o `Pedido` continua com setters públicos e o `ResultadoRodada` tinha campos públicos nesse ponto (pacote 7 deixou o encapsulamento para o pacote 8); eles passaram a ser privados depois, em b9e5f2e e c3f8a43 (linha 2 da tabela de smells do pacote 1).
