# Emoji Fusion Mix 1.3

Aplicativo Android nativo para criar combinações com **exatamente dois emojis**. O botão **Fazer fusão** permanece fixo na parte inferior enquanto você navega pelo catálogo.

## O que mudou na versão 1.3

- Catálogo filtrado para manter somente os **619 emojis que possuem registros de fusão no índice do Emoji Kitchen**.
- Removidos os 3.344 itens que não possuem registro próprio de compatibilidade e, portanto, não podiam ser usados pelo mecanismo de fusão do aplicativo.
- Categoria Bandeiras removida da navegação porque nenhum emoji dessa categoria possui registro de fusão no banco integrado.
- Validação automática antes da compilação: o GitHub Actions confere que cada emoji do catálogo está registrado no banco e que nenhum emoji registrado foi omitido.

## Recursos mantidos

- Seleção limitada a dois emojis por vez.
- Busca por símbolo, nome em inglês e aliases comuns em português.
- Oito categorias com emojis registrados para fusão.
- Consulta do índice de compatibilidade e da data do adesivo.
- Carregamento do adesivo do Emoji Kitchen para duplas compatíveis.
- Prévia alternativa para duplas sem arte e mensagem distinta para falhas de rede.
- Coleção local com abertura e remoção individual.
- Exportação PNG.
- Fonte Noto Emoji incorporada para renderização do catálogo.
- Carregamento progressivo do catálogo em lotes de 120 itens.
- Android 8.0 (API 26) ou superior.

## Importante sobre compatibilidade

Os 619 emojis restantes possuem pelo menos um registro de fusão no banco integrado. Isso não significa que todas as combinações possíveis entre eles tenham adesivo: a compatibilidade continua sendo verificada para cada dupla. Quando uma dupla específica não possui adesivo, o aplicativo informa isso sem inventar uma arte oficial.

## Gerar o APK

Abra o projeto no Android Studio com Android SDK 35 e execute **Build > Build APK(s)**, ou:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions executa primeiro `tools/validate_emoji_catalog.py`, compila o APK e publica a versão de depuração na Release `v1.3`.

## Dados e licenças

- **Índice de compatibilidade do Emoji Kitchen:** `compatibility.json` do projeto [MattFor/emoji-mixer](https://github.com/MattFor/emoji-mixer), revisão `b816d37a267dbbfe3bac52ecae01911a15bd09ba`, sob licença MIT.
- **Fonte Noto Emoji:** [Google Noto Emoji](https://github.com/googlefonts/noto-emoji), SIL Open Font License 1.1.
- **Catálogo Unicode:** [unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset), revisão `a33bbf6`, Unicode License V3.

Os avisos estão na pasta `licenses/` e nos assets do aplicativo. Os adesivos são servidos diretamente pelo Google `gstatic.com` quando uma combinação é solicitada.

## Testes recomendados

1. Confirme que o catálogo mostra 619 emojis e não apresenta a categoria Bandeiras.
2. Pesquise por `coração`, `gato`, `fogo` e pelo símbolo `❤️`.
3. Teste uma dupla compatível, por exemplo 😀 + 🔥, com internet ativa.
4. Teste uma dupla compatível sem internet e confirme que aparece a falha de download.
5. Teste dois emojis individualmente registrados cuja dupla não seja compatível e confirme a mensagem correta.
6. Salve A + B e tente salvar B + A: a coleção não deve duplicar a combinação.
7. Exclua apenas um item da coleção, reabra outro e exporte um PNG.
8. Navegue pelos lotes de emojis e confirme que o catálogo completo termina nos 619 itens.
