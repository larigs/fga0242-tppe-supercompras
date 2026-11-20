# Relatório do grupo: Compras Coletivas de Supermercado

> **Esta é a parte do pacote 2 (Entrada: RN-01 e RN-02), escrita por Larissa Gomes Silva.** Só as linhas do pacote 2 estão preenchidas; o resto fica como no modelo para os outros pacotes. Todos os hashes são da branch `pacote2-v2`. Os testes citados estão em `src/test/java/supercompras/EntradaTest.java`. A suíte (`./test.sh`) termina com `OK (54 tests)`, e um teste fica `@Ignore` de propósito (seção 7).

**Grupo:** _(nome do grupo)_
**Integrantes (8):** _(nome, matrícula, @usuário no Git)_

> Este relatório é o seu roteiro para a defesa oral. Preencha com **fatos verificáveis** (hashes de commit, nomes de testes). Ele não substitui o domínio individual do código.

## 1. Visão geral da arquitetura

**Antes (o legado):** `SistemaCompras.receberLista` imprimia o identificador e os itens brutos com `System.out.println`, fazia `return` calado quando o mapa era nulo e guardava em `listas` a própria referência do mapa do chamador. Não validava comprador, SKU nem quantidade, e uma segunda lista do mesmo comprador sobrescrevia a primeira.

**Depois:** a entrada passa por uma barricada antes de tocar em `listas`. Dentro da barricada nenhum método revalida.

```
receberLista(compradorId, itens)
   -> ValidadorEntrada.validarComprador(...)   RN-01: regex com matches
   -> ListaDeCompras.de(itens)                 RN-02: copia uma vez (copiar),
                                               valida a cópia (validarLista),
                                               devolve lista imutável
   -> synchronized (listas) {                  só a checagem e a gravação
          já enviou nesta rodada ? rejeita : guarda
      }
   -> qualquer rejeição passa por rejeitar(categoria):
          LOG.warning (texto fixo) + EntradaInvalidaException
```

* `ValidadorEntrada`: constantes nomeadas (tamanho do comprador, 1 a 20 itens, quantidade 1 a 999), os padrões compilados uma vez, as mensagens `MSG_*` genéricas, `copiar` (snapshot do mapa) e `validarLista`.
* `ListaDeCompras`: tipo que só nasce válido pela fábrica `de(Map)` e guarda um mapa imutável.
* `SistemaCompras.receberLista`: orquestra, trava só a checagem de duplicidade com a gravação e registra a rejeição em `rejeitar`.
* Não mexi em `fecharRodada`, em `Mercado` nem em `PedidoRepositorioJdbc`: são de outros pacotes (seção 7).

## 2. Code smells e refatorações

| # | Smell encontrado (nome do catálogo) | Onde estava | Refatoração aplicada (nome) | Teste que protegeu | Commit |
|---|---|---|---|---|---|
| 1 | Large Class / responsabilidades misturadas | `SistemaCompras` recebia, validava, guardava e imprimia | Extract Class (`ValidadorEntrada`) | `rejeitaCompradorComMaiusculaOuAcento`, `rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio` | `26139e9` |
| 2 | Magic Number | `3` e `30` do tamanho do comprador soltos no padrão | Replace Magic Number with Constant (padrão compilado uma vez em `static final`) | `aceitaCompradoresNasFronteirasEComCaracteresPermitidos` | `26139e9` |
| 3 | Método longo com condições combinadas | laço de `validarLista` testando SKU e quantidade inline | Extract Method (`skuValido`, `quantidadeValida`) | `rejeitaSkuComFormatoErrado`, `rejeitaQuantidadeZeroOuNegativa`, `umSkuInvalidoEntreValidosRejeitaAListaInteiraSemGuardarNada` | `66b5988` |
| 4 | Duplicação (log e exceção repetidos a cada rejeição) | try/catch com log em `receberLista` | Extract Method (`rejeitar(categoria)`) | `cadaRejeicaoRegistraPeloMenosUmWarning` | `2340259` |
| 5 | Print no lugar de logger | `System.out.println` da entrada bruta | Replace Print with Logger (`java.util.logging`, texto fixo) | `listaAceitaNaoGeraWarningNemEscreveNoConsole` | `f563f5a` |
| 6 | Código de erro silencioso | `if (itens == null) return;` | Replace Error Code with Exception | `rejeitaMapaNulo` | `ca675df` |
| 7 | Primitive Obsession / coleção exposta | a lista era o `Map<String,Integer>` cru do chamador | Replace Primitive with Object, Encapsulate Collection (`ListaDeCompras`) | `listaGuardadaEImutavelParaQuemRecebeOLote` | `8151e91` |

