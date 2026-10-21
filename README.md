# vision-mr

Aplicativo Android de realidade virtual para **Google Cardboard**, feito com **Gradle, Kotlin e Java**.

Usa o **Google Cardboard SDK moderno** (open source, `googlevr/cardboard`), e não o GVR, que é legado.

## O que o app faz

Você fica dentro de um espaço 3D estéreo com 40 cubos coloridos ao redor.

- Mova a cabeça para olhar ao redor: o rastreamento usa o giroscópio do celular.
- Olhe para um cubo: ele fica mais claro.
- Aperte o botão do viewer Cardboard: o cubo é "coletado" e some.

## Estrutura

```
app/                      código do app
  src/main/java/com/visionmr/app/
    MainActivity.kt       activity que hospeda o CardboardView
    VrRenderer.kt         cena 3D, câmeras estéreo e lógica de olhar/coletar (Kotlin)
    gl/GlUtils.java       compilação de shaders OpenGL ES (Java)
    gl/CubeMesh.java      geometria do cubo (Java)
scripts/setup-cardboard-sdk.sh   baixa o Cardboard SDK
.github/workflows/build-apk.yml  gera o APK automaticamente no GitHub
```

## Gerar o APK pelo GitHub (sem instalar nada no computador)

1. Abra o repositório no GitHub e vá em **Actions**.
2. Escolha o workflow **Build APK** e clique em **Run workflow** (ou faça um push).
3. Quando terminar (uns 10 a 20 minutos na primeira vez), abra a execução e, em **Artifacts**, baixe `vision-mr-debug-apk`.
4. Dentro do zip está o `app-debug.apk`.

## Gerar o APK no seu computador

Pré-requisitos: **Android Studio** (versão Panda ou mais nova, com AGP 9.x), JDK 17 e Git.

```bash
git clone https://github.com/kevenmano76-arch/vision-mr.git
cd vision-mr
bash scripts/setup-cardboard-sdk.sh      # baixa o Cardboard SDK (use Git Bash no Windows)
./gradlew :app:assembleDebug             # gera o APK
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.
No Android Studio você também pode usar **Build > Build App Bundle(s) / APK(s) > Build APK(s)**.

Na primeira compilação, o Gradle baixa o NDK 29 automaticamente. Isso é necessário porque o SDK do Cardboard usa código nativo.

## Instalar no celular

1. Ative as **Opções do desenvolvedor** e a **Depuração USB**, ou só permita a instalação de **fontes desconhecidas** no navegador/gerenciador de arquivos.
2. Copie o `app-debug.apk` para o celular e toque nele para instalar.
3. Abra o **Vision MR**, coloque o celular no viewer e aperte o botão.

Na primeira vez, se o viewer não for o Cardboard v1 padrão, escaneie o QR code do viewer com o SDK (função de escanear QR do Cardboard).

## Versões

| Item | Versão |
|---|---|
| Google Cardboard SDK | v1.36.0 (`CARDBOARD_TAG` no script) |
| Android Gradle Plugin | 9.2.0 |
| Gradle | 9.8.0 |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 |

## Próximos passos

Este é o ponto de partida. Dá para evoluir com: menu de início, sons, pontuação na tela, modelos 3D próprios e uma tela de configuração do viewer.
