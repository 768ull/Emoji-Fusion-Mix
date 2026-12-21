# Emoji Fusion Mix

Aplicativo Android nativo, em tela cheia e sem permissões de rede. O catálogo
Unicode Emoji 18.0 e a fonte colorida Noto Emoji ficam dentro do APK, então a
seleção e a criação continuam disponíveis sem conexão.

Escolha de 2 a 4 emojis, pesquise pelo nome em inglês ou navegue pelas
categorias, crie uma composição visual e copie os emojis selecionados. O
aplicativo requer Android 8.0 (API 26) ou superior.

## Gerar o APK

Abra a pasta do projeto no Android Studio com Android SDK 35 instalado e
execute **Build > Build APK(s)**, ou use:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração será gerado em `app/build/outputs/apk/debug/app-debug.apk`.

## Sobre as fusões e as fontes

O projeto aberto [EmojiKitchenGame-Open-Source](https://github.com/suhas-sunder/EmojiKitchenGame-Open-Source)
foi consultado como referência de fluxo e está sob licença MIT. A implementação
desse projeto carrega as imagens de fusão do servidor `gstatic`; por isso, ela
não atende ao requisito de funcionamento offline e seu código não foi copiado.
Este aplicativo cria composições locais com os emojis selecionados. Não baixa
nem reproduz os adesivos proprietários do Emoji Kitchen do Gboard, e o resultado
não é uma fusão oficial do Google.

O desenho dos emojis usa a fonte [Google Noto Emoji](https://github.com/googlefonts/noto-emoji),
incluída no APK para renderização offline (revisão `3f09871`). O catálogo,
derivado dos arquivos oficiais do Unicode Emoji 18.0, contém os 3.963 emojis
fully-qualified, incluindo variantes de tons de pele, sequências e bandeiras.
O conjunto de dados foi obtido de
[unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset)
na revisão `a33bbf6` e está sob Unicode License V3. Os avisos estão em
`licenses/` e nos assets do aplicativo.

## Licenças de terceiros

- Fonte Noto Emoji: SIL Open Font License 1.1 — `licenses/NOTO_EMOJI_OFL.txt`
- Dados de emoji: Unicode License V3 — `licenses/UNICODE_LICENSE_V3.txt`
