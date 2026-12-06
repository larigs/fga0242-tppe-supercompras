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
| Entrada hostil | Mapa que "mente" em `entrySet`, `get` e `size` (parte de 6254265); `Error` propaga (parte de a46277e) | 6254265, a46277e | Larissa e Thiago Tonin |
| Repositório JDBC | Ida e volta, filtro por comprador, esquema idempotente, conexão nunca fechada | b556214 | Victor |
| Compra (RN-08) | Primeira compra aceita encerra e nunca compra de dois mercados | d0aaa55 | João Victor |
| Compra (RN-08) | `Error` na compra propaga | de72a9c | João Victor |

### Prova de que os testes conseguem falhar:

Conforme documentado na página [`docs/pacote2-MUTACOES.md`](docs/pacote2-MUTACOES.md) (*commit* [dc9e57e](https://github.com/larigs/fga0242-tppe-supercompras/commit/dc9e57e83aca4a17c37bfc7f1bca8b647c269175)), cada teste que já nascia verde – com sucesso – foi submetido a uma quebra proposital da regra, e o teste alvo ficou vermelho – falho –. A mutação nunca foi *commitada*. Dá para repetir na defesa em cerca de 10 s.

### Dublês

* `ConexaoEspia`: *proxy* do JDK sobre H2. Conta recursos abertos e injeta `SQLException`.
* `PedidoDeTeste`, `RepositorioEmMemoria` e `ContratoDoRepositorio`: os mesmos testes rodam contra o JDBC e contra o dublê.

### *Smells* encontrados no legado e onde foram resolvidos

| # | *Smell* | Onde estava | Refatoração / Correção | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Exposição de estruturas internas | `ResultadoRodada`, pedidos lidos do repositório | Refatoração: *Encapsulate Collection* | `ResultadoImutavelTest`, `listaDevolvidaPelaBusca...` | d3bd411, 00064d1 |
| 2 | Campos públicos | `ResultadoRodada`, `SistemaCompras` | Refatoração: *Encapsulate Field* | Não feito, limitação conhecida (Pacote 8, parte de `ResultadoRodada`); **[Inserir]** (parte de `SistemaCompras`/93426fb) | Não feito, limitação conhecida (Pacote 8, parte de `ResultadoRodada`); 93426fb (parte de `SistemaCompras`) |
| 3 | Exceções *engolidas* | `PedidoRepositorioJdbc` | **Correção** (muda comportamento, RN-12): `PersistenciaException` com causa | `buscarComBancoForaDoAr...`, `construtorComBancoForaDoAr...`, `salvarDuasVezes...` | adb9669 (Vermelho) → fc65fe7 (Verde) |
| 4 | Método longo | `salvar()`, `buscarPorComprador()` | Refatoração: *Extract Method* | `PedidoRepositorioJdbcTest` (transação, ida e volta) | bb3b207 |
| 5 | Responsabilidades misturadas | `salvar()`, `buscarPorComprador()` | Refatoração: *Extract Method* | `PedidoRepositorioJdbcTest` (transação, ida e volta) | bb3b207 |
| 6 | Constantes mágicas (*strings* literais anônimas de SQL no meio do código) | `PedidoRepositorioJdbc` | Refatoração: *Replace Magic Literal with Symbolic Constant* | Testes da RN-11 | bb3b207 |
| 7 | Constantes mágicas (número `999999999`) | `SistemaCompras` | Refatoração: *Replace Magic Literal with Symbolic Constant* | `loteAcimaDoAntigoNumeroMagicoAindaTemVencedorETotalExato` | c94121c, 5b71a9b |
| 8 | Consulta N+1 | `buscarPorComprador` | Refatoração: *Substitute Algorithm* (`LEFT JOIN`) | `buscarFechaTodo...`, `buscaSoDevolvePedidosDoProprioComprador` | 2eb7e29 |
| 9 | Estado estático / código morto (`contador` escrito mas nunca lido) | `SistemaCompras` | Refatoração: *Remove Dead Code* | Suíte verde (nada lia o contador) | 142526d |
| 10 | Obsessão por primitivos (dinheiro em `double`) | `SistemaCompras` | Refatoração: *Replace Data Value with Object* | `totalArredondaCadaLinhaEOFreteComHalfEven`, `todoValorMonetarioTemEscalaExatamenteDois` | c94121c, eb7e24c |
| 11 | Código de *debug* em produção (`println`) | `SistemaCompras` | Refatoração: *Replace Print with Logger* | `listaAceitaNaoGeraWarningNemEscreveNoConsole` | f563f5a |
| 12 | Comentário mentiroso (desatualizado) | `SistemaCompras` | Refatoração: atualização do comentário (sem nome de catálogo) | — | 9a717f1 |
| 13 | `null` como sinal de erro | `SistemaCompras` | **Correção** (muda comportamento): `SemCotacaoValidaException` e `CompraNaoRealizadaException` no lugar de `NullPointerException` (RN-08) | `LoteECotacaoTest`, `CompraERodadaTest` | 0ec8f41 |
| 14 | `catch (Throwable)` em `fecharRodada()` | `SistemaCompras` | **Correção** (muda comportamento): capturar só `MercadoIndisponivelException` e `RuntimeException`; `Error` propaga (RN-04, RN-08) | ? | b819940 |
| 15 | Responsabilidades misturadas | `SistemaCompras` | Refatoração: *Extract Method* | ? | ? |

<!-- TODO? ### Onde não foi aplicada refatoração -->

### Limitações
* A prova por mutação cobre só os testes do pacote 2. Os de [`b556214`](https://github.com/larigs/fga0242-tppe-supercompras/commit/b556214bb96dae477b4912c0178ebbfb9113f691) (JDBC) e de [`d0aaa55`](https://github.com/larigs/fga0242-tppe-supercompras/commit/d0aaa55067f47cb26059b2f36bbf47c58b6bf6a7)/[`de72a9c`](https://github.com/larigs/fga0242-tppe-supercompras/commit/de72a9c2a6f00375a4a43e38674f48c90f4ab7c7) (compra) não passaram por ela.
* Não há caracterização do fecharRodada legado como um todo (cotação, total, fracionamento): os pacotes 3 a 6 foram feitos por TDD direto.
* Os dublês oficiais de mercado hostil, lento e que altera o mapa não existem como classe compartilhada: cada pacote escreveu os seus.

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