## 3. TDD: regra por regra

Cada linha mostra o teste vermelho (`test:`) antes do código verde (`feat:`/`fix:`). Onde o commit `test:` já nasceu verde, está marcado "carac." (teste de caracterização, que protege contra regressão mas não é um vermelho de TDD). Os commits de caracterização estão separados dos vermelhos de propósito.

| Regra | Teste(s) que a especificam | Commit vermelho (`test:`) | Commit verde (`feat:`/`fix:`) | Refatoração posterior |
|---|---|---|---|---|
| RN-01, comprador nulo | `rejeitaCompradorNulo` | `77f8c15` | `46562ed` | `26139e9` |
| RN-01, tamanho e formato | `rejeitaCompradorVazioOuSoEspacos`, `rejeitaCompradorCurtoDemais`, `rejeitaCompradorLongoDemais` | `4dd50db` | `1c53e9b` (regex `[a-z0-9][a-z0-9_.-]{2,29}` com `matches`) | `26139e9` |
| RN-01, aceitos e ataques | `aceitaCompradorComTresCaracteres`, `aceitaCompradoresNasFronteirasEComCaracteresPermitidos`, `rejeitaCompradorComMaiusculaOuAcento`, `rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio`, `rejeitaCompradorComecandoPorSimbolo`, `rejeitaCompradorComEspacoOuSimboloFora`, `rejeitaCompradorComLetrasEDigitosDeOutrosAlfabetos`, `rejeitaCompradorGigantesco` | carac.: `95308c7`, `09c6c3c`, `6ef43a1` | já cobertos por `1c53e9b` | `26139e9` |
| RN-02, mapa nulo | `rejeitaMapaNulo` | `7b2cbd1` | `ca675df` | |
| RN-02, 1 a 20 itens | `rejeitaMapaVazio`, `rejeitaListaComMaisDeVinteItens`, `aceitaListaComUmEComVinteItens` | `2c1e259` | `c6d24ff` | |
| RN-02, chave ou valor nulo | `rejeitaChaveNulaNoMapa`, `rejeitaValorNuloNoMapa` | `54d4dfa` | `93c8c68` | |
| RN-02, SKU | `rejeitaSkuComFormatoErrado`, `rejeitaSkuComQuebraDeLinhaOuEspacoNasBordas`, `rejeitaSkuComLetrasOuDigitosDeOutrosAlfabetos`, `aceitaSkuNoFormatoDaRegra` | `71b1b1b` | `2b24d00` (`[A-Z]{3}-[0-9]{4}` com `matches`) | `66b5988` |
| RN-02, quantidade 1 a 999 | `rejeitaQuantidadeZeroOuNegativa`, `rejeitaQuantidadeAcimaDeNovecentosENoventaENove`, `aceitaQuantidadesNasFronteirasUmENovecentosENoventaENove` | `c6114f2` | `3c9ed0d` | `66b5988` |
| RN-02, um item ruim derruba a lista inteira | `umSkuInvalidoEntreValidosRejeitaAListaInteiraSemGuardarNada` | carac.: `bb7e147` | já coberto | |
| RN-02, uma lista por comprador por rodada | `segundaListaDoMesmoCompradorNaMesmaRodadaELancaExcecao` | `4f288b7` | `2856138` | `2340259` |
| RN-02, sem rastro | `segundaListaRejeitadaNaoAlteraAPrimeira`, `listaInvalidaNaoConsomeOIdentificadorDoComprador`, `rejeicaoNaoMexeNasListasDeOutrosCompradoresNemNaDoProprio`, `compradorPodeEnviarDeNovoDepoisDeRodadaConcluida` | carac.: `63b58d8`, `bce97ed`, `0c5967c` | já cobertos | |
| RN-02, mensagem sem o valor rejeitado | `mensagemDeCompradorInvalidoNaoTrazOValorRejeitado`, `mensagemDeSkuInvalidoNaoTrazOValorRejeitado`, `mensagemDeQuantidadeForaDaFaixaNaoTrazOValorRejeitado`, `mensagemDeListaNulaOuGrandeNaoTrazDadosDaEntrada`, `mensagemDeListaDuplicadaNaoTrazOIdentificador` | carac.: `e9f251a` | as mensagens nasceram genéricas nos commits `feat:` de cada regra | |
| RN-02, log WARNING na rejeição | `cadaRejeicaoRegistraPeloMenosUmWarning` | `70e3aeb` | `8a5cd5c` | `2340259` |
| RN-02, log em uma linha, sem entrada bruta | `logDeRejeicaoNaoTrazOValorRejeitadoNemQuebraDeLinha`, `entradaComQuebrasDeLinhaNaoForjaLinhasNoLog` | carac.: `7ba83a0` | já coberto por `8a5cd5c` | |
| RN-02, aceitação sem WARNING e sem `System.out` | `listaAceitaNaoGeraWarningNemEscreveNoConsole` | `d56b7e0` | `f563f5a` | `2340259` |
| RN-02, cópia defensiva | `alterarOMapaDepoisDeReceberNaoMudaOQueFoiGuardado` | `eb71a91` | `cbbcaf6` | |
| RN-02, mapa alterado em outra thread (TOCTOU) | `mapaAlteradoEmOutraThreadNuncaGuardaItemInvalido` | `6f96641` (vermelho em 3 de 3 execuções) | `24e1d2d` | |
| RN-02, mapa que mente e mapa enorme | `mapaQueMenteNoEntrySetEmGetESizeGuardaSoOQueFoiValidado`, `entradaCujoValorMudaACadaLeituraNaoBurlaAValidacao`, `mapaEnormeERejeitadoSemVarrerTudo` | `6254265` (só o mapa enorme era vermelho, os outros dois eram carac.) | `2f11594` | |
| RN-02, mapa que quebra ao ser lido | `mapaQueLancaRuntimeExceptionAoIterarViraEntradaInvalidaSemVazarAMensagem`, `mapaMutadoDuranteAIteracaoComHashMapViraEntradaInvalida`, `mapaComChaveOuValorQueNaoSaoDoTipoDeclaradoViraEntradaInvalida`, `erroDaJvmNaoECapturadoNemVirouEntradaInvalida` | `a46277e` (3 vermelhos; o do `Error` já nasceu verde) | `71e9902` | |
| RN-02, lista guardada imutável | `listaGuardadaEImutavelParaQuemRecebeOLote` | `5b373f6` | `dfea65f` | `8151e91` |
| RN-02, concorrência | `duasThreadsDoMesmoCompradorExatamenteUmaListaEAceita`, `compradoresDiferentesEmParaleloNenhumaListaEPerdida` | `161976c`, `373decf` (vermelhos em 3 de 3 execuções) | `5973fc1` | |
| RN-02, fluxo completo | `casoFelizCompletoDoisCompradoresViramDoisPedidosComOsItensPedidos` | carac.: `2dbf705` | já coberto | |
| RN-03 | | | | |
| RN-04 | | | | |
| RN-05 | | | | |
| RN-06 | | | | |
| RN-07 | | | | |
| RN-08 | | | | |
| RN-09 | | | | |
| RN-10 | | | | |
| RN-11 | | | | |
| RN-12 | | | | |

