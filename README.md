# Emoji Fusion Mix 1.4

Aplicativo Android nativo para criar combinações com **exatamente dois emojis**. A versão 1.4 amplia o catálogo sem criar combinações artificiais: além dos emojis com registros diretos, inclui emojis equivalentes que compartilham o mesmo conjunto de fusões no Emoji Kitchen.

## O que mudou na versão 1.4

- Mantém os **619 emojis com registros diretos** do índice integrado do Emoji Kitchen.
- Adiciona **129 emojis equivalentes**, verificados na lista de compatibilidade compilada pelo 9to5Google. Esses emojis usam o emoji-base correspondente ao consultar o adesivo oficial.
- O catálogo passa a ter **748 emojis compatíveis** no total.
- A seleção continua exibindo o emoji que a pessoa escolheu; somente a consulta da imagem utiliza o equivalente canônico quando necessário.
- O validador confere que cada equivalente aponta para um emoji com registro direto, que não existem aliases duplicados ou sem alvo e que o catálogo corresponde exatamente à união dos 619 registros diretos com os 129 equivalentes.
- A categoria Bandeiras continua fora do catálogo: o Emoji Kitchen não oferece suporte para emojis de bandeiras.

## Como funcionam os equivalentes

A lista do 9to5Google explica que emojis colocados entre parênteses compartilham as mesmas combinações do emoji imediatamente anterior. Exemplos: 🚙 e 🚘 usam o conjunto de 🚗 quando esse é o registro direto disponível; 🔦 usa o de 💡; 🏅 é encaminhado para 🏆 quando esse é o registro direto disponível; ⛵ e outros barcos usam o conjunto de ⚓.

A lista do 9to5Google é uma compilação independente, não uma lista oficial publicada pelo Google. Para evitar falsos positivos, o aplicativo só ativa um grupo quando pelo menos um integrante desse grupo possui registro direto no banco integrado. Emojis que não aparecem como registro direto nem em um grupo de equivalência documentado continuam fora do catálogo. Por isso, sinais como 🚫 e ⛔ não são adicionados apenas por parecerem relacionados a outros sinais.

## Recursos mantidos

- Seleção limitada a dois emojis por vez.
- Busca por símbolo, nome em inglês e aliases comuns em português.
- Oito categorias com emojis compatíveis.
- Consulta do índice de compatibilidade e da data do adesivo.
- Carregamento do adesivo do Emoji Kitchen para duplas compatíveis.
- Prévia alternativa para duplas sem arte e mensagem distinta para falhas de rede.
- Coleção local com abertura e remoção individual.
- Exportação PNG.
- Fonte Noto Emoji incorporada para renderização do catálogo.
- Carregamento progressivo do catálogo em lotes de 120 itens.
- Android 8.0 (API 26) ou superior.

## Importante sobre compatibilidade

Os 619 emojis com registros diretos possuem pelo menos uma entrada no índice. Os 129 emojis equivalentes não ganham registros próprios: eles são encaminhados ao emoji canônico documentado que compartilha suas combinações. Mesmo assim, **nem todas as duplas entre os 748 emojis são compatíveis**. O aplicativo verifica cada dupla individualmente e só baixa uma imagem se encontrar um registro válido.

## Gerar o APK

Abra o projeto no Android Studio com Android SDK 35 e execute **Build > Build APK(s)**, ou:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions valida o catálogo e o mapa de equivalências, compila o APK e publica a versão de depuração na Release `v1.4`.

## Dados e licenças

- **Índice de compatibilidade do Emoji Kitchen:** `compatibility.json` do projeto [MattFor/emoji-mixer](https://github.com/MattFor/emoji-mixer), licenciado sob MIT.
- **Equivalências do Emoji Kitchen:** compilação independente do [9to5Google — lista de emojis compatíveis (27 de dezembro de 2024)](https://9to5google.com/2024/12/27/gboard-android-emoji-kitchen-list/). O artigo informa que os emojis entre parênteses compartilham as combinações do emoji anterior.
- **Fonte Noto Emoji:** [Google Noto Emoji](https://github.com/googlefonts/noto-emoji), SIL Open Font License 1.1.
- **Catálogo Unicode:** [unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset), revisão `a33bbf6`, Unicode License V3.

Os avisos de licença estão na pasta `licenses/` e nos assets do aplicativo. Os adesivos são servidos diretamente pelo Google `gstatic.com` quando uma combinação é solicitada.
