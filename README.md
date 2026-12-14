# Contas, Mercado e Outros

Apps Android simples para anotar gastos, feitos para quem não tem familiaridade com tecnologia:
letras e botões grandes, poucas perguntas, tudo separado por mês.

| App | Cor | O que anota | Formas de pagamento |
|---|---|---|---|
| **Contas** | Amarelo | Valor, o que pagou, banco, data | Nu AP, Nu eu, Nu Eliseu, PS, Dinheiro |
| **Mercado** | Azul | Valor, forma de pagamento, data | Ticket, Nu AP, Nu eu, PS, Dinheiro |
| **Outros** | Roxo pastel | Valor, o que comprou, forma de pagamento, data | Ticket, Nu AP, Nu eu, PS, Dinheiro |
| **Contas (simples)** | Amarelo | Descrição, valor a pagar, vencimento, pago/não pago e data do pagamento (sem forma de pagamento) | — |
| **Mercado (simples)** | Azul | Valor, nome do mercado, data da compra (sem forma de pagamento) | — |
| **Vendas** | Pink | Data da compra, cliente, produtos com valor (total somado), pagamento: pago/não pago, data e forma | Dinheiro, Pix + outras (opcional) |

Além desses, o módulo `tarefas/` gera mais dois apps (flavors `tarefas` e `agenda`):

- **Tarefas** (verde pastel, `br.com.minhastarefas`): lista com duas colunas, **Pendentes** e **Resolvidos** (setas ◀ ▶),
  caixinha para marcar como feita, lixeira para apagar e lembrete diário às 9h: "Você tem X tarefas pendentes".
  Data e hora são opcionais; com data, a tarefa avisa também na véspera e entra na ordem do dia.
- **Agenda Médica** (vermelho pastel, `br.com.minhastarefas.agenda`): o mesmo, para consultas e exames, com colunas
  **A fazer** e **Realizados**, data de realização obrigatória e hora opcional. Além do lembrete diário, avisa na
  véspera: "Amanhã às 14:00: Cardiologista".

Nos dois dá para adicionar novas opções de pagamento em "+ Outro banco..." / "+ Outra forma...".

## Como funciona

- A tela principal mostra um mês por vez (setas ◀ ▶), com o total do mês e a lista de gastos.
- Tocar em um gasto permite corrigir ou apagar.
- No **Contas**, cada anotação tem a caixinha **Pago**. Desmarcada, é só previsão: aparece em cinza e não entra no total nem no "Total por banco". Dá para marcar direto na lista.
- **Total por banco/pagamento** soma o mês por forma de pagamento.
- **Enviar o mês** manda a lista do mês em texto (WhatsApp, e-mail...). Serve de cópia, mas o app não lê de volta.
- No campo de valor, a tecla "." vira "," (o teclado numérico do Samsung não tem vírgula).

Os dados ficam só no aparelho (SQLite). Os apps são instalados separadamente e **não compartilham dados**.

Requisito: Android 6.0 (API 23) ou mais novo.

## Estrutura

Um único código gera todos os apps usando *product flavors* do Gradle:

```
app/src/main/       código e telas comuns (textos e cores padrão = Contas)
app/src/mercado/    textos, cores e formas de pagamento do Mercado
app/src/outros/     textos, cores e formas de pagamento do Outros
app/src/simples/    Contas sem forma de pagamento (para o aparelho com Android 13)
```

| Flavor | applicationId |
|---|---|
| `contas` | `br.com.minhascontas` |
| `mercado` | `br.com.minhascontas.mercado` |
| `outros` | `br.com.minhascontas.outros` |
| `simples` | `br.com.minhascontas.simples` |

Para mudar textos, cores ou a lista de pagamentos de um app, edite o `res/values/textos.xml` correspondente.

## Compilar e instalar

Precisa de JDK 17 e do Android SDK (platform 35, build-tools 35). Crie um `local.properties` com:

```
sdk.dir=/caminho/para/Android/Sdk
```

Depois:

```bash
./gradlew testContasDebugUnitTest :tarefas:testTarefasDebugUnitTest assembleDebug

adb install -r app/build/outputs/apk/contas/debug/app-contas-debug.apk
adb install -r app/build/outputs/apk/mercado/debug/app-mercado-debug.apk
adb install -r app/build/outputs/apk/outros/debug/app-outros-debug.apk
adb install -r app/build/outputs/apk/simples/debug/app-simples-debug.apk
adb install -r app/build/outputs/apk/mercadosimples/debug/app-mercadosimples-debug.apk
adb install -r app/build/outputs/apk/vendas/debug/app-vendas-debug.apk
adb install -r tarefas/build/outputs/apk/tarefas/debug/tarefas-tarefas-debug.apk
adb install -r tarefas/build/outputs/apk/agenda/debug/tarefas-agenda-debug.apk
```

`install -r` atualiza o app mantendo os dados anotados.

## Atenção: chave de assinatura

Os APKs são assinados com a chave de debug em `~/.android/debug.keystore` (fora do repositório).
Para atualizar os apps no tablet sem perder os dados, é preciso usar **a mesma chave**.
Guarde uma cópia desse arquivo; se compilar em outro computador, copie-o para lá antes.
