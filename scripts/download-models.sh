#!/usr/bin/env sh
# Downloads the pretrained ONNX models into ./models and verifies their SHA-256 checksums.
#   sh scripts/download-models.sh            # required model only (ISNet, ~179 MB)
#   sh scripts/download-models.sh --ai       # + Real-ESRGAN x2/x4 for optional AI upscaling (~134 MB)
#   sh scripts/download-models.sh --all      # + U2Net, U2NetP, RMBG-1.4 (for comparison only)
set -eu
cd "$(dirname "$0")/.."
mkdir -p models

REMBG=https://github.com/danielgatis/rembg/releases/download/v0.0.0
ESRGAN=https://huggingface.co/SceneWorks/real-esrgan-onnx/resolve/main

fetch() { # file url sha256
  if [ -f "models/$1" ] && echo "$3  models/$1" | sha256sum -c --status 2>/dev/null; then
    echo "ok        models/$1"; return
  fi
  echo "download  models/$1"
  curl -fL --retry 3 -o "models/$1.part" "$2"
  echo "$3  models/$1.part" | sha256sum -c --status || { echo "CHECKSUM MISMATCH for $1"; rm -f "models/$1.part"; exit 1; }
  mv "models/$1.part" "models/$1"
}

fetch isnet-general-use.onnx "$REMBG/isnet-general-use.onnx" 60920e99c45464f2ba57bee2ad08c919a52bbf852739e96947fbb4358c0d964a

case "${1:-}" in
  --ai|--all)
    fetch real_esrgan_x2.onnx "$ESRGAN/real_esrgan_x2.onnx" 7115ba92e8a1bfa63d68558ef006ef3d91273a068d321b1439f8bb1c9179002c
    fetch real_esrgan_x4.onnx "$ESRGAN/real_esrgan_x4.onnx" 5c586662929cbc686c1a5c38d9c060dbdb4ea5863a1f7672b8c0761e6b89c033
    ;;
esac
if [ "${1:-}" = "--all" ]; then
  fetch u2net.onnx  "$REMBG/u2net.onnx"  8d10d2f3bb75ae3b6d527c77944fc5e7dcd94b29809d47a739a7a728a912b491
  fetch u2netp.onnx "$REMBG/u2netp.onnx" 309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8
  # BRIA RMBG-1.4: non-commercial licence (https://bria.ai/bria-huggingface-model-license-agreement/)
  fetch rmbg-1.4.onnx https://huggingface.co/briaai/RMBG-1.4/resolve/main/onnx/model.onnx 8cafcf770b06757c4eaced21b1a88e57fd2b66de01b8045f35f01535ba742e0f
fi
echo "done"
