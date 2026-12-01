# Replay Clips

App Android para guardar até os últimos 30 segundos de uma jogada em Fortnite no próprio telefone. Requer Android 10 ou superior. Usa Kotlin, Gradle e Jetpack Compose.

## Uso

1. Abra o Replay Clips, toque em **Iniciar captura** e autorize a captura de tela pelo Android. Permita notificações para salvar durante o jogo.
2. Abra Fortnite em modo paisagem. Quando fizer uma jogada, abra a central de notificações e toque em **Salvar clipe**.
3. Encontre o MP4 em **Clipes salvos** ou no álbum **ReplayClips** da galeria. Use **Parar** para encerrar a captura.

A captura é manual, em paisagem, com vídeo H.264 de 960 × 540 sem áudio. A duração disponível depende de quanto tempo já foi capturado e do quadro-chave mais próximo. O histórico temporário fica em memória. O app salva no dispositivo apenas os clipes solicitados.

## Baixar e publicar

Baixe **ReplayClips.apk** em [Releases](https://github.com/fractalxg/replay-clips-android/releases). O repositório é privado. Entre no GitHub com uma conta que tenha acesso.

Para publicar a partir do commit atual:

```sh
git tag -a v0.1.1 -m "Replay Clips v0.1.1"
git push origin v0.1.1
```

O workflow compila, executa o lint, verifica a assinatura do APK e publica o arquivo nos assets da release da tag. Ele usa assinatura de depuração do CI. A assinatura pode mudar entre releases, exigindo desinstalação antes de instalar a nova versão.

## Compilar localmente

Abra a pasta no Android Studio com JDK 17 e Android SDK 35 ou use Gradle 8.11.1:

```sh
gradle :app:lintDebug :app:assembleDebug
```
