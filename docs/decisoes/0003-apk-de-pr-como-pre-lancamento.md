# 0003 — APK de PR como pré-lançamento, instalado ao lado do app normal

- **Status:** aceita
- **Data:** 2026-12-10
- **Iteração:** 1 (antecipa a T2.0 do `BACKLOG.md`)

## Contexto
- O Matheus testa cada PR no piano real antes do merge. Até aqui, o APK do PR ficava só como
  artifact da execução no Actions (um `.zip`, que exige login no GitHub) e, instalado, substituiria
  o app normal: mesmo `applicationId` e mesma chave.
- A T2.0 pede o sufixo `.pr` antes da T2.4 (Room): uma migração de banco de um PR ainda aberto não
  pode tocar nos dados reais.
- A versão de teste (APK debug, com o teclado virtual) tinha o mesmo `applicationId` do release e
  outra chave: não instalava nem por cima nem ao lado do app normal.

## Decisão

### 1. Pré-lançamento por PR
Em PR do próprio repositório, o CI (`.github/workflows/ci.yml`, job `pre-lancamento`) publica o
APK como **pré-lançamento** (*pre-release*) do GitHub:
- tag `pr-<número do PR>`, apontando para o commit do PR (head);
- título `PianoCoach PR #<número> (build-<n>)`;
- arquivo `PianoCoach-PR-<número>-build-<n>.apk`, com notas curtas em pt-BR (o que é, que instala
  ao lado do app normal, onde ver o que testar);
- um por PR: cada push novo apaga o anterior (com a tag) e cria outro;
- quando o PR é fechado, com ou sem merge, o job `limpar-pre-lancamento` apaga o pré-lançamento e a
  tag, se existirem.

O artifact da execução continua sendo publicado. Só os jobs `pre-lancamento`,
`limpar-pre-lancamento` e `release` têm `contents: write`; o build continua só com leitura. PR de
fork não publica nada (não tem os secrets nem permissão de escrita).

### 2. "PianoCoach (PR)": outro app, mesmo código
O APK do PR é o release gerado com `-PbuildDePr=true`, que o CI passa só em `pull_request`:
- `applicationIdSuffix = ".pr"` (`io.github.onofrematheus.piano.pr`);
- nome **PianoCoach (PR)**, no ícone e no título do Início: `app/src/pr/res` entra nos recursos
  do release só nesse caso e sobrepõe o `app_name`;
- mesmo código e mesma chave fixa do release.

Valor diferente de `true` ou `false` é erro de build (`lerBuildDePr`, no `buildSrc`, com testes):
um erro de digitação no CI não pode gerar em silêncio um APK que substituiria o app normal.

### 3. "PianoCoach (teste)": a versão de teste
O APK debug ganha `applicationIdSuffix = ".debug"` e o nome **PianoCoach (teste)**
(`app/src/debug/res/values/strings.xml`). Ele continua sendo gerado só para o CI conferir que
compila; não é publicado.

| App | `applicationId` | Nome | De onde vem |
|---|---|---|---|
| normal | `io.github.onofrematheus.piano` | PianoCoach | Release `build-<n>` (push na `main`) |
| de PR | `io.github.onofrematheus.piano.pr` | PianoCoach (PR) | pré-lançamento `pr-<número>` |
| de teste | `io.github.onofrematheus.piano.debug` | PianoCoach (teste) | build local ou do CI (não publicado) |

### 4. `/releases/latest` não muda
O endereço que o app e o README indicam continua levando à última Release normal da `main`: o
GitHub não considera pré-lançamentos nem rascunhos para "latest". O job ainda passa
`--latest=false`, por garantia.

## Consequências
- Cada app tem os seus próprios dados: um PR pode migrar o banco (T2.4) sem tocar nos do app
  normal.
- O PianoCoach (PR) tem **a mesma assinatura** do app normal (mesma chave fixa). Por isso:
  - nada de `sharedUserId`: os dois apps passariam a dividir o mesmo usuário do Linux e os mesmos
    dados, o que desfaz a separação acima;
  - nada protegido por permissão de nível `signature` (permissões próprias, *content providers*,
    serviços ou *receivers* exportados) sem considerar que o app `.pr`, e com ele o código de um
    PR ainda não aprovado, também passa nessa checagem. Hoje o app não exporta nada além da
    tela inicial.
- O `versionCode` vem do `run_number`, compartilhado entre push e PR: cada atualização do PR tem
  número maior e instala por cima do PianoCoach (PR) anterior.
- O APK do PR é compilado a partir do *merge* do PR com a `main` (o padrão do `pull_request`), e a
  tag aponta para o commit do PR. As notas citam os dois commits. Se a `main` andar, os dois
  diferem até o próximo push no PR.
- Depois do merge, o PianoCoach (PR) continua instalado até o Matheus desinstalar; a página dele
  some.
- Enquanto o PR está aberto, o pré-lançamento e a tag `pr-<número>` aparecem na lista de Releases.
- O `pull_request` passa a escutar também `closed` (`types: [opened, synchronize, reopened,
  closed]`); nesse evento só a limpeza roda.
- `ux/telas.md` descreve a página do pré-lançamento e os nomes dos ícones.
