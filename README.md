# Emoji Fusion Mix 1.5

Aplicativo Android nativo para criar combinações com **exatamente dois emojis**, agora com um motor de compatibilidade baseado em SQLite e no índice ampliado do Google Emoji Kitchen.

## O que mudou na versão 1.5

- Substitui o índice fixo antigo por um banco SQLite gerado a partir do `knownSupportedEmoji` e de `data.*.combinations` do metadata público do Emoji Kitchen.
- Inclui todos os emojis-base declarados como suportados pela revisão de dados fixada no projeto, além dos equivalentes documentados cujo emoji canônico também consta no banco.
- Mantém no banco apenas a versão marcada como `isLatest` para cada combinação, escolhendo a data mais recente quando a fonte oferece mais de um registro.
- Consulta os pares nas duas ordens, preservando os codepoints reais `leftEmojiCodepoint` e `rightEmojiCodepoint`.
- Usa diretamente o `gStaticUrl` da combinação, evitando reconstruir URLs com ordem incorreta.
- Armazena as combinações em SQLite local: a verificação de compatibilidade funciona sem internet; a imagem ainda precisa ser baixada da CDN do Google quando não estiver no cache do sistema.
- Expande o catálogo visual para todos os emojis-base da fonte e inclui as palavras-chave originais na pesquisa, além dos aliases em português.
- Atualiza o banco instalado automaticamente quando a versão do conjunto de dados dentro do APK muda.

## Motor nativo

O aplicativo não incorpora o site, o frontend React nem o backend AWS do projeto de referência e não usa WebView. O mecanismo de consulta foi implementado em Java/SQLite para Android:

1. O processo de build baixa a revisão fixada do metadata.
2. O script `tools/build_emoji_kitchen_database.py` extrai a lista de emojis suportados, os metadados de pesquisa e a combinação mais recente de cada par.
3. O script gera `emoji-kitchen.db` (emojis, combinações e índices SQLite) e atualiza `emojis.json`.
4. O validador verifica integridade SQLite, URLs, referências cruzadas, aliases e a quantidade mínima esperada de registros.
5. O APK copia o banco para o armazenamento privado do aplicativo e consulta cada combinação localmente. As imagens são carregadas sob demanda da CDN `gstatic.com`.

Revisão dos dados usada nesta versão: `xsalazar/emoji-kitchen-backend` em commit `b36fc0b871b285c8a2ab503135b7a0933077a65d` (15 de dezembro de 2026). O número efetivo de emojis e pares é impresso pelo gerador e pelo validador durante cada build; o processo falha se o índice trouxer menos de 600 emojis-base ou menos de 100.000 combinações.

## Recursos mantidos

- Seleção limitada a dois emojis por vez.
- Busca por símbolo, nome, palavras-chave e aliases comuns em português.
- Oito categorias sem a categoria Bandeiras.
- Consulta individual da compatibilidade e da data da imagem.
- Prévia da ilustração oficial do Emoji Kitchen para duplas compatíveis.
- Mensagens distintas para dupla sem adesivo e erro de conexão.
- Coleção local com abertura e remoção individual.
- Exportação PNG.
- Fonte Noto Emoji incorporada.
- Carregamento progressivo do catálogo em lotes de 120 itens.
- Android 8.0 (API 26) ou superior.

## Importante sobre compatibilidade

Ter dois emojis no catálogo não significa que qualquer dupla entre eles seja válida. O motor consulta o registro exato de cada par e só libera a prévia quando existe uma combinação no índice. A lista de equivalências é mantida separada: ela encaminha o emoji escolhido ao registro canônico documentado, sem inventar novas ilustrações nem adicionar pares artificiais.

A consulta de compatibilidade é local e offline. O download da imagem requer conexão quando o adesivo ainda não estiver disponível no cache.

## Gerar o APK

O conjunto de dados precisa ser gerado antes da compilação:

```sh
python3 tools/build_emoji_kitchen_database.py
python3 tools/validate_emoji_catalog.py
./gradlew --no-daemon :app:assembleDebug
```

O APK de depuração fica em `app/build/outputs/apk/debug/app-debug.apk`. O GitHub Actions executa automaticamente os passos de geração, validação e compilação e publica o APK na Release `v1.5`.

## Dados e licenças

