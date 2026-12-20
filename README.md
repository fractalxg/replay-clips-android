# Replay Capturas

App Android para salvar os últimos segundos de uma partida. Requer Android 10 ou superior. Usa Kotlin, Gradle, Jetpack Compose, MediaProjection e Media3.

## Capturar uma jogada

1. Na aba **Opções**, escolha de 5 segundos a 3 minutos e selecione a qualidade desejada. A duração padrão é 30 segundos.
2. Para gravar o som do jogo, deixe **Áudio interno do jogo** ativado e permita a gravação de áudio quando o Android solicitar. A faixa AAC recebe o áudio de reprodução que os apps permitem compartilhar.
3. Em aparelhos compatíveis, autorize o botão flutuante para salvar durante o jogo.
4. Use **Abrir captura** se a solicitação automática tiver sido fechada. No Android 14 ou superior selecione **Um app** para usar o botão flutuante durante a partida. No Android 10 a 13 salve pela notificação.

| Qualidade | Resolução | FPS alvo | Bitrate alvo de vídeo |
| --- | --- | --- | --- |
| Mínima | 480p, 848 × 480 | 30 | 1,5 Mb/s |
| Padrão | 720p, 1280 × 720 | 30 | 4 Mb/s |
| Máxima | 1080p, 1920 × 1080 | 30 | 8 Mb/s |

A captura usa H.264. A disponibilidade de cada perfil depende do codificador do dispositivo. Em 1080p, três minutos de histórico ocupam cerca de 183 MB no bitrate alvo com áudio, além do arquivo final quando você salva. O buffer temporário fica no cache local e usa quadros-chave para iniciar cada clipe.

## Clipes salvos

Escolha **Imagem grande** ou **Lista**. Toque na capa para reproduzir no app, use **Tela cheia** para ampliar ou escolha **Editar** e **Excluir** no player. No modo **Lista**, toque em **Selecionar capturas** para excluir vários de uma vez. Ao salvar pelo buraco negro, a capa automática usa o quadro da gravação no momento do toque. Durante a reprodução, **Usar quadro como capa** salva a imagem do ponto atual. Use **Renomear clipe** no editor para atualizar o nome na galeria. Use **Editar**, selecione um intervalo e toque em **Manter trecho**. Use **Prévia do trecho** para reproduzir somente o intervalo marcado no seletor. Repita para selecionar outros intervalos. Os trechos são unidos na ordem do vídeo original, incluindo o áudio quando disponível. **Salvar como cópia** guarda o original. **Substituir original** salva a edição e só então remove o arquivo antigo. Se o Android pedir autorização para remover o original e você cancelar, a edição fica disponível como cópia. **Excluir** remove o clipe selecionado do app e da galeria depois da confirmação.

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
git tag -a v0.3.8 -m "Replay Capturas v0.3.8"
git push origin v0.3.8
```

## Biblioteca de capturas

Use **+ Nova pasta** na página inicial para organizar clipes e prints juntos. Segure uma captura, marque outras e escolha **Mover para pasta** ou **+ Nova pasta**. **Biblioteca** mostra todas as capturas. Cada captura pode pertencer a uma pasta. As pastas são locais à instalação. Remover uma pasta mantém os arquivos na galeria.

O tema padrão Fractal usa fundo escuro e destaques em verde-menta e azul. As cores extraídas pelo botão flutuante continuam disponíveis em **Aparência**.

O print usa a resolução da tela ou do app compartilhado, mesmo com vídeo em 480p. A projeção envia um quadro RGBA diretamente para o PNG. O vídeo pode ficar brevemente sem novos quadros durante essa troca. Se a leitura direta falhar ou demorar mais de 800 ms, o app tenta extrair o print do vídeo e informa isso no aviso de salvamento.

**Minhas capturas** reúne clipes e prints por ordem de captura. Use os filtros **Todos**, **Clipes** e **Prints** e escolha **Imagem grande** ou **Lista**. Os prints em imagem grande usam a resolução original do PNG. Toque no print para abrir, ver em tela cheia, renomear ou recortar. Um recorte é salvo como uma nova imagem PNG. Use dois dedos para ampliar um print em tela cheia. Quando o Android informa as dimensões do conteúdo, novos prints eliminam as margens adicionadas pelo enquadramento da captura.

Escolha **Criar pack de fotos**, expanda os grupos de data e hora e marque os prints. Dê um nome ao pack e exporte como **PDF**, com uma foto por página, ou como **ZIP**, com os arquivos PNG.

## Botão flutuante e aparência

Abra as configurações pela engrenagem. Em **Captura**, ative **Tirar prints**, **Gravar a tela** ou as duas ações. Com as duas ligadas, o menu aparece ao lado do botão e usa a paleta atual do buraco negro.

Em **Aparência**, **Usar três cores da tela** amostra o quadro mais recente quando você salva pelo botão flutuante. O algoritmo agrupa tons, considera a frequência e usa distância CIE Lab para escolher três cores visualmente distintas. Quando o quadro tem pouca variedade, mantém a última paleta. Use **Salvar paleta capturada** para guardar as cores e selecioná-las novamente depois. A prévia e o buraco negro de **Minhas capturas** também refletem a paleta ativa.

## Captura de tela inteira e retângulo preto

Ao abrir o app, o Replay solicita autorização para capturar. Use **Abrir captura** para tentar de novo ou **Fechar captura** para encerrar. Para usar o botão flutuante e excluir a sobreposição do vídeo, escolha **Um app** no seletor do Android. Uma superfície protegida pode ser renderizada em preto ao compartilhar a tela inteira. Use **Gravar tela** na página principal para capturar sem o botão flutuante. Salve clipes ou prints pela notificação. Em **Configurações → Captura**, escolha um atraso de 0 a 10 segundos para os prints. Durante um print o app oculta brevemente a sobreposição antes de ler o quadro. [MediaProjection](https://developer.android.com/media/grow/media-projection) · [Código do Android](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android12-release/core/java/android/view/SurfaceControl.java)

### Resolução e orientação

Em **Configurações → Captura**, escolha **Resolução da tela** para capturar na maior dimensão compatível com o codificador do aparelho. Os perfis limitados continuam disponíveis. A captura acompanha a proporção selecionada pelo Android. Se a largura ou a altura do arquivo precisar mudar durante a sessão, o buffer retroativo começa novamente nessa orientação. O botão **Baixar e instalar** aparece no aviso de atualização e em **Configurações → Atualizações**.

### Ações na biblioteca

Toque no cartão para abrir. Segure o cartão para selecionar clipes e prints, excluir ou criar um pack com os prints selecionados. Na edição de prints, arraste para delimitar e mover o recorte, gire a imagem e escolha salvar como cópia ou substituir. No player, toque para pausar ou reproduzir e dê dois toques nas laterais para voltar ou avançar cinco segundos. Em tela cheia, toque nas laterais de um print para navegar entre os prints.

Na captura da tela inteira com o botão flutuante ativo, o buraco negro pode aparecer na gravação. Ao compartilhar um app específico, o Android exclui a sobreposição.

No editor de prints, puxe os cantos ou as bordas da grade para redimensionar. Use **Livre** para ajustar os lados independentemente ou **Proporção original** para manter o formato da imagem. Arraste dentro da seleção para movê-la. **Fechar botão**, no menu flutuante, oculta a sobreposição e mantém a sessão de captura ativa.