A RN-10 ficou vazia porque é do pacote 6. O que deixei escrito para ela está na seção 7.

## 4. Defesas: técnica, lugar, ataque e teste

| Técnica defensiva | Onde foi aplicada | Problema que evita | Teste que ataca a defesa | Custo / efeito colateral |
|---|---|---|---|---|
| Barricada | `ValidadorEntrada.validarComprador` e `ListaDeCompras.de`, chamados no começo de `receberLista` | Dado ruim entrar em `listas` e estourar mais tarde, no lote ou na compra | `rejeitaCompradorComMaiusculaOuAcento`, `umSkuInvalidoEntreValidosRejeitaAListaInteiraSemGuardarNada` | Toda entrada paga a validação, mas são no máximo 20 itens |
| Fail fast / pré-condição | `validarComprador` rejeita nulo na primeira linha; `copiar` rejeita mapa nulo antes de qualquer leitura | Seguir com dado inválido e falhar longe da causa | `rejeitaCompradorNulo`, `rejeitaMapaNulo` | Quem chama precisa tratar a exceção |
| Asserção | Não aplicada neste pacote | | | Ver seção 5 |
| Exceção com contexto | `EntradaInvalidaException` com as mensagens `MSG_COMPRADOR_INVALIDO`, `MSG_LISTA_INVALIDA` e a de lista duplicada | `return` calado em lista nula; erro sem dizer qual regra caiu | `mensagemDeSkuInvalidoNaoTrazOValorRejeitado`, `mensagemDeListaDuplicadaNaoTrazOIdentificador` | O contexto é só a categoria, de propósito: sem o valor rejeitado |
| `matches` e `[0-9]` no lugar de `find` e `\d` | Padrões de comprador e SKU em `ValidadorEntrada` | Texto válido escondido dentro de texto inválido; `\n` no fim; dígitos de outros alfabetos | `rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio`, `rejeitaSkuComLetrasOuDigitosDeOutrosAlfabetos`, `rejeitaSkuComQuebraDeLinhaOuEspacoNasBordas` | Nenhum |
| Cópia defensiva em snapshot único, antes de validar | `ValidadorEntrada.copiar`, uma passada no `entrySet`, cada chave e valor lidos uma vez, parando ao passar de 20 | Chamador (ou outra thread) mudar o mapa depois da validação; mapa que mente em `size()` ou `get()`; mapa gigante | `alterarOMapaDepoisDeReceberNaoMudaOQueFoiGuardado`, `mapaAlteradoEmOutraThreadNuncaGuardaItemInvalido`, `mapaQueMenteNoEntrySetEmGetESizeGuardaSoOQueFoiValidado`, `entradaCujoValorMudaACadaLeituraNaoBurlaAValidacao`, `mapaEnormeERejeitadoSemVarrerTudo` | Uma cópia de até 20 itens por chamada |
| Tratamento de mapa que quebra ao ser lido | `catch (RuntimeException)` em `copiar`, que vira `EntradaInvalidaException` sem repetir a mensagem original | Exceção do mapa do atacante escapar da barricada, com texto que ele controla | `mapaQueLancaRuntimeExceptionAoIterarViraEntradaInvalidaSemVazarAMensagem`, `mapaMutadoDuranteAIteracaoComHashMapViraEntradaInvalida`, `mapaComChaveOuValorQueNaoSaoDoTipoDeclaradoViraEntradaInvalida` | Um mapa defeituoso de boa fé também é recusado |
| Imutabilidade | `ListaDeCompras` guarda `Collections.unmodifiableMap` sobre uma cópia que ninguém mais referencia | Quem recebe a lista alterá-la depois | `listaGuardadaEImutavelParaQuemRecebeOLote` | Nenhum |
| `try-with-resources` | Não é do pacote 2 | | | Pacote do JDBC |
| Consulta parametrizada | Não é do pacote 2 | | | Pacote do JDBC |
| Log seguro | `rejeitar(categoria)` com `java.util.logging`, texto fixo `"Entrada rejeitada: " + categoria` | Log injection e vazamento da entrada bruta (o `println` do legado) | `logDeRejeicaoNaoTrazOValorRejeitadoNemQuebraDeLinha`, `entradaComQuebrasDeLinhaNaoForjaLinhasNoLog`, `listaAceitaNaoGeraWarningNemEscreveNoConsole` | O log diz a categoria da rejeição, não qual valor falhou |
| Atomicidade (`synchronized`) | `synchronized (listas)` em volta de `containsKey` e `put` em `receberLista` | Duas threads do mesmo comprador passando juntas na checagem (check-then-act); `LinkedHashMap` corrompido por escrita concorrente | `duasThreadsDoMesmoCompradorExatamenteUmaListaEAceita`, `compradoresDiferentesEmParaleloNenhumaListaEPerdida` | Trava curta, só em volta da checagem e da gravação |

