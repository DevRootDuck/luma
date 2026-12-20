# Limitações conhecidas

## Do aparelho / hardware
1. **Live Photo exige Preview + Foto + Análise simultâneos.** Aparelhos com nível de hardware LIMITED podem
   recusar a combinação na resolução máxima. O Luma tenta resoluções menores (12 MP → 8 MP → 2 MP) e, se
   nada funcionar, desativa a Live Photo e informa na tela.
2. **Codificador por Image.** A Live Photo usa `MediaCodec.getInputImage` com formato flexível. Se o
   codificador do aparelho não suportar, a Live Photo é desativada com aviso (as demais funções continuam).
3. **Pré-roll.** O clipe começa no quadro-chave anterior ao instante pedido (quadro-chave a cada 0,5 s),
   então pode ter até 0,5 s a mais de pré-roll. Logo após abrir a câmera ou trocar de lente, o buffer ainda
   está vazio e o pré-roll é menor.
4. **Resolução do vídeo da Live Photo:** no máximo 1440×1080 (4:3), para funcionar em aparelhos intermediários.
   O vídeo comum usa a qualidade escolhida (até 4K, conforme o aparelho).
5. **Flash contínuo.** O LED não fica aceso o tempo todo (calor/bateria). Na Live Photo com Flash o movimento
   começa quando a iluminação estabiliza (≈ 0,3–0,8 s antes da foto) e o LED fica aceso até o fim do pós-roll.
   Não há iluminação constante antes do disparo.
6. **Câmera frontal sem LED:** iluminação pela tela (branco, brilho máximo). Menos potente que um LED.
7. **Sincronia do áudio:** ancorada no relógio do sistema; precisão da ordem de dezenas de milissegundos.
8. **Foto vs. vídeo:** a foto (12 MP) e o clipe (1,5 MP) têm resoluções diferentes — como no iPhone.
9. **Espelhamento:** na câmera frontal, fotos e clipes são salvos sem espelhar (a pré-visualização é espelhada).
10. **Sem lentes múltiplas explícitas:** o zoom usa a câmera lógica do aparelho (CameraX); a troca automática
    entre grande-angular/ultra-wide/tele depende do que o fabricante expõe.

## Do app
- Interface em português do Brasil, com textos no código (sem arquivos de tradução).
- Android 10 (API 29) ou superior.
- Orientação fixa em retrato.
- "Exportar como vídeo" copia o MP4 do movimento (H.264/AAC) para Filmes/Luma; não há edição de vídeo.
- Live Photo não é aberta como "foto em movimento" pelo app Fotos/Galeria do sistema (não existe um padrão
  Android equivalente ao da Apple). A cópia exportada para o sistema é a foto principal em JPEG.
- Minificação (R8) vem desligada por padrão no release.

## Do desenvolvimento
- **O código ainda não foi compilado nem testado em aparelho** (ver `docs/TESTES.md`).

## Live Photo fora do Luma

- O Android não tem um formato "Live Photo" universal. O Luma salva na galeria do sistema uma **Motion Photo** (JPEG + vídeo MP4 no mesmo arquivo, metadados XMP do Google). Google Fotos e galerias que suportam o formato mostram o movimento. Isso depende do aparelho e não foi testado em nenhum aqui.
- WhatsApp, TikTok, Instagram e similares **não** suportam Motion Photo: enviam só a foto. Para esses apps, use Compartilhar > Vídeo (ou Exportar como vídeo).
