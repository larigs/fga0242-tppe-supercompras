# Pacote 2: prova de que os testes de caracterização conseguem falhar

Alguns testes do pacote 2 já passavam no momento em que foram escritos, porque o código legado
já tinha aquele comportamento. Eles estão marcados como caracterização nos commits. Para mostrar
que não são testes que passam sempre, cada um foi submetido a uma mutação: quebra proposital da
regra que ele protege, execução do `./test.sh` e desfazer a quebra. Em todos os casos o teste
alvo ficou vermelho. A mutação nunca foi commitada.

Como repetir na defesa (cerca de 10 segundos): editar a linha indicada, rodar `./test.sh`, ver o
teste alvo falhar e desfazer com `git checkout -- <arquivo>`.

| Commit test: que já nascia verde | Mutação (arquivo) | Teste alvo que ficou vermelho |
|---|---|---|
| 95308c7 comprador de 3 caracteres | `TAMANHO_MINIMO_COMPRADOR = 3` vira `4` (ValidadorEntrada) | aceitaCompradorComTresCaracteres |
| 09c6c3c fronteiras de 3 e 30 | `TAMANHO_MAXIMO_COMPRADOR = 30` vira `29` (ValidadorEntrada) | aceitaCompradoresNasFronteirasEComCaracteresPermitidos |
| 6ef43a1 classes de ataque ao comprador | regex passa a aceitar maiúscula (ValidadorEntrada) | rejeitaCompradorComMaiusculaOuAcento |
| 6ef43a1 (quebra de linha) | `matches()` trocado por `find()` no comprador (ValidadorEntrada) | rejeitaCompradorComQuebraDeLinhaNoFimOuNoMeio e entradaComQuebrasDeLinhaNaoForjaLinhasNoLog |
| bb7e147 SKU inválido entre válidos | validarLista passa a conferir só o primeiro item (ValidadorEntrada) | umSkuInvalidoEntreValidosRejeitaAListaInteiraSemGuardarNada |
| 63b58d8 segunda lista não altera a primeira | `if (listas.containsKey(...))` vira `if (false)` (SistemaCompras) | segundaListaRejeitadaNaoAlteraAPrimeira |
| bce97ed entrada inválida não deixa rastro | grava a lista antes de validar (SistemaCompras) | listaInvalidaNaoConsomeOIdentificadorDoComprador e rejeicaoNaoMexeNasListasDeOutrosCompradoresNemNaDoProprio |
| e9f251a mensagem sem o valor rejeitado | mensagem da rejeição passa a incluir o comprador (SistemaCompras) | mensagemDeCompradorInvalidoNaoTrazOValorRejeitado e mais 2 |
| 7ba83a0 log em uma linha, sem entrada bruta | log com quebra de linha e conteúdo repetido (SistemaCompras) | logDeRejeicaoNaoTrazOValorRejeitadoNemQuebraDeLinha e entradaComQuebrasDeLinhaNaoForjaLinhasNoLog |
| 2dbf705 caso feliz completo | lista aceita deixa de ser guardada (SistemaCompras) | casoFelizCompletoDoisCompradoresViramDoisPedidosComOsItensPedidos |

Observações:

- Uma mutação costuma derrubar vários testes de uma vez (por exemplo, mudar o tamanho mínimo do
  comprador derruba 22 dos 54, porque quase todo teste usa um comprador de 3 caracteres). A
  tabela mostra o teste alvo, que é o que a defesa precisa apontar.
- O teste do commit 0c5967c (`compradorPodeEnviarDeNovoDepoisDeRodadaConcluida`) está ativo e
  passa. O teste marcado `@Ignore` é `rodadaSoComCompradorRejeitadoContinuaSemListas`, por
  depender do `fecharRodada`, que é do pacote 6 (RN-10). Ele fica fora desta prova.
- Os demais testes (a maioria) nasceram vermelhos: o resultado do `./test.sh` no commit
  `test:` falhou antes de o commit `feat:` ou `fix:` seguinte fazê-lo passar.
