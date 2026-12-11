#!/usr/bin/env bash
# Duo: fetch the on-device speech-recognition model.
#
# The recogniser is sherpa-onnx's *streaming Zipformer transducer* (int8). Its three .onnx files add ~189MB and
# encoder-int8.onnx alone is 182MB, which GitHub refuses to store, so they are not in this repository. Download any
# streaming Zipformer transducer model and put it here with exactly these names:
#
#   app/src/main/assets/sherpa/encoder-int8.onnx
#   app/src/main/assets/sherpa/decoder-int8.onnx
#   app/src/main/assets/sherpa/joiner-int8.onnx
#   app/src/main/assets/sherpa/tokens.txt
#
# The fork was tested with a bilingual Chinese/English one (6257-token BPE vocabulary).
#
# Usage:
#   scripts/duo-asr-model.sh /path/to/an/extracted/model     # copy from a local folder
#   MODEL_URL=https://.../model.tar.bz2 scripts/duo-asr-model.sh   # download and unpack a release archive
#
# Model catalogue: https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/app/src/main/assets/sherpa"
mkdir -p "$DEST"

src_dir="${1:-}"
tmp=""

if [[ -n "${MODEL_URL:-}" ]]; then
  tmp="$(mktemp -d)"
  echo "→ downloading $MODEL_URL"
  curl -fL --retry 3 -o "$tmp/model" "$MODEL_URL"
  case "$MODEL_URL" in
    *.tar.bz2) tar -xjf "$tmp/model" -C "$tmp" ;;
    *.tar.gz|*.tgz) tar -xzf "$tmp/model" -C "$tmp" ;;
    *.zip) unzip -q "$tmp/model" -d "$tmp" ;;
    *) echo "unknown archive type: $MODEL_URL" >&2; exit 1 ;;
  esac
  # the archives keep everything in one top-level folder
  src_dir="$(find "$tmp" -maxdepth 1 -mindepth 1 -type d | head -1)"
fi

if [[ -z "$src_dir" || ! -d "$src_dir" ]]; then
  cat >&2 <<'TXT'
No model folder given.

  1. Download a streaming Zipformer transducer model from
       https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models
  2. Unpack it, then run this script with that folder:
       scripts/duo-asr-model.sh /path/to/sherpa-onnx-streaming-zipformer-...
     or point it at an archive:
       MODEL_URL=https://.../model.tar.bz2 scripts/duo-asr-model.sh

Without the model the app still builds and runs; dictation falls back to Android's speech recogniser.
TXT
  exit 1
fi

copy() { # copy <glob-ish name> <target>
  local found
  found="$(find "$src_dir" -maxdepth 2 -type f -name "$1" | head -1)"
  if [[ -z "$found" ]]; then echo "✗ $1 not found in $src_dir" >&2; return 1; fi
  cp -f "$found" "$DEST/$2"
  echo "✓ $2  ($(du -h "$DEST/$2" | cut -f1))"
}

copy 'encoder*int8*.onnx' encoder-int8.onnx || copy 'encoder*.onnx' encoder-int8.onnx
copy 'decoder*int8*.onnx' decoder-int8.onnx || copy 'decoder*.onnx' decoder-int8.onnx
copy 'joiner*int8*.onnx'  joiner-int8.onnx  || copy 'joiner*.onnx'  joiner-int8.onnx
copy 'tokens.txt'         tokens.txt

[[ -n "$tmp" ]] && rm -rf "$tmp"
echo
echo "Done. Rebuild: ./gradlew :app:assembleDebug"
