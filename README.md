# Emoji Fusion Mix

Aplicativo Android nativo, em tela cheia e sem permissões de rede. O catálogo
Unicode Emoji 18.0 e a fonte colorida Noto Emoji ficam dentro do APK, então a
seleção e a criação continuam disponíveis sem conexão.

Escolha de 2 a 4 emojis, pesquise pelo nome em inglês ou navegue pelas
categorias e toque em **Fazer fusão** para criar o resultado. O botão de criar
fica desativado até haver pelo menos dois emojis selecionados; salvar e exportar
ficam disponíveis depois da criação. Pares listados no índice aberto recebem
uma sobreposição visual mais próxima; pares não listados e seleções de 3 ou 4
itens também são compostos localmente em camadas. Salve criações na coleção do
aparelho e exporte PNG para a galeria. O aplicativo requer Android 8.0 (API 26)
ou superior.

## Gerar o APK

Abra a pasta do projeto no Android Studio com Android SDK 35 instalado e
execute **Build > Build APK(s)**, ou use:

```sh
./gradlew :app:assembleDebug
```

O APK de depuração será gerado em `app/build/outputs/apk/debug/app-debug.apk`.
O workflow do GitHub Actions também compila o APK em cada pull request para
`main` e publica `emoji-fusion-mix-debug-apk` como artefato do job.

## Sobre as fusões e as fontes

O índice `emoji-kitchen-pairs.json` deriva da tabela de 1.735 pares do projeto
aberto [GRA0007/emoji-menu](https://github.com/GRA0007/emoji-menu), revisão
`8f9c098`, sob licença MIT (`licenses/EMOJI_MENU_MIT.txt`). Ele contém somente
pares Unicode, não imagens, e é um subconjunto histórico, não um inventário
exaustivo nem um mapa de combinações de 3 ou 4 itens. A lista ajuda a reconhecer
pares conhecidos e a priorizá-los com composição sobreposta e um indicador.
Combinações sem correspondência continuam funcionando pela composição local.

O desenho dos emojis usa a fonte [Google Noto Emoji](https://github.com/googlefonts/noto-emoji),
incluída no APK para renderização offline (revisão `3f09871`). O catálogo,
derivado dos arquivos oficiais do Unicode Emoji 18.0, contém os 3.963 emojis
fully-qualified, incluindo variantes de tons de pele, sequências e bandeiras.
O conjunto de dados foi obtido de
[unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset)
na revisão `a33bbf6` e está sob Unicode License V3. Os avisos estão em
`licenses/` e nos assets do aplicativo.

As implementações abertas de Emoji Kitchen encontradas consultam serviços e
imagens do Gboard em `gstatic`; essas imagens não são redistribuídas aqui por
não haver uma licença aberta para a arte. O projeto
[EmojiKitchenGame-Open-Source](https://github.com/suhas-sunder/EmojiKitchenGame-Open-Source)
foi consultado como referência (MIT), mas também depende de imagens remotas.
Este app sempre compõe os emojis localmente e não afirma gerar adesivos oficiais
do Google.

### Fluxo de criação e referências

O fluxo foi ajustado para exigir que a pessoa selecione de 2 a 4 emojis e toque
em **Fazer fusão**; só então a prévia é criada e as ações de salvar/exportar são
liberadas. A pesquisa pública em
[Google-Emoji-Kitchen-Research](https://github.com/UCYT5040/Google-Emoji-Kitchen-Research)
descreve adesivos pré-gerados em cache e uma consulta aos servidores Google
quando a combinação não está no cache. O README de
[EmojisMixer](https://github.com/PranavPurwar/EmojisMixer) também descreve uso da
API do Emoji Kitchen. Isso indica que a experiência oficial depende de arte
específica por par, não de uma regra genérica que transforme qualquer glifo em
um adesivo novo. Não copiamos código ou imagens desses projetos; sem um pacote
de arte com licença redistribuível, a prévia deste app é uma composição visual
offline, e não o adesivo oficial do Google.

### Atualizar os dados abertos

O catálogo Unicode e a tabela de pares estão versionados dentro do projeto e
funcionam sem rede durante a execução. Para atualizar a tabela, revise o commit
`SOURCE_REVISION` em `tools/update_emoji_kitchen_pairs.py`, então rode:

```sh
python3 tools/update_emoji_kitchen_pairs.py
```

O script busca apenas o arquivo de dados do repositório MIT no momento da
atualização. Para regenerar sem rede, passe uma cópia local de `emoji.js`:

```sh
python3 tools/update_emoji_kitchen_pairs.py --source /caminho/para/emoji.js
```

Revise o diff do JSON e mantenha o aviso MIT antes de publicar mudanças.

## Licenças de terceiros

- Fonte Noto Emoji: SIL Open Font License 1.1 — `licenses/NOTO_EMOJI_OFL.txt`
- Dados de emoji: Unicode License V3 — `licenses/UNICODE_LICENSE_V3.txt`
- Mapeamento de pares: MIT — `licenses/EMOJI_MENU_MIT.txt`

## Testar o APK

1. Gere o APK com o Android Studio ou baixe `emoji-fusion-mix-debug-apk` nos
   artefatos do workflow e instale-o em Android 8.0 ou posterior.
2. Ative o modo avião e abra o aplicativo para confirmar que catálogo e fonte
   carregam sem rede.
3. Selecione 2, 3 e 4 emojis e toque em **Fazer fusão** para cada resultado;
   teste um par do mapa (por exemplo 🌈 + 📰) e uma combinação sem correspondência.
4. Toque em **Salvar fusão**, abra **Minha coleção** e selecione o item salvo.
   Toque em **Exportar PNG**: no Android 10+, a imagem vai para
   `Pictures/Emoji Fusion Mix`; em versões anteriores, escolha o destino no
   seletor de arquivos.
