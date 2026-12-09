#!/usr/bin/env bash
# Instala los modelos de reconocimiento visual que usa el backend Java (los mismos de la edición del navegador).
#  - Pl@ntNet y MobileCLIP (+ vectores de texto y etiquetas) se copian de frontend/public/models (ya están en el repositorio).
#  - El modelo de hojas PlantVillage se descarga de Hugging Face (revisión fijada; su licencia no permite redistribuirlo aquí).
# Uso: scripts/download-models.sh [carpeta-destino]   (por defecto backend/models)
set -euo pipefail
cd "$(dirname "$0")/.."
DEST="${1:-backend/models}"
mkdir -p "$DEST"
for f in plantclef-mnv4s-fp16.onnx mobileclip-s0-vision-fp16.onnx clip-classes.json plantclef-labels.json \
         LICENSE-plantclef-Apache-2.0.txt LICENSE-mobileclip-Apple.txt; do
  cp "frontend/public/models/$f" "$DEST/$f"
done
URL="https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX/resolve/95110a1ffcc188d1b5a36524d52e303e40c2403d/onnx/model_fp16.onnx"
if [ ! -s "$DEST/plant-disease-mnv2-fp16.onnx" ]; then
  curl -fL --retry 3 -o "$DEST/plant-disease-mnv2-fp16.onnx" "$URL"
fi
echo "Modelos instalados en $DEST (configura VISION_MODELS_DIR si usas otra carpeta)."
