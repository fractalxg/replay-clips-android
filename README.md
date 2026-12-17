# Replay Capturas

App Android para salvar os últimos segundos de uma partida. Requer Android 10 ou superior. Usa Kotlin, Gradle, Jetpack Compose, MediaProjection e Media3.

## Capturar uma jogada

1. Na aba **Opções**, escolha de 5 segundos a 3 minutos e selecione a qualidade desejada. A duração padrão é 30 segundos.
2. Para gravar o som do jogo, deixe **Áudio interno do jogo** ativado e permita a gravação de áudio quando o Android solicitar. A faixa AAC recebe o áudio de reprodução que os apps permitem compartilhar.
3. Para usar o botão sobre o jogo em um aparelho com captura de app individual, ative **Botão flutuante** e autorize a sobreposição.
4. Use **Iniciar captura** para jogar sem a sobreposição e salvar pela notificação. Para usar o botão flutuante, toque em **Iniciar com botão flutuante**, escolha **Um app** no seletor do Android e selecione Fortnite. Se a opção **Um app** não aparecer, use o modo padrão. Toque no buraco negro flutuante para salvar o clipe. A ondulação usa o quadro da partida mais próximo do toque, afunda no centro do botão e se expande pela tela como uma camada refratada. A partida continua rodando atrás da camada temporária. Você pode desligá-la em **Opções → Aparência → Ondulação gravitacional**. Os anéis aceleram e inclinam para o lado oposto durante a gravação do arquivo. Quando o MP4 é salvo, o ícone implode, mostra **CLIPE SALVO!** sobre uma onda dourada e retorna suavemente ao giro normal. Na aba **Opções**, escolha paletas independentes para o app e o botão e ajuste o tamanho do ícone pela barra de 36 a 144 dp. A prévia fica fixa no topo das opções e aceita toques para testar a animação. Ative **Movimentação do buraco negro** para o botão se deslocar enquanto você joga. Os aros balançam suavemente quando você arrasta o botão. **Frames na animação** ativa as miniaturas em órbita na prévia e no botão durante o salvamento. A prévia mostra ondas sem imagem de fundo e usa quadros em órbita somente se houver um clipe salvo. Cor e tamanho são atualizados ao vivo, inclusive com o botão flutuante ativo. A interface usa os mesmos componentes e paletas do COLMI R12 Android, com quatro temas claros e Ameixa escura. O modo de tela inteira pode registrar um retângulo preto quando a sobreposição está visível.

| Qualidade | Resolução | FPS alvo | Bitrate alvo de vídeo |
| --- | --- | --- | --- |
| Mínima | 480p, 848 × 480 | 30 | 1,5 Mb/s |
| Padrão | 720p, 1280 × 720 | 30 | 4 Mb/s |
| Máxima | 1080p, 1920 × 1080 | 30 | 8 Mb/s |

A captura usa H.264. A disponibilidade de cada perfil depende do codificador do dispositivo. Em 1080p, três minutos de histórico ocupam cerca de 183 MB no bitrate alvo com áudio, além do arquivo final quando você salva. O buffer temporário fica no cache local e usa quadros-chave para iniciar cada clipe.

## Clipes salvos

Escolha **Imagem grande** ou **Lista**. Toque na capa para reproduzir no app, use **Tela cheia** para ampliar ou escolha **Editar** e **Excluir** no player. No modo **Lista**, toque em **Selecionar clipes** para excluir vários de uma vez. Ao salvar pelo buraco negro, a capa automática usa o quadro da gravação no momento do toque. Durante a reprodução, **Usar quadro como capa** salva a imagem do ponto atual. Use **Renomear clipe** no editor para atualizar o nome na galeria. Use **Editar**, selecione um intervalo e toque em **Manter trecho**. Use **Prévia do trecho** para reproduzir somente o intervalo marcado no seletor. Repita para selecionar outros intervalos. Os trechos são unidos na ordem do vídeo original, incluindo o áudio quando disponível. **Salvar como cópia** guarda o original. **Substituir original** salva a edição e só então remove o arquivo antigo. Se o Android pedir autorização para remover o original e você cancelar, a edição fica disponível como cópia. **Excluir** remove o clipe selecionado do app e da galeria depois da confirmação.

## Baixar e atualizar

Baixe o APK assinado em [Releases](https://github.com/fractalxg/replay-clips-android/releases). **Opções → Atualizações** verifica a versão pública mais recente no GitHub. O rodapé mostra a versão instalada e oferece o botão **Atualizar** quando necessário. O Android pede confirmação para instalar.

As versões até v0.3.0 foram assinadas com chaves de depuração. O Android exige reinstalação para migrar à primeira versão com a chave de produção. Preserve as capturas da galeria e exporte os prints importantes antes da migração. As atualizações seguintes usam a mesma chave de produção.

## Publicação assinada

Crie uma chave permanente com alias `replay-capturas` e guarde uma cópia protegida fora do Git. Exemplo com JDK 17:

```powershell
keytool -genkeypair -keystore replay-capturas.p12 -storetype PKCS12 -alias replay-capturas -keyalg RSA -keysize 3072 -validity 10000
keytool -list -v -keystore replay-capturas.p12 -alias replay-capturas
```

Em **Settings → Secrets and variables → Actions**, cadastre o Base64 do arquivo em `ANDROID_KEYSTORE_B64`, a senha em `ANDROID_STORE_PASSWORD` e o SHA-256 do certificado na **variável** `ANDROID_CERT_SHA256`. Use a impressão digital do certificado, não o hash do arquivo. A senha e a chave ficam fora do Git.

Incremente `versionCode` em `app/build.gradle.kts` em cada versão e envie uma tag `vMAJOR.MINOR.PATCH`. O GitHub Actions compila, alinha, assina, verifica o certificado e publica `ReplayCapturas-MAJOR.MINOR.PATCH.apk`.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
git tag -a v0.3.1 -m "Replay Capturas v0.3.1"
git push origin v0.3.1
```

## Biblioteca de capturas

**Minhas capturas** reúne clipes e prints por ordem de captura. Use os filtros **Todos**, **Clipes** e **Prints** e escolha **Imagem grande** ou **Lista**. Os prints em imagem grande usam a resolução original do PNG.

Escolha **Criar pack de fotos**, expanda os grupos de data e hora e marque os prints. Dê um nome ao pack e exporte como **PDF**, com uma foto por página, ou como **ZIP**, com os arquivos PNG.

## Botão flutuante e aparência

Abra as configurações pela engrenagem. Em **Captura**, ative **Tirar prints**, **Gravar a tela** ou as duas ações. Com as duas ligadas, o menu aparece ao lado do botão e usa a paleta atual do buraco negro.

Em **Aparência**, **Usar três cores da tela** amostra o quadro mais recente quando você salva pelo botão flutuante. O algoritmo agrupa tons, considera a frequência e usa distância CIE Lab para escolher três cores visualmente distintas. Quando o quadro tem pouca variedade, mantém a última paleta. Use **Salvar paleta capturada** para guardar as cores e selecioná-las novamente depois. A prévia e o buraco negro de **Minhas capturas** também refletem a paleta ativa.

## Captura de tela inteira e retângulo preto

Para capturar a tela inteira, use **Iniciar captura** e salve pela notificação. Para jogar com o botão flutuante e excluir a sobreposição do vídeo, escolha **Iniciar com botão flutuante → Um app** no seletor do Android. Uma superfície protegida pode ser renderizada em preto ao compartilhar a tela inteira. [MediaProjection](https://developer.android.com/media/grow/media-projection) · [Código do Android](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android12-release/core/java/android/view/SurfaceControl.java)
