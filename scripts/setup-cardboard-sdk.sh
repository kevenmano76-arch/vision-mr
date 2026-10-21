#!/usr/bin/env bash
# Baixa o Google Cardboard SDK (open source, moderno) para o projeto.
# Uso:  bash scripts/setup-cardboard-sdk.sh
# Versão pode ser trocada com:  CARDBOARD_TAG=v1.36.0 bash scripts/setup-cardboard-sdk.sh
set -euo pipefail

TAG="${CARDBOARD_TAG:-v1.36.0}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="$ROOT/third_party/cardboard"

if [ ! -d "$DEST/.git" ]; then
  rm -rf "$DEST"
  mkdir -p "$ROOT/third_party"
  echo ">> Clonando googlevr/cardboard ($TAG) em third_party/cardboard ..."
  git clone --depth 1 --branch "$TAG" https://github.com/googlevr/cardboard.git "$DEST"
else
  echo ">> Cardboard SDK já existe em third_party/cardboard (pulando clone)."
fi

# O módulo :sdk do Cardboard procura os arquivos .proto em <raiz-do-projeto>/proto.
# Como o SDK é usado como submódulo do nosso projeto, copiamos essa pasta para a raiz.
rm -rf "$ROOT/proto"
cp -r "$DEST/proto" "$ROOT/proto"

echo ">> Pronto. Agora rode:  ./gradlew :app:assembleDebug"
