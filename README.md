# Vision MR

App Android de realidade mista para **Google Cardboard**, feito com **Gradle, Kotlin e Java**.
Usa a **câmera traseira do celular** para detectar as **duas mãos** e desenhar o esqueleto de 21 pontos de cada uma, parecido com o hand tracking do Meta Quest 3.

> Status: primeira versão. O código ainda não foi compilado nem testado em aparelho. Veja "Limitações".

## O que o app faz

**Mãos (câmera traseira)**
- Detecta mão esquerda e direita (MediaPipe Hand Landmarker).
- Desenha o esqueleto só quando a mão aparece na câmera.
- Uma linha branca sai do dedo indicador.
- **Pinça** (polegar + indicador juntos) = clique.
- Pinça na **barra branca** embaixo de uma janela = arrastar a janela.

**Menu principal** (barra flutuante, estilo Universal Menu clássico)
- Hora e data.
- **Navegador**: abre uma janela de pesquisa com teclado virtual e envia a pesquisa ao **DuckDuckGo** no navegador do sistema.
- **Câmera**: troca de cenário (hoje só existe o **Espaço**, com Lua e Saturno).
- **Loja**: sem apps por enquanto, com a seção "Atualizações".
- **Biblioteca**: cartões grandes de WhatsApp, YouTube, Discord, Instagram e TikTok. Cada um abre o site correspondente no navegador.
- **YouTube**: botão direto no menu.

**Janelas**: cada tela é uma janela independente, com até 3 abertas ao mesmo tempo. O botão X fecha.

**Botão do viewer Cardboard**: clica no que estiver no centro do olhar.

## Estrutura

```
app/src/main/java/com/visionmr/app/
  MainActivity.kt          câmera (CameraX), permissões e ciclo de vida
  VrRenderer.kt            renderização estéreo (céu, janelas, esqueleto, linha)
  hand/HandTracker.java    wrapper Java do MediaPipe
  input/HandInteraction.kt pinça, raio, hover, arrasto
  ui/Ui.kt                 painéis, botões, janelas e raycast
  ui/Panels.kt             menu, navegador, biblioteca e loja
  scene/SpaceScene.kt      cenário Espaço (gerado em bitmap)
  gl/                      utilitários OpenGL em Java (malhas e shaders)
scripts/setup-cardboard-sdk.sh   baixa o Cardboard SDK e o modelo de mãos
.github/workflows/build-apk.yml  gera o APK no GitHub
```

## Gerar o APK pelo GitHub (sem instalar nada)

1. No repositório, abra **Actions**.
2. Escolha **Build APK** e clique em **Run workflow**.
3. Ao terminar (10 a 20 minutos na primeira vez), abra a execução e baixe `vision-mr-debug-apk` em **Artifacts**.
4. O zip tem o `app-debug.apk`. Copie para o celular e instale (é preciso permitir instalação de fontes desconhecidas).

## Gerar no seu computador

Pré-requisitos: Android Studio (versão Panda ou mais nova), JDK 17 e Git.

```bash
git clone https://github.com/kevenmano76-arch/vision-mr.git
cd vision-mr
bash scripts/setup-cardboard-sdk.sh      # Git Bash no Windows
./gradlew :app:assembleDebug
```

O APK sai em `app/build/outputs/apk/debug/app-debug.apk`.

## Limitações conhecidas

- **Não compilado ainda.** Este sandbox não tem JDK nem Android SDK. O primeiro build pode revelar erros de compilação.
- **Profundidade aproximada:** com uma câmera só, o esqueleto fica num plano fixo a 2 m. Não há a precisão de profundidade do Quest 3.
- **Janelas:** arrastam no plano de profundidade fixo, sem gesto de "agarrar com a mão fechada" ainda.
- **Sites de redes sociais** abrem no navegador e normalmente pedem login (WhatsApp Web exige ler o QR code).
- **Ícones:** a biblioteca usa cartões coloridos com inicial, não as logomarcas oficiais.
- **Lados da mão:** os rótulos esquerda/direita vêm do MediaPipe e podem vir trocados. Dá para inverter depois, se for o caso.
- **Câmera oculta:** a imagem da câmera não aparece, só o esqueleto sobre o cenário. Isso segue a sua descrição, mas é fácil mostrar a câmera de fundo se preferir.
