# Emoji Fusion Mix — avaliação inicial

## Escopo
Esta avaliação usa o código-fonte atual de `main`, os dados já versionados no projeto e a Release de referências. A decompilação dos 14 APKs e do XAPK está em execução isolada na branch `analysis/apk-reference`; os resultados de cada aplicativo serão acrescentados quando o processamento terminar.

## Inventário da Release
Release: https://github.com/768ull/Emoji-Fusion-Mix/releases/tag/arquivos-de-referencia-2026-12-22

Foram encontrados 15 arquivos: 14 APKs e 1 XAPK, totalizando 598.285.354 bytes.

## Situação atual do aplicativo
- Aplicativo Android nativo em Java, com a interface construída programaticamente usando `LinearLayout`, `ScrollView`, `GridView` e `TextView`.
- `MainActivity.java` concentra seleção de emojis, consulta de compatibilidade, busca da arte, coleção e exportação.
- A seleção permite exatamente dois emojis.
- A tela principal tem cabeçalho, slots de seleção, cartão de prévia, ações de salvar/exportar, coleção, reset, busca, categorias, grade e botão fixo de fusão.
- `FusionView` desenha fundo gradiente e brilhos, mas não usa uma animação temporal de fusão no estado atual.
- A prévia alternativa desenha os dois emojis separados e inclinados; ela não cria uma composição artística verdadeira.
- O catálogo `emojis.json` e a tabela `emoji-kitchen-compatibility.json` são locais.
- A arte real é solicitada por HTTP a `www.gstatic.com`. Portanto o estado atual **não é totalmente offline**: a descoberta do par pode funcionar offline, mas o adesivo oficial não está incorporado ao APK.
- A permissão `android.permission.INTERNET` está no manifesto.

## Retrato do índice de compatibilidade incluído em main
Contagem calculada de `emoji-kitchen-compatibility.json` e `emojis.json`:
- Catálogo Unicode apresentado: 3.963 entradas.
- Emojis com registros na base Emoji Kitchen: 619.
- Pares únicos não direcionais calculados: 149.741.
- Emojis que combinam com os 619 parceiros do índice: 157.
- Mediana de parceiros: 506; média: 483,1.
- Menor quantidade no índice: 🦗 grilo, 290 parceiros.
- Exemplos com cobertura total: 🎃, 🎈, 🎊, 🎁, 🎧, 😀 e 🪄.
- Não há categorias de bandeiras representadas na tabela atual; 🇧🇷 e 🐁 não possuem registros no índice.
- Distribuição por categoria: Smileys & Emotion 146; People & Body 18; Animals & Nature 83; Food & Drink 114; Travel & Places 79; Activities 58; Objects 88; Symbols 33.

A tabela contém 336.139 registros compactados/históricos e 47 datas; a data mais recente presente na tabela é 2026-10-20. A contagem de pares únicos foi feita normalizando os pontos de código e eliminando repetições entre orientações e datas. O número é um retrato desta revisão de dados, não um número oficial publicado pelo Google.

## Divergência a revisar
O anúncio oficial do Android em 2 de junho de 2026 usa 🐭 + 🩷 como exemplo novo de Emoji Kitchen. O par não aparece no índice atualmente empacotado, embora os dois emojis individuais estejam lá. Logo, a tabela atual é útil e extensa, mas não deve ser tratada como uma lista oficial perfeitamente completa; há pelo menos um exemplo oficial recente que merece ser reconciliado.

## Arquitetura recomendada para o modo 100% offline
1. Remover a dependência da chamada HTTP para que a operação principal nunca exija rede.
2. Manter uma matriz local de compatibilidade para identificar pares com adesivo oficial conhecido.
3. Para arte oficial offline, seria necessário empacotar previamente os arquivos de imagem permitidos ou oferecer um pacote de arte local instalado junto do app. A tabela de compatibilidade, por si só, contém metadados e não contém os PNGs.
4. Para qualquer dupla, oferecer uma fusão criativa original, renderizada localmente com Canvas e a fonte de emojis incluída. Isso pode combinar camadas, máscaras, recortes, acessórios, partículas e movimento sem rede. Deve ser diferenciada da arte oficial do Emoji Kitchen.
5. Implementar um efeito com `ValueAnimator`: aproximação dos dois emojis, rotação/escala, flash ou onda de energia, partículas e apresentação da fusão final. Toda a animação pode ser calculada localmente.
6. Converter o índice atual para uma estrutura compacta (por exemplo, tabela binária ou SQLite de leitura) para reduzir custo de parsing e consultas.

## Direitos e referências
O Google descreve os adesivos como desenhos feitos à mão e afirma que o conjunto ultrapassava 100 mil desenhos em julho de 2024. Não se deve pressupor que imagens proprietárias de Google ou de outros aplicativos possam ser incorporadas e redistribuídas no nosso APK. Podemos estudar o comportamento e recriar a interface com elementos originais.
