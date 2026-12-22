# Emoji Fusion Mix

Aplicativo Android nativo para criar combinações com **exatamente dois emojis**. A interface mantém o botão **Fazer fusão** fixo na parte inferior, mesmo enquanto você navega pelo catálogo. Busca, categorias, coleção local e exportação PNG continuam disponíveis.

## Como funciona

1. Escolha dois emojis no catálogo.
2. Toque em **Fazer fusão**.
3. O app consulta o índice de compatibilidade do Emoji Kitchen e, se a dupla tiver adesivo, carrega o PNG hospedado pelo Google.
4. Salve a combinação na coleção ou exporte a imagem.

Nem toda dupla de emojis tem arte no Emoji Kitchen. Quando não houver adesivo ou quando a conexão falhar, o app mostra uma prévia local dos dois emojis e informa claramente que ela é ilustrativa — não finge que a montagem é um adesivo oficial. A arte é carregada sob demanda de `gstatic.com`, não incorporada nem redistribuída no APK.

## Recursos

- Seleção limitada a dois emojis por vez.
- Catálogo Unicode Emoji 18.0 com busca e categorias.
- Consulta do índice de compatibilidade e da data do adesivo.
- Carregamento do adesivo do Emoji Kitchen para duplas compatíveis.
- Prévia ilustrativa para duplas sem arte ou sem conexão.
- Coleção local e exportação PNG.
- Fonte Noto Emoji incorporada para renderização do catálogo.
- Android 8.0 (API 26) ou superior. Internet é necessária apenas para baixar a arte real; catálogo e seleção continuam acessíveis offline.

## Gerar o APK

Abra o projeto no Android Studio com Android SDK 35 e execute **Build > Build APK(s)**, ou:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions também compila o APK.

## Dados e licenças

- **Índice de compatibilidade do Emoji Kitchen:** `compatibility.json` do projeto [MattFor/emoji-mixer](https://github.com/MattFor/emoji-mixer), revisão `b816d37a267dbbfe3bac52ecae01911a15bd09ba`, sob licença MIT. O índice fornece pares, orientação e data para montar a URL da imagem.
- **Fonte Noto Emoji:** [Google Noto Emoji](https://github.com/googlefonts/noto-emoji), SIL Open Font License 1.1.
- **Catálogo Unicode:** [unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset), revisão `a33bbf6`, Unicode License V3.

Os avisos estão na pasta `licenses/` e nos assets do aplicativo. Os adesivos são servidos diretamente pelo Google `gstatic.com` quando uma combinação é solicitada.

## Atualizar o índice

O arquivo `app/src/main/assets/emoji-kitchen-compatibility.json` está versionado para que a compilação não dependa de rede. Para atualizá-lo manualmente, revise a revisão fixada em `tools/update_emoji_kitchen_pairs.py` e execute:

```sh
python3 tools/update_emoji_kitchen_pairs.py
```

## Testes recomendados

1. Selecione um emoji: o botão **Fazer fusão** continua visível e desativado.
2. Selecione o segundo: o botão fica ativo.
3. Tente escolher um terceiro: a seleção permanece com dois e mostra um aviso.
4. Teste uma dupla compatível, por exemplo 😀 + 🔥, com internet ativa.
5. Teste uma dupla sem arte e repita em modo avião: a prévia local deve ser identificada como ilustrativa.
6. Salve uma dupla e exporte seu PNG.
