# Sobre o histórico do pacote 2

- A branch `pacote2-entrada` foi a primeira versão do pacote 2. Depois dela, a parte foi refeita
  do zero na `pacote2-v2`, com o ciclo `test:` antes de `feat:`/`fix:` visível commit a commit.
  É por isso que os commits de código da v2 têm datas muito próximas (20/11, entre 16:40 e
  16:52): é uma reescrita guiada pelo que já se sabia da primeira versão, não uma sequência de
  dias de trabalho.
- A `pacote2-v2` não tinha ancestral comum com a `main` (que traz o material da matéria). O PR
  usa a branch `pacote2-v2-pr`, que é a v2 mais um commit de merge de históricos não relacionados.
  Por isso o `git log` mostra duas raízes. Os hashes citados no PR e nos docs continuam válidos.
- O texto de cada commit `test:` e do `feat:`/`fix:` seguinte mostra a ordem vermelho, verde,
  refatora. A prova de que os testes de caracterização conseguem falhar está em
  `docs/pacote2-MUTACOES.md`.
