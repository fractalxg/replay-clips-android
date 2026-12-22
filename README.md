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

## Desenvolvimento e publicação

O app usa Kotlin, Jetpack Compose, MediaProjection e Media3. Use JDK 17, Android SDK 35 e o Gradle Wrapper do repositório.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

Para publicar, incremente `versionCode` em `app/build.gradle.kts` e envie uma nova tag no formato `vMAJOR.MINOR.PATCH`. O GitHub Actions compila, alinha, assina e verifica o APK antes de publicá-lo no GitHub Releases.

A assinatura usa uma chave permanente com alias `replay-capturas`. Em **Settings → Secrets and variables → Actions**, cadastre o keystore codificado em Base64 no secret `ANDROID_KEYSTORE_B64`, a senha no secret `ANDROID_STORE_PASSWORD` e a impressão digital SHA-256 do certificado na variável `ANDROID_CERT_SHA256`. Guarde a chave e a senha fora do Git. Para um novo projeto que ainda não tenha chave, o comando abaixo cria um keystore PKCS12.

```powershell
keytool -genkeypair -keystore replay-capturas.p12 -storetype PKCS12 -alias replay-capturas -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore replay-capturas.p12 -alias replay-capturas
```
