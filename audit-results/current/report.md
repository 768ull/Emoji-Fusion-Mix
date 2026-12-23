# Auditoria exaustiva de combinações Emoji Kitchen

- Gerado em UTC: 2026-12-23T01:51:53.199970+00:00
- Universo Unicode: Emoji 18.0.0 (`fully-qualified` do `emoji-test.txt`).
- Revisão do banco consultado: `b36fc0b871b285c8a2ab503135b7a0933077a65d`.
- Emojis Unicode padronizados: **3,963**.
- Sequências adicionais encontradas somente nos metadados: **0**.
- Total de emojis/sequências testados: **3,963**.
- Bases declaradas em `knownSupportedEmoji`: **619**.
- Emojis fora de `knownSupportedEmoji`: **3,344**.
- Total de pares testados, incluindo emoji + ele mesmo: **7,854,666**.

## Resultado

| Resultado | Quantidade |
|---|---:|
| Compatíveis — há registro com imagem Gstatic | **149,741** |
| Incompatíveis — nenhum par no índice | **7,704,925** |
| Registro incompleto — não classificado como incompatível | **0** |

## Motivos dos pares sem combinação

| Código | Motivo | Quantidade |
|---:|---|---:|
| 1 | `NO_PAIR_BOTH_BASES_REGISTERED` | 42,149 |
| 2 | `NO_PAIR_LEFT_BASE_UNREGISTERED` | 1,212,553 |
| 3 | `NO_PAIR_RIGHT_BASE_UNREGISTERED` | 857,383 |
| 4 | `NO_PAIR_BOTH_BASES_UNREGISTERED` | 5,592,840 |

## Arquivos com todos os resultados

- `compatible-pairs.csv.gz`: todas as combinações encontradas, com emojis, codepoints, data e URL.
- `incompatible-pairs-*.csv.gz`: todos os pares sem registro em arquivos comprimidos. Cada linha contém índices dos dois emojis e o código do motivo.
- `emoji-universe.csv`: converte cada índice em emoji, nome, codepoints e situação de registro.
- `supported-emojis.csv`: emojis que constam em `knownSupportedEmoji`.
- `unregistered-emojis.csv`: emojis Unicode examinados que não constam em `knownSupportedEmoji`.
- `incomplete-metadata-pairs.csv`: registros sem URL/data utilizável; ficam separados para revisão, nunca falsamente classificados como incompatíveis.
- `manifest.json`: fontes, revisão, totais e regras da auditoria.

## Como interpretar a execução

A auditoria testa todas as duplas sem repetição de ordem (A+B e B+A contam como o mesmo par), incluindo A+A. Isso corresponde à busca do aplicativo, que aceita os dois sentidos e preserva a orientação real da URL de origem.

O Google Emoji Kitchen é um catálogo pré-computado. O processo baixa uma cópia do índice e executa a consulta local para cada par possível; não envia milhões de requisições à CDN. Uma ausência no índice é registrada como incompatibilidade naquela revisão, não como erro de rede.

Os pares negativos não são apagados do relatório. Eles ficam em arquivos gzip completos e podem ser relacionados aos emojis pelo índice em `emoji-universe.csv`. A aplicação só deve oferecer fusões classificadas como compatíveis.

## Fontes

- Unicode Consortium: [Emoji 18.0.0 emoji-test.txt](https://www.unicode.org/Public/18.0.0/emoji/emoji-test.txt).
- Emoji Kitchen: [metadata.json na revisão b36fc0b871b285c8a2ab503135b7a0933077a65d](https://raw.githubusercontent.com/xsalazar/emoji-kitchen-backend/b36fc0b871b285c8a2ab503135b7a0933077a65d/app/metadata.json).

A ausência de um par significa apenas que ele não consta neste snapshot. Não significa que o Unicode proíba a combinação nem que uma atualização futura não possa adicioná-la.