## 5. Onde NÃO aplicamos defesa (e por quê)

_Defesa em excesso também é defeito. Cite pelo menos três lugares onde o grupo decidiu **não** validar ou **não** capturar algo, com a justificativa._

Do pacote 2:

* **Não capturo `Error`.** Em `ValidadorEntrada.copiar` só `RuntimeException` do mapa vira `EntradaInvalidaException`. `OutOfMemoryError` e semelhantes não são entrada inválida, e esconder isso seria pior (teste `erroDaJvmNaoECapturadoNemVirouEntradaInvalida`).
* **Não encadeio a causa da exceção do mapa.** A causa poderia trazer texto do mapa do atacante, então a exceção sai só com a mensagem genérica.
* **Não sanitizo a entrada para logar, simplesmente não a logo.** O log tem texto fixo, então não há o que sanitizar nem como forjar linha.
* **A validação fica fora do `synchronized`.** A trava cobre só a checagem de duplicidade e a gravação. Validar sem trava não corrompe nada, e um mapa hostil e lento não prende os outros compradores.
* **Não usei `assert`.** Entrada de fora não pode depender de asserção, que se desliga com a JVM. Usei exceção.
* **Não uso `size()` do mapa recebido para decidir nada.** Ele pode mentir. O limite de 20 vale sobre os itens realmente lidos.
* **Não revalido dentro de `ListaDeCompras` nem depois da barricada.** Quem recebe uma `ListaDeCompras` já sabe que ela é válida.

