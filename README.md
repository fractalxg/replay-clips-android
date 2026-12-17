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

## Baixar e publicar

Baixe **ReplayClips.apk** em [Releases](https://github.com/fractalxg/replay-clips-android/releases). Entre com uma conta que tenha acesso ao repositório privado.

Para publicar uma nova versão a partir do commit atual, escolha uma tag inédita:

```sh
git tag -a v0.3.0 -m "Replay Clips v0.2.27"
git push origin v0.2.27
```

O workflow executa os testes unitários e o lint, compila e verifica a assinatura do APK antes de publicar o asset. A assinatura de depuração pode mudar entre releases. Se o Android exigir uma reinstalação, os vídeos publicados na galeria podem ser encontrados no app com **Localizar clipes de uma instalação anterior**.

Para compilar localmente, use JDK 17, Gradle 8.11.1 e Android SDK 35:

```sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## Prints e packs

Em **Opções → Captura**, ative **Tirar prints**, **Gravar a tela** ou as duas ações. Com ambas ativas, toque no buraco negro para escolher a ação ao lado do botão. Os prints são salvos em PNG e aparecem em **Minhas capturas → Prints**. Em **Criar pack de fotos**, selecione as imagens e exporte um PDF de uma foto por página ou um ZIP com os PNGs.

Em **Opções → Aparência**, **Usar três cores da tela** ajusta a cor do botão quando você realiza uma captura pelo buraco negro.
