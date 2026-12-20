# 0007 — Erros próximos e erro na última nota, no modo espera

- **Status:** decidida por enquanto: opção A, em observação
- **Data:** 2026-12-14
- **Iteração:** 2, parte C (PR #6), depois dos 3 ciclos de revisão

## Contexto
- No modo espera, o app espera cada nota. Se o aluno erra e segue lendo o livro sem olhar o
  celular, o app ficava para trás dele: um erro virava vários, e no fim a tela parecia travada
  (relato do agente usuario, ciclos 1 e 2).
- No ciclo 3, o professor decidiu pela **ressincronia** (ADR 0004, seção 9): depois de um erro, se
  o aluno toca em ordem 3 passos seguidos do trecho, sem tecla errada entre eles, o app o acompanha
  e só a nota que ficou para trás perde o acerto. A Preparação passou a dizer "Se errar, siga em
  frente, sem voltar: o app acompanha você."
- O caso de um erro só ficou resolvido e justo ("31 de 32", aprovada; agente usuario: nota 4 de 5).
- Sobraram dois casos, que o agente usuario ainda marca como GRAVE e o senior como IMPORTANTE:
  1. **Dois erros próximos.** O aluno erra, toca uma ou duas notas certas e erra de novo antes de
     completar os 3 passos. A sequência quebra e o app volta à espera estrita: fica para trás, e as
     notas certas depois do erro passam a contar como erradas. No fuzz do senior (fase 1), 54 de 81
     casos assim não terminam junto com o aluno.
  2. **Erro na última nota.** Se o passo devido é o último, a espera é estrita: o aluno que
     "acabou o livro" vê "Repetição 4 de 4 · Nota 8 de 8" parada até tocar a nota que falta.
- Nos dois, o aviso da tela ("É o mi, dedo 2.", "Confira no livro.") parece pedir para voltar,
  enquanto a Preparação diz para seguir.
- Os 3 ciclos de revisão do PR #6 acabaram (CLAUDE.md): a divergência fica registrada aqui e vai ao
  Matheus, que testa o PR no piano real.

## Opções
- **A. Deixar como está.** Dois erros em 3 notas e erro na última nota são raros num aluno que já
  passou pelas fases de uma mão; o teste real mostra se acontecem.
- **B. Ressincronizar também a partir do erro que quebrou a sequência.** As candidatas passam a
  nascer da posição em que o aluno está (não só da espera estrita), então dois erros próximos
  custam duas notas, e o app continua junto. Mexe no alinhador de novo: exige regras do professor
  e uma revisão cuidadosa do senior (o invariante de término tem de continuar valendo).
- **C. Fechar a execução pelo aluno no fim.** Quando o aluno para com notas pendentes no último
  passo (ou o app ficou para trás), um botão "Terminei" encerra a execução, e as notas que faltam
  contam como perdidas. Resolve o "app travado" no fim, mas não o meio da execução.
- **D. Um sinal além do texto** quando o app fica esperando (som discreto ou vibração). Hoje a regra
  3 do CLAUDE.md só proíbe sons de vitória; um som de erro é decisão do Matheus (já no BACKLOG).

## Recomendação
Testar primeiro (opção A) e decidir com os dados: os eventos brutos de cada execução ficam salvos,
então qualquer regra nova pode recalcular as execuções do teste. O veredito salvo não muda depois
(ADR 0005); uma correção futura só pode recalcular para dar fase, nunca para tirar, com aviso. Por
isso, o teste vale mais no PianoCoach (PR), que guarda os dados à parte. Se os dois casos aparecerem no uso
real, a recomendação é **B** (com as regras do professor) e, se o fim ainda confundir, **C**.

## Decisão
O Matheus testou o PR #6 no piano real (20/12/2026): aprovou a fase 1, viu os avisos de
nota errada na tela e pediu o merge (build-60). Fica a **opção A**: nada muda agora. Se dois
erros próximos ou o erro na última nota atrapalharem no uso real, a próxima mudança é a **B**, com
as regras do professor (BACKLOG, "Depois do teste do Matheus no piano").
