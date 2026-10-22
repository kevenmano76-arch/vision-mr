#!/usr/bin/env bash
# Prepara as dependências que não ficam no Git:
#  1. Google Cardboard SDK (open source, moderno) em third_party/cardboard
#  2. Modelo MediaPipe Hand Landmarker em app/src/main/assets/hand_landmarker.task
# Uso:  bash scripts/setup-cardboard-sdk.sh
set -euo pipefail

TAG="${CARDBOARD_TAG:-v1.36.0}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="$ROOT/third_party/cardboard"
MODEL_URL="https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task"
MODEL_DEST="$ROOT/app/src/main/assets/hand_landmarker.task"

if [ ! -d "$DEST/.git" ]; then
  rm -rf "$DEST"
  mkdir -p "$ROOT/third_party"
  echo ">> Clonando googlevr/cardboard ($TAG) em third_party/cardboard ..."
  git clone --depth 1 --branch "$TAG" https://github.com/googlevr/cardboard.git "$DEST"
else
  echo ">> Cardboard SDK já existe em third_party/cardboard (pulando clone)."
fi

# O módulo :sdk do Cardboard procura os .proto em <raiz-do-projeto>/proto.
rm -rf "$ROOT/proto"
cp -r "$DEST/proto" "$ROOT/proto"

if [ ! -s "$MODEL_DEST" ]; then
  echo ">> Baixando modelo de mãos (MediaPipe Hand Landmarker)..."
  mkdir -p "$(dirname "$MODEL_DEST")"
  curl -fL --retry 3 -o "$MODEL_DEST" "$MODEL_URL"
else
  echo ">> Modelo de mãos já existe (pulando download)."
fi

echo ">> Pronto. Agora rode:  ./gradlew :app:assembleDebug"
