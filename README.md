# Luma — câmera com Live Photo para Android

Luma é um aplicativo de câmera em Kotlin + Jetpack Compose que captura **Live Photos** (foto + alguns
segundos de movimento antes e depois do disparo), inclusive com **flash**, e tem galeria própria,
configurações persistentes e identidade visual própria (preto profundo, detalhes em roxo e azul).

> **Estado do projeto (leia antes de compilar):** o código-fonte foi escrito de ponta a ponta, mas
> **ainda não foi compilado nem executado em um aparelho**: o ambiente onde foi desenvolvido não tinha
> o Android SDK nem acesso ao Google Maven. Veja `docs/TESTES.md` para o que foi e o que não foi
> verificado. Espere uma rodada de correções de compilação e de ajustes em aparelhos reais.

## Como gerar o APK

### Opção 1 — GitHub Actions (sem instalar nada)
1. Crie um repositório no GitHub e envie esta pasta (`git init`, `git add .`, `git commit`, `git push`).
2. Abra a aba **Actions** → workflow **Build Luma APK** (roda a cada push; também há "Run workflow").
3. Ao terminar, baixe os artefatos **luma-debug-apk** e **luma-release-apk**.
   Se o build falhar, o artefato `relatorios-de-erro` traz os relatórios; o log mostra o erro de compilação.

Release assinado com a sua chave: crie os segredos `LUMA_KEYSTORE_BASE64`, `LUMA_KEYSTORE_PASSWORD`,
`LUMA_KEY_ALIAS` e `LUMA_KEY_PASSWORD`. Sem eles, o CI usa uma chave temporária (boa para testar, não para publicar).

### Opção 2 — Android Studio
1. Android Studio Ladybug (2024.2) ou mais novo; JDK 17.
2. **File → Open** e escolha esta pasta; aguarde a sincronização do Gradle.
3. **Run ▶** com um aparelho Android 10+ (a câmera real é necessária; emuladores têm câmera simulada).

### Opção 3 — Windows: dê dois cliques em `COMPILAR.bat`
Verifica JDK 17 e Android SDK, compila e salva tudo em `build-log.txt`. O APK sai em `app\build\outputs\apk\debug\app-debug.apk`.

### Opção 4 — linha de comando
```bash
# requer JDK 17 e o Android SDK (variável ANDROID_HOME)
./gradlew testDebugUnitTest      # testes unitários
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
```
Para assinar o release localmente, crie `keystore.properties` na raiz:
```
storeFile=meu-keystore.jks
storePassword=...
keyAlias=...
keyPassword=...
```
Sem esse arquivo, o release é assinado com a chave de debug (instalável, mas não publicável).
Minificação (R8) é opcional: `./gradlew assembleRelease -Pluma.minify=true`.

Instalar via USB: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## Como funciona a Live Photo

```
CameraX ImageAnalysis (YUV 4:3, ~30 fps)
        │  cada quadro
        ▼
VideoRingEncoder ── MediaCodec H.264 ──► SampleRing (buffer circular de 12 s, quadro-chave a cada 0,5 s)
AudioRingEncoder ── AudioRecord + AAC ──► SampleRing (áudio)

Disparo:
  ImageCapture (foto em memória) ──► carimbo de tempo da foto (T)
  LivePhotoRecorder.requestClip(T − pré-roll, T + pós-roll)
        │ quando o pós-roll termina
        ▼
  ClipSnapshot (cópia das amostras) ──► ClipMuxer (MediaMuxer, sem recodificar) ──► .mp4
```
- A foto principal e o vídeo são **sincronizados pelo carimbo de tempo do próprio sensor** (não é "um vídeo
  qualquer anexado"). O deslocamento da foto dentro do clipe fica guardado (`keyOffsetMs`).
- O clipe sempre começa em um quadro-chave, então o pré-roll real pode ter até 0,5 s a mais que o pedido.
- Pré-roll e pós-roll são metade da duração configurada cada (2 a 5 s no total).
- Se o aparelho não aceitar Preview + Foto + Análise juntos, o app reduz a resolução da foto e, em último caso,
  desativa a Live Photo avisando o usuário.

### Flash
- **Foto, câmera traseira com LED:** flash nativo (estroboscópico) do ImageCapture: Desligado / Ligado / Automático.
- **Live Photo com Flash:** lanterna (torch) acesa durante a janela de captura; espera a exposição estabilizar,
  **trava o AE (Camera2)** para evitar oscilações, tira a foto e mantém a luz até o fim do pós-roll.
  O pré-roll fica limitado ao trecho já iluminado (o LED não fica aceso o tempo todo).
- **Câmera frontal / sem LED:** a tela vira o flash (branco, brilho máximo).
- **Automático:** decide pela luz ambiente (ISO × tempo de exposição reportados pela câmera).

## Estrutura

```
app/src/main/java/com/luma/camera/
  camera/     CameraEngine (CameraX/Camera2), CameraViewModel, CameraScreen, estado
  capture/    CaptureCoordinator (foto, Live Photo, flash), modos, resultado da captura
  livephoto/  buffer circular, codificadores MediaCodec, mux MP4, relógio de quadros
  flash/      FlashController (lanterna/tela), estimativa de luz ambiente
  gallery/    galeria em grade, visualizador, reprodução (Media3), foto principal
  settings/   DataStore, tela de configurações
  media/      extração de quadros/metadados
  storage/    Room, arquivos privados, exportação via MediaStore
  ui/         tema, ícones próprios (Canvas), componentes, navegação, permissões
  core/       injeção manual, formatadores, utilidades
tools/make_icons.py   gera os ícones a partir de design/icon_reference.png
```

## Ícone
`tools/make_icons.py` recorta a placa do ícone de referência e gera: camada de primeiro plano do ícone
adaptativo (5 densidades), ícone monocromático (vetor, Android 13+), imagem da splash e logo. O fundo é
um gradiente escuro (`ic_launcher_background.xml`). O nome "Luma" não aparece no ícone.

## Permissões e privacidade
- `CAMERA` (obrigatória) e `RECORD_AUDIO` (opcional: som de Live Photos e vídeos). A tela inicial explica cada uma.
- Sem permissão de armazenamento: arquivos ficam na pasta privada e são exportados via MediaStore (Android 10+).
- Nenhuma permissão de internet; nada é enviado para servidores.

Veja também `docs/LIMITACOES.md` e `docs/TESTES.md`.
