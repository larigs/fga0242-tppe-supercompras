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