## 6. Decisões difíceis e divergências do grupo

_Pelo menos duas decisões em que houve discordância, as alternativas e o critério usado._

Decisões do pacote 2, todas decididas com o grupo e aprovadas por mim (Larissa):

1. **Mapa que lança `RuntimeException`: propagar ou virar `EntradaInvalidaException`?** Ficou decidido converter. Critério: a entrada é desconfiada, então um mapa que quebra ao ser lido (inclusive `ConcurrentModificationException` e chave de tipo errado) é entrada inválida, rejeitada sem rastro. `Error` não é capturado e continua propagando. Commits `a46277e` (testes) e `71e9902` (correção).
2. **Thread-safety: onde parar?** Ficou decidido travar só `receberLista`, que é o que o pacote 2 controla (verificar e guardar a lista), e não mexer em `fecharRodada`, que é de outro pacote. A validação e o snapshot ficam fora da trava. Commit `5973fc1`.
3. **Mapa gigante: rejeitar quando?** Ficou decidido rejeitar ao ler o 21º item, sem varrer o resto e sem confiar em `size()`. Alternativa descartada: copiar tudo e só então contar, o que deixaria um atacante gastar tempo e memória. Commits `6254265` (teste) e `2f11594`.
4. **Como tratar a rejeição na mensagem e no log?** Mensagem e log fixos, sem o valor. Alternativa descartada: sanitizar o valor e incluí-lo. Critério: o valor pode ser o ataque (log injection) ou dado sensível, como diz a RN-02.
5. **Validador simples primeiro ou tipos fortes desde o início?** Comecei com `ValidadorEntrada` (`26139e9`) e só no refactor criei `ListaDeCompras` (`8151e91`, nenhum teste alterado). Critério: TDD em passo pequeno, comportamento verde primeiro e estrutura depois, com os testes protegendo.

