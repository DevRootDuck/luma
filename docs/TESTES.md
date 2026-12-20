# Relatório de testes

**Resumo honesto:** neste ambiente de desenvolvimento não havia Android SDK, e os servidores do Google/Maven/
Gradle estavam bloqueados. Portanto **nada foi compilado nem executado**. Não há resultado de teste de
funcionalidade para relatar como "passou". Abaixo: o que foi verificado, o que existe como teste automatizado
(e roda no CI) e o roteiro de testes manuais para você executar e preencher.

## 1. O que foi verificado aqui
| Item | Como | Resultado |
|---|---|---|
| Ícone adaptativo (recorte da placa, margens de segurança) | Geração com `tools/make_icons.py` e pré-visualização com máscara circular e arredondada | Conferido visualmente: lente, símbolo Live, ponto e raio dentro da zona segura |
| Estrutura do projeto Gradle | Revisão manual | Não compilado |
| Código Kotlin | Revisão manual de APIs e tipos | **Não compilado** — podem existir erros de compilação |

## 2. Testes automatizados (JVM) — executam no CI (`./gradlew testDebugUnitTest`)
- `SampleRingTest`: janela do buffer circular, início em quadro-chave, recorte do clipe, início "apertado" do flash.
- `ZoomPresetsTest`: ciclo de zoom do botão "1x".
- `AmbientLightEstimatorTest`: decisão de flash automático por ISO × exposição.
- `FormattersAndSettingsTest`: formatadores e leitura segura de enums das preferências.

Status: **escritos, ainda não executados.**

## 3. Roteiro de testes manuais em aparelho (preencher)
Aparelhos sugeridos: um intermediário (4 GB de RAM) e um topo de linha; pelo menos um com Android 10–11 e outro 13+.

| # | Teste | Como verificar | Resultado |
|---|---|---|---|
| 1 | Instalação e ícone | Ícone adaptativo no launcher; ícone temático (Android 13+); splash | ☐ |
| 2 | Permissões | Negar câmera → tela explicativa; negar só microfone → app funciona, sem som; "Abrir configurações" | ☐ |
| 3 | Foto traseira | Disparo, miniatura atualiza, abrir na galeria, EXIF/orientação corretos | ☐ |
| 4 | Foto frontal | Idem; flash por tela no modo Ligado | ☐ |
| 5 | Live Photo | Segurar a imagem na galeria reproduz movimento antes/depois; duração ≈ configurada | ☐ |
| 6 | Sincronia | O quadro do movimento correspondente à foto (posição `keyOffsetMs`) coincide com a foto | ☐ |
| 7 | Áudio | Live Photo com som e sem som (microfone negado) | ☐ |
| 8 | Live Photo com Flash | Ambiente escuro; LED acende, sem "pulso" de brilho no clipe; apaga ao final | ☐ |
| 9 | Flash Desligado/Ligado/Automático | Em foto e Live Photo com Flash; automático liga só no escuro | ☐ |
| 10 | Live Photo frontal | Tela branca como flash | ☐ |
| 11 | Vídeo | Início/fim, indicador de gravação, qualidade escolhida, tocha | ☐ |
| 12 | Zoom, exposição, foco | Pinça, botão 1x, slider de exposição, toque para focar | ☐ |
| 13 | Temporizador / grade / som | 3 s e 10 s, cancelamento no segundo toque | ☐ |
| 14 | Galeria | Grade rápida com muitos itens, selo LIVE, seleção múltipla, exclusão | ☐ |
| 15 | Exportar vídeo / compartilhar | Arquivo em Filmes/Luma; compartilhar foto e vídeo | ☐ |
| 16 | Foto principal | Escolher outro quadro; restaurar original | ☐ |
| 17 | Configurações | Persistem após fechar o app; salvamento automático desligado mostra confirmação | ☐ |
| 18 | Ciclo de vida | Ir para o início/trocar de app: câmera fecha (ícone de câmera some); voltar reabre | ☐ |
| 19 | Desempenho | 20 Live Photos seguidas sem travar; sem crescimento de memória (Profiler) | ☐ |
| 20 | Aparelho sem suporte | Com Live Photo indisponível, aviso aparece e Foto/Vídeo seguem funcionando | ☐ |

Anote modelo, Android, resultado e logs (`adb logcat -s Luma`) de cada falha.