- **Índice e metadados:** [xsalazar/emoji-kitchen-backend](https://github.com/xsalazar/emoji-kitchen-backend). A aplicação consome o índice público de metadados; não incorpora os arquivos de código do site nem o serviço AWS.
- **Motor de consulta e dados compactados anteriores:** a versão anterior usava estruturas e referências de [MattFor/emoji-mixer](https://github.com/MattFor/emoji-mixer), cujo aviso MIT permanece em `licenses/EMOJI_MIXER_MIT.txt`.
- **Equivalências:** compilação independente do [9to5Google — lista de emojis compatíveis (27 de dezembro de 2024)](https://9to5google.com/2024/12/27/gboard-android-emoji-kitchen-list/). Emojis entre parênteses compartilham as combinações do emoji anterior.
- **Fonte Noto Emoji:** [Google Noto Emoji](https://github.com/googlefonts/noto-emoji), SIL Open Font License 1.1.
- **Catálogo Unicode:** [unicode-emoji-dataset](https://github.com/TanishkBansode/unicode-emoji-dataset), revisão `a33bbf6`, Unicode License V3.

Os avisos de licença estão na pasta `licenses/` e em `app/src/main/assets/licenses/`. As ilustrações do Emoji Kitchen são solicitadas diretamente à CDN do Google quando uma combinação é selecionada.

## Auditoria exaustiva de todas as combinações

O repositório também possui uma auditoria separada do APK, para verificar **todas as duplas possíveis** usando o índice do Emoji Kitchen e incluindo emojis que ainda não aparecem como bases suportadas.

- Universo de teste: registros `fully-qualified` do arquivo oficial `emoji-test.txt` do Unicode Emoji 18.0.0.
- Cobertura adicional: qualquer sequência que apareça nos metadados do Emoji Kitchen, mas não esteja no conjunto Unicode, também é acrescentada ao universo.
- Todas as duplas são testadas, incluindo emoji combinado com ele mesmo. A ordem é tratada como indiferente (A+B e B+A representam o mesmo par), igual à pesquisa do aplicativo.
- A auditoria utiliza o snapshot completo de `metadata.json` do repositório `xsalazar/emoji-kitchen-backend`, revisão `b36fc0b871b285c8a2ab503135b7a0933077a65d`.
- O processo não envia milhões de requisições individuais para a CDN: baixa o índice uma vez e executa localmente a consulta de cada par. Isso é a forma correta de verificar o catálogo pré-computado sem sobrecarregar o servidor.

### Arquivos produzidos

A execução publica o conjunto integral na branch `analysis/emoji-exhaustive-results`, dentro de `audit-results/current/`:

- `report.md`: resumo e contagens da execução.
- `compatible-pairs.csv.gz`: todos os pares que têm uma ilustração registrada, com emojis, codepoints, data e URL.
- `incompatible-pairs-*.csv.gz`: todos os pares sem resultado. Cada linha guarda os índices dos dois emojis e um código de motivo.
- `emoji-universe.csv`: tabela que converte os índices em emojis, nomes, codepoints e situação de registro.
- `supported-emojis.csv`: bases presentes em `knownSupportedEmoji`.
- `unregistered-emojis.csv`: emojis examinados que não constam como bases suportadas.
- `incomplete-metadata-pairs.csv`: registros incompletos; ficam separados, sem serem classificados incorretamente como incompatíveis.
- `manifest.json`: versões, fontes, totais, arquivos e regras da auditoria.

Códigos dos pares incompatíveis: `1` = os dois emojis são bases registradas, mas não há combinação; `2` = o primeiro não é uma base registrada; `3` = o segundo não é uma base registrada; `4` = nenhum dos dois é uma base registrada. O índice dos emojis deve ser consultado em `emoji-universe.csv`.

O workflow `.github/workflows/exhaustive-emoji-audit.yml` é executado após mudanças no auditor ou pode ser iniciado manualmente na aba Actions. O limite de execução é de seis horas para permitir uma varredura extensa. O resultado só é publicado se a leitura e a validação das fontes terminarem corretamente.

**Importante:** “incompatível” significa que o par não existe no snapshot de metadados consultado. Não significa que o Unicode proíba a fusão, nem garante que o Google não venha a adicionar esse par em uma atualização futura. Esta auditoria não altera automaticamente o catálogo do APK; ela registra os resultados completos para uma revisão posterior.
