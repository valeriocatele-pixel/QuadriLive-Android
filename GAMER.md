# QuadriLive Gamer 0.4 • Teste em paisagem

Esta variante usa com.quadrilive.app.gamer para conviver com o app anterior.
Para compilar, use o fluxo Build Android APK nesta branch. O APK assinado localmente para teste pode ter uma assinatura diferente da gerada pelo GitHub.

## Teste de aceitação no tablet

1. Prepare um evento não listado no Studio. Encerre outras transmissões com a mesma chave.
2. Ligue Não perturbe, abra a corrida em paisagem e deixe-a nos Recentes. O Android 13 compartilha a tela inteira, inclusive outros apps. Não exiba credenciais.
3. No QuadriLive Gamer, toque em Modo Gamer. Permita notificações, informe a chave e toque em Autorizar e transmitir. Autorize áudio e compartilhamento. O áudio vem da reprodução interna, sem microfone.
4. Volte ao jogo e mantenha a tela ligada. Confira o sinal no Studio usando outro dispositivo. O contador indica bytes de saída e não confirma publicação.
5. Por dois minutos compare imagem, som de aceleração, sincronismo, fluidez e temperatura com o jogo sem transmissão. O jogo precisa permitir captura. Em caso de silêncio, verifique o áudio de mídia e as permissões do jogo.
6. Use Encerrar na notificação ou no modo Gamer. Confira se o indicador de captura desapareceu e finalize o evento no Studio se necessário.
7. Repita interrompendo o compartilhamento pelo Android. Uma falha de envio persistente deve encerrar a sessão. Autorize novamente para voltar.

## Escopo

Android 10 ou mais recente no modo Gamer. Saída AVC 1280 × 720, até 30 fps, alvo de 2,5 Mbps, AAC estéreo 128 kbps. O Android escolhe o codificador. Sem câmera, microfone, chat ou reconexão automática no modo Gamer. O modo vídeo continua com o serviço anterior.

Teste do empacotador em Linux com JDK 17 e FFmpeg com libx264 em uma pasta temporária vazia, passando a raiz do projeto como primeiro argumento para tools/test-gamer.sh.