**Trecho em par com Thiago Tonin:** a cópia defensiva e o mapa que muda ou mente. Eu e o Thiago Tonin fizemos juntos todos os itens da programação em pares. Os commits desse trecho levam o `Co-authored-by` dele: `eb71a91`, `cbbcaf6`, `6f96641`, `24e1d2d`, `6254265` e `2f11594`.

## 7. Limitações conhecidas

_O que o sistema ainda não protege. Honestidade vale ponto na defesa._

Do pacote 2:

* **`fecharRodada` ficou como estava.** Ele lê e limpa `listas` sem a trava, então uma rodada fechada enquanto outra thread envia lista não está protegida. Deixei de fora porque o ciclo da rodada (RN-10) é do pacote 6, e travar só um dos lados pela metade daria uma falsa sensação de segurança.
* **RN-10 tem um teste `@Ignore`.** `rodadaSoComCompradorRejeitadoContinuaSemListas` (commit `0c5967c`) espera `IllegalStateException` de `fecharRodada` sem listas, o que o legado ainda não faz. Ele documenta o que depende do pacote 6 e está desligado com `@Ignore` até lá.
* **`Mercado` e as classes de cotação e compra não foram tocadas.** `Mercado` e as exceções foram entregues prontas, e cotação, compra e persistência são de outros pacotes. No `EntradaTest` uso só `MercadoFalso` e `RepositorioEmMemoria` (dublês de teste, `bb7e147`) para observar o efeito pela rodada fechada.
* **Campos públicos e `contador` estático seguem como no legado** (`listas`, `mercados`, `repo`, `static int contador`). É smell de campo público e fica para o pacote que cuida disso.
* Os testes de concorrência e de mapa alterado em outra thread são probabilísticos no vermelho: a thread pode, por sorte, não pegar a janela. Nos commits `6f96641`, `161976c` e `373decf` o vermelho apareceu em 3 de 3 execuções. O verde vem da construção (snapshot único e trava curta), não da sorte.
* Vários testes já nasceram verdes (`95308c7`, `09c6c3c`, `6ef43a1`, `bb7e147`, `63b58d8`, `bce97ed`, `0c5967c`, `e9f251a`, `7ba83a0`, `2dbf705`). Servem como proteção contra regressão, não como vermelho de TDD.
* Valido só tamanho e formato do SKU. Não sei se ele existe no catálogo, isso é de outro pacote.

## 8. Quem fez o quê

| Integrante | Principais contribuições (commits, testes, partes do código) |
|---|---|
| Larissa Gomes Silva | Pacote 2 (Entrada): `ValidadorEntrada`, `ListaDeCompras` e as mudanças em `receberLista`; 54 testes em `EntradaTest` (um deles `@Ignore`); 49 commits na branch, de `28491cc` a `d793deb`, com `test:` antes de cada `feat:` ou `fix:` (os de caracterização estão marcados na seção 3). |
| Thiago Tonin | Programação em pares comigo em todos os itens do trecho de cópia defensiva e mapa hostil: `eb71a91`, `cbbcaf6`, `6f96641`, `24e1d2d`, `6254265`, `2f11594`. |
| _(demais integrantes)_ | _(outros pacotes)_ |
