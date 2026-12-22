# Replay Capturas

Aplicativo para Android 10 ou superior que salva clipes retroativos e prints da tela. As capturas ficam no dispositivo e aparecem em **Minhas capturas** e na galeria.

[Baixar o APK assinado](https://github.com/fractalxg/replay-clips-android/releases/latest)

## Capturar a tela

1. Abra a engrenagem e entre em **Captura**. Ative **Gravar a tela**, **Tirar prints** ou as duas opções. O histórico de clipes pode ter de 5 segundos a 3 minutos, com 30 segundos por padrão. O atraso dos prints pode ser ajustado de 0 a 10 segundos.
2. Use **Abrir captura** e confirme a permissão no Android. Em aparelhos compatíveis, autorize também a sobreposição para usar o buraco negro flutuante. Use **Gravar tela** na página inicial para iniciar a captura sem o botão flutuante.
3. Salve um clipe ou tire um print pelo menu flutuante ou pela notificação. **Fechar botão** oculta o ícone e mantém a captura ativa. **Fechar captura** encerra a sessão.

Ao compartilhar um único app em versões compatíveis do Android, a sobreposição fica fora da gravação. Ao compartilhar a tela inteira com a sobreposição ativa, o botão pode aparecer nos clipes. Para tirar um print, o Replay oculta o botão brevemente antes de ler o quadro. [MediaProjection no Android](https://developer.android.com/media/grow/media-projection)

### Qualidade, orientação e áudio

| Perfil | Taxa de vídeo alvo | FPS alvo |
| --- | ---: | ---: |
| Resolução da tela | 16 Mb/s | 30 |
| 1080p | 8 Mb/s | 30 |
| 720p | 4 Mb/s | 30 |
| 480p | 1,5 Mb/s | 30 |

**Resolução da tela** é o perfil padrão em novas instalações e usa a maior resolução compatível com o codificador do aparelho. Os demais perfis limitam a resolução e preservam a proporção da área capturada. Se mudar a orientação exigir outras dimensões de vídeo, o histórico retroativo recomeça. Os clipes são salvos em MP4 com H.264 e os prints em PNG. **Áudio interno do jogo** grava em AAC quando o Android e o app de origem permitem compartilhar o áudio.

## Biblioteca e edição

**Minhas capturas** reúne clipes e prints em ordem cronológica. Filtre por **Todos**, **Clipes** ou **Prints** e escolha **Imagem grande** ou **Lista**. Toque em qualquer parte do cartão para abrir a captura. Segure um cartão, ou use **Selecionar capturas**, para excluir vários itens ou criar um pack com os prints selecionados.

- **Clipes.** Reproduza no app ou em tela cheia. Toque no vídeo para pausar ou reproduzir e dê dois toques na lateral esquerda ou direita para voltar ou avançar 5 segundos. Use **Usar quadro como capa** para trocar a miniatura. No editor, renomeie o clipe, pré-visualize o intervalo e marque um ou mais trechos com **Manter trecho**. A exportação junta os trechos na ordem original.
- **Prints.** Abra em tela cheia, amplie com dois dedos ou toque nas laterais para navegar entre imagens. No editor, renomeie, gire e recorte. Puxe as alças dos cantos ou das bordas da grade para redimensionar, ou arraste dentro da seleção para movê-la. Escolha **Livre** ou **Proporção original**.
- **Salvar a edição.** Use **Salvar como cópia** ou **Substituir original**. O Replay salva a edição antes de solicitar a remoção do arquivo original.
- **Pack de fotos.** Expanda os grupos de data e hora, selecione os prints e dê um nome ao pack. Toque no nome ou na miniatura para conferir uma imagem em tamanho maior. Exporte um **PDF** com uma foto por página ou um **ZIP** com os PNGs.

## Aparência do botão flutuante

Na engrenagem, abra **Aparência** para escolher o tema do app, a paleta e o tamanho do buraco negro. Toque na prévia para testar a animação. Você também pode ligar a movimentação automática do ícone e a ondulação gravitacional.

Com **Usar três cores da tela** ligado, o botão muda de paleta ao salvar uma captura pelo menu flutuante. O Replay seleciona cores visualmente distintas do quadro capturado. Use **Salvar paleta capturada** para guardá-las e reutilizá-las depois.

## Atualizações

Abra **Configurações → Atualizações → Verificar atualizações**. Quando houver uma nova versão, toque em **Baixar e instalar**. O Replay baixa o APK, valida sua assinatura e abre o instalador do Android para você confirmar.

As versões até a v0.3.0 foram assinadas com chaves de depuração. A migração para uma versão de produção exige reinstalação. Preserve as capturas da galeria antes de migrar. As próximas versões de produção usam a mesma chave de assinatura.

## Tecnologias

| Tecnologia | Uso no app |
| --- | --- |
| Kotlin 2.1.20 e corrotinas Android 1.10.1 | Lógica da aplicação e operações de leitura, gravação, exportação e download fora da interface. |
| Jetpack Compose e Material 3 | Biblioteca, configurações, diálogos e ferramentas de edição. O projeto usa o Compose BOM 2025.04.01. |
| MediaProjection e VirtualDisplay | Captura autorizada da tela inteira ou de um app, com ajuste de resolução e orientação. |
| AudioPlaybackCapture e AudioRecord | Captura de áudio interno quando o Android e o app de origem permitem. |
| MediaCodec, MediaMuxer e MediaMetadataRetriever | Codificação de vídeo H.264 e áudio AAC, gravação em MP4 e extração de quadros para prints e capas. O histórico retroativo usa arquivos temporários no cache. |
| AndroidX Media3 1.6.1 | ExoPlayer para reproduzir clipes e Transformer para recortar e juntar trechos. |
| Canvas, Bitmap e WindowManager | Desenho e animação do botão flutuante, efeitos de ondulação e edição de prints. |
| MediaStore e seletor de arquivos do Android | Publicação dos clipes e prints na galeria e escolha do destino dos packs. |
| PdfDocument e ZipOutputStream | Exportação dos packs em PDF, com uma foto por página, ou ZIP, com os PNGs selecionados. |
| GitHub Releases, HTTPS e AndroidX FileProvider | Consulta de novas versões, download do APK e entrega ao instalador do Android após validar pacote, versão e assinatura. |
| Gradle Wrapper 8.11.1, Android Gradle Plugin 8.9.2, JDK 17 e JUnit 4 | Compilação e testes. O projeto usa SDK mínimo 29 e SDK de compilação e alvo 35. |
| GitHub Actions, zipalign e apksigner | Compilação, lint, testes, alinhamento, assinatura e publicação do APK. |

## Desenvolvimento e publicação

Para compilar, use JDK 17 e Android SDK 35 com o Gradle Wrapper do repositório. No Windows, execute o mesmo comando com `gradlew.bat`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Para publicar, incremente `versionCode` em `app/build.gradle.kts` e envie uma nova tag no formato `vMAJOR.MINOR.PATCH`. O GitHub Actions compila, alinha, assina e verifica o APK antes de publicá-lo no GitHub Releases.

A assinatura usa uma chave permanente com alias `replay-capturas`. Em **Settings → Secrets and variables → Actions**, cadastre o keystore codificado em Base64 no secret `ANDROID_KEYSTORE_B64`, a senha no secret `ANDROID_STORE_PASSWORD` e a impressão digital SHA-256 do certificado na variável `ANDROID_CERT_SHA256`. Guarde a chave e a senha fora do Git. Para um novo projeto que ainda não tenha chave, o comando abaixo cria um keystore PKCS12.

```powershell
keytool -genkeypair -keystore replay-capturas.p12 -storetype PKCS12 -alias replay-capturas -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore replay-capturas.p12 -alias replay-capturas
```
