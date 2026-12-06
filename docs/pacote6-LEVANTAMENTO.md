# Pacote 6: levantamento inicial (Compra e rodada, RN-08 e RN-10)

Material de estudo do dono do pacote 6. Feito em 01/12, sobre a `main` em `d33d097`
(pacote 2 já integrado; pacote 4 ainda no PR #2, branch `pacote-4-dinheiro`).

## 1. O problema em uma frase

O sistema junta as listas num lote, cota em vários mercados, **compra num só**, divide entre os
compradores e grava. O pacote 6 é dono de duas pontas desse fluxo:

- **RN-08**: a compra com *fail-over* (tentar do mais barato ao mais caro até um aceitar);
- **RN-10**: o ciclo de vida da rodada (quando as listas são consumidas) e a falha de persistência.

## 2. O que as regras pedem (lidas com lupa)

### RN-08 · Compra e fail-over

| # | Exigência | Como vira teste |
|---|---|---|
| 1 | Percorrer cotações válidas da **menor para a maior** (RN-05/RN-06) | o mais barato falha, o segundo compra; o terceiro nunca é chamado |
| 2 | Falha = `MercadoIndisponivelException`, qualquer `RuntimeException`, ou protocolo **nulo ou em branco** | um dublê para cada tipo de falha |
| 3 | Na primeira compra boa, **para**: nunca compra de dois mercados | contar chamadas a `comprar` em cada dublê |
| 4 | **Nunca tenta o mesmo mercado duas vezes** | mesma instância duas vezes na lista de mercados |
| 5 | `Error` **propaga** | dublê que lança `Error` (ex.: `OutOfMemoryError`), `assertThrows` |
| 6 | `lote` e `preços` entregues a `comprar` são **imutáveis**; `preços` só com SKUs do lote | dublê que tenta `put` / guarda as chaves recebidas |
| 7 | Nenhuma cotação válida → `SemCotacaoValidaException` | todos os mercados desqualificados (e lista de mercados vazia) |
| 8 | Cotação válida mas nenhuma compra aceita → `CompraNaoRealizadaException` | todos falham em `comprar` |
| 9 | Nos casos 7 e 8 **as listas continuam pendentes** e `fecharRodada()` pode ser chamado de novo | falha, conserta o dublê, fecha de novo e recebe os pedidos |

### RN-10 · Encerramento da rodada e persistência

| # | Exigência | Como vira teste |
|---|---|---|
| 1 | Compra confirmada → rodada encerrada, listas **consumidas** | fechar duas vezes seguidas |
| 2 | `fecharRodada()` **sem listas pendentes** → `IllegalStateException` (inclusive logo após sucesso) | sistema novo; e depois de uma rodada boa. Já existe um `@Ignore` esperando por isso em `EntradaTest.rodadaSoComCompradorRejeitadoContinuaSemListas` |
| 3 | Pedidos ao repositório **um a um, em ordem crescente de comprador** | repositório-espião que registra a ordem |
| 4 | Falha de um pedido **não impede** os demais | repositório que falha só para `bia`; `ana` e `caio` gravados |
| 5 | Ao final, `PersistenciaException` com **protocolo e nome do mercado** na mensagem | `getMessage().contains(...)` |
| 6 | **Causa** = primeira falha original; as demais em **suprimidas** | `getCause()` e `getSuppressed()` |

## 3. Como o legado faz hoje (`SistemaCompras.fecharRodada`, na `main`)

| Linha | O que faz | Qual regra quebra |
|---|---|---|
| 15, 55 | `static int contador` incrementado e nunca lido | smell: estado estático / código morto |
| 12-14 | `mercados`, `repo`, `listas` são campos **públicos** | smell: campos públicos (qualquer um limpa `listas`) |
| 54 | não verifica se há listas | RN-10.2: devolve resultado vazio em vez de `IllegalStateException` |
| 86 | `catch (Throwable t)` na cotação | engole `Error` (RN-04, pacote 3, mas a mesma ideia vale na compra) |
| 99 | compra **só** do vencedor; se ninguém cotou, `vencedor` é `null` → `NullPointerException` | RN-08.1, RN-08.7 |
| 100-101 | `catch (Exception e) { e.printStackTrace(); }` e segue com `protocolo == null` | RN-08.2 e 8.8: gera pedidos com id `"null-ana"` |
| 108-110 | pede o frete **de novo** depois da compra e engole a falha num `catch` vazio | se falhar, `NullPointerException` depois da compra feita |
| 136 | `repo.salvar(p)` dentro do laço, na ordem de chegada; a primeira falha aborta tudo | RN-10.3, 10.4, 10.5, 10.6 |
| 139 | `listas.clear()` só no fim | se a gravação falhar, as listas ficam pendentes e uma nova chamada **compra de novo** (compra duplicada) |

Smells do trecho (candidatos aos "dois smells com antes e depois" do pacote 6):

- **Método longo / responsabilidades misturadas**: `fecharRodada` agrupa, cota, compra, fraciona e
  grava (~90 linhas). Refatoração: *Extract Method*.
- **Exceção engolida** (`printStackTrace`, `catch` vazio): erro escondido. Refatoração: capturar só o
  que se sabe tratar e falhar com exceção de contexto.
- **`null` como sinal** (`vencedor == null`, `protocolo == null`): *Replace Error Code with Exception*.
- **Estado estático** (`contador`): *Remove Dead Code*.
- **Campos públicos** (`listas`, `mercados`, `repo`): *Encapsulate Field* (e `final`).

## 4. Como o trabalho e a revisão estão sendo feitos

- **Uma branch por pacote**, PR para a `main`, revisado pelo par. O par do 6 é o **7 (Banco)**.
- **PR #1 (pacote 2, Larissa)**: mesclado. Revisão de `audittmega`, aprovada, com 54 testes OK no JDK 17
  e uma lista de pontos. Dois deles caem no nosso pacote:
  - `synchronized (listas)` trava um campo público e não `final`, e `fecharRodada` lê e limpa `listas`
    **sem** a trava: "a atomicidade vale pela metade até lá" (pacote 6);
  - sugestão de **um único `RELATORIO.md` com uma seção por pacote** (é o que os pacotes 2 e 4 fizeram).
- **PR #2 (pacote 4, Felipe)**: aberto, ainda sem revisão. Mexe no **mesmo método** (`fecharRodada`):
  troca `double` por `BigDecimal`, cria `TotalMercado` (`calcular`, `ehMelhor`) e ordena os pedidos
  **depois** de salvar. Importa para nós porque:
  - o fail-over precisa de **todas** as cotações ordenadas, e o `ehMelhor` do pacote 4 só guarda a
    melhor. Vamos precisar de um `Comparator` (total, depois nome) que reaproveite `ehMelhor`/RN-06;
  - a ordem de gravação (RN-10.3) tem que ser a ordem por comprador, antes do `salvar`.
- Padrão de processo que os PRs seguem (e o professor lê no `git log`):
  `test:` (vermelho) → `feat:`/`fix:` (verde) → `refactor:` (sem tocar teste). Testes que já nascem
  verdes viram "caracterização" e a Larissa provou por mutação que eles conseguem falhar
  (`docs/pacote2-MUTACOES.md`). Vale repetir isso.
- Testes existentes: `ContratoApiTest` (não mexer) e `EntradaTest` (pacote 2, com `MercadoFalso` e
  `RepositorioEmMemoria` próprios, privados à classe). O pacote 4 cria `DinheiroTest` com os seus.
  Os dublês "oficiais" (hostil, lento, que altera o mapa) são do pacote 1 e **ainda não existem** na `main`.

## 5. Dependências com outros pacotes

```
 pacote 2 (listas) -> pacote 3 (lote, cotação válida) -> pacote 4 (total, ordem)
        -> [PACOTE 6: compra com fail-over] -> pacote 5 (fracionamento) -> [PACOTE 6: gravar] -> pacote 7 (JDBC)
```

Nenhuma dependência impede começar: com dublês que cotam certo e um repositório em memória, o primeiro
ciclo TDD roda sozinho. O risco real é de **merge**: os pacotes 3, 4, 5 e 6 mexem todos em `fecharRodada`.

### De quem dependemos

| Pacote | O que precisamos | Força | Como seguir sem ele |
|---|---|---|---|
| 3 · Lote e cotação | Lista de **cotações válidas** (separa `SemCotacaoValida` de `CompraNaoRealizada`); lote imutável; preços copiados só com SKUs do lote | forte | tratar como válido quem cotou sem lançar; trocar pela validação dele depois |
| 4 · Dinheiro | **Ordem** das cotações (total, depois nome) | forte | o PR #2 só guarda a melhor (`ehMelhor`); precisamos de um `Comparator` sobre a lista inteira |
| 2 · Entrada | listas pendentes e a trava `synchronized (listas)` | fraca | já está na `main` |
| 1 · Base | dublês de mercado | fraca | escrever os nossos |
| 7 · Banco | `salvar` que **lança** `PersistenciaException` | fraca nos testes, forte na integração | repositório em memória que falha de propósito |

### Quem depende de nós

| Pacote | O que usa | Cuidado |
|---|---|---|
| 5 · Fracionamento | preços e frete **de quem vendeu** | com fail-over pode ser o segundo mais barato, não o melhor |
| 4 · Dinheiro (RN-09) | vencedor, protocolo, `totalLote`, id do pedido | no PR #2, `r.totalLote = melhorTotal` assume que o mais barato vendeu: avisar na revisão |
| 7 · Banco | nosso laço chama o `salvar` dele e agrega as falhas | se o `salvar` engolir o erro (legado), a RN-10 nunca vê falha |
| 2 · Entrada | `@Ignore` em `rodadaSoComCompradorRejeitadoContinuaSemListas` espera nosso `IllegalStateException` | tirar o `@Ignore` quando implementarmos |
| 8 · Qualidade | integração e seção do pacote 6 no `RELATORIO.md` | — |

### O que combinar

1. Com 3 e 4: o formato do que chega até nós (lista de cotações validadas com mercado, preços, frete e total, mais a ordem).
2. Com 5: fracionar sobre a cotação de quem vendeu.
3. Com 7 (nosso par): `salvar` lança, nunca engole, e não deixa lixo no banco.
4. Com 8: quebrar `fecharRodada` em passos (`agruparLote`, `cotar`, `comprar`, `fracionar`, `gravar`)
   para que cada pacote edite o seu.

## 6. Decisões que vamos ter que tomar (e defender)

1. **Quando consumir as listas**: logo após a compra confirmada (antes de fracionar e gravar). Senão,
   uma falha de banco faz a próxima chamada comprar de novo.
2. **"Mesmo mercado"**: mesma instância (identidade) ou mesmo `nome()`? A regra fala em mercado, não em nome.
3. **O que capturar em `comprar`**: `MercadoIndisponivelException | RuntimeException` (literal da regra)
   ou `Exception` (pega também exceção checada lançada às escondidas). `Error` nunca.
4. **Concorrência**: `fecharRodada` precisa usar a mesma trava de `receberLista`? Duas chamadas
   simultâneas poderiam comprar duas vezes. E uma lista que chega durante a cotação entra nesta rodada
   ou na próxima?
5. **Mensagem da `PersistenciaException`**: precisa conter o nome do mercado, que é dado externo e pode
   ter quebra de linha (RN-11). Na exceção vai literal (para reconciliar); no **log**, sanitizado.
6. **`IllegalStateException`**: é pré-condição sobre o **estado** do objeto (por isso não é
   `IllegalArgumentException` nem `EntradaInvalidaException`). Pergunta clássica da defesa.

## 7. Perguntas que o professor pode fazer no nosso trecho

- "Por que `Error` não é capturado aqui e `RuntimeException` é?"
- "Mostre o teste que prova que você nunca compra de dois mercados."
- "Se o banco cair no meio, o que acontece com as listas? E se eu chamar `fecharRodada` de novo?"
- "Por que a causa é a primeira falha e não a última? O que são exceções suprimidas?"
- "Isso é validação, pré-condição, asserção ou tratamento de exceção?" (apontando o `IllegalStateException`)
- "Que smell era o `catch` com `printStackTrace`? Qual refatoração?"

## 8. Ambiente (verificado em 01/12)

- `java` no PATH é o **Java 8** (não serve). Há um **JDK 21** em `C:\Users\User\.jdks\jdk-21.0.13.1+2`,
  que compila com `--release 17` (é o que o enunciado pede).
- `libs/` está **sem os três `.jar`** (`libs/LEIAME.txt` diz onde baixar).
- `test.sh` usa `:` no classpath; no Windows o `java` exige `;`. No Git Bash ele não roda como está;
  usar os comandos da seção 10 do README.
- Os testes **não foram rodados** neste levantamento.
