# Emoji Fusion Mix 1.2

Aplicativo Android nativo para criar combinações com **exatamente dois emojis**. O botão **Fazer fusão** permanece fixo na parte inferior enquanto você navega pelo catálogo. A experiência mantém busca, categorias, coleção local e exportação PNG.

## O que mudou na versão 1.2

- Grade do catálogo com carregamento progressivo em lotes de 120 emojis, preservando o catálogo completo e evitando renderizar quase quatro mil células de uma só vez.
- Busca por nome em inglês, símbolo do emoji e aliases comuns em português (por exemplo, coração, gato, cachorro, fogo e café).
- Coleção reorganizada em cartões com prévia dos dois emojis, nomes, opção de abrir e exclusão individual.
- Detecção de duplicatas sem diferenciar a ordem dos emojis: A + B e B + A passam a ser a mesma combinação salva.
- Estados separados para dupla sem adesivo oficial e falha ao baixar uma arte existente.
- Normalização de seletores de apresentação Unicode no caminho da imagem do Emoji Kitchen.
- Categorias com identificadores visuais e hierarquia mais clara na tela de criação.

## Como funciona

1. Escolha dois emojis no catálogo.
2. Toque em **Fazer fusão**.
3. O app consulta o índice de compatibilidade do Emoji Kitchen e, se a dupla tiver adesivo, carrega o PNG hospedado pelo Google.
4. Salve a combinação na coleção ou exporte a imagem.

Nem toda dupla de emojis tem arte no Emoji Kitchen. Quando não houver adesivo, o app mostra uma prévia local identificada como alternativa. Quando a dupla for compatível, mas o download falhar, a interface informa que o adesivo existe e oferece nova tentativa. A arte é carregada sob demanda de `gstatic.com`, não incorporada nem redistribuída no APK.

## Recursos

- Seleção limitada a dois emojis por vez.
- Catálogo Unicode Emoji 18.0 com pesquisa, categorias e carregamento progressivo.
- Pesquisa por símbolos e nomes com aliases em português.
- Consulta do índice de compatibilidade e da data do adesivo.
- Carregamento do adesivo do Emoji Kitchen para duplas compatíveis.
- Prévia alternativa para duplas sem arte e mensagem distinta para falhas de rede.
- Coleção local com abertura e remoção individual.
- Exportação PNG.
- Fonte Noto Emoji incorporada para renderização do catálogo.
- Android 8.0 (API 26) ou superior. Internet é necessária apenas para baixar a arte real; catálogo e seleção continuam acessíveis offline.

## Gerar o APK

Abra o projeto no Android Studio com Android SDK 35 e execute **Build > Build APK(s)**, ou:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions compila o APK e publica a versão de depuração na Release `v1.2`.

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
5. Teste uma dupla compatível sem internet: a mensagem deve indicar falha de download, não ausência de adesivo.
6. Teste uma dupla sem registro: a prévia deve ser identificada como alternativa.
7. Pesquise por `coração`, `gato` e pelo símbolo `❤️`.
8. Salve A + B e tente salvar B + A: a coleção não deve duplicar a combinação.
9. Exclua apenas um item da coleção, reabra outro e exporte um PNG.
10. Navegue pelo catálogo e use **Mostrar mais emojis** para carregar outros lotes.
