#!/usr/bin/env bash
# Construye la versión única (backend que sirve también el frontend) en Linux/macOS.
set -euo pipefail
cd "$(dirname "$0")/.."
(cd frontend && npm run build)
rm -rf backend/src/main/resources/static
cp -r frontend/dist backend/src/main/resources/static
# El backend ejecuta los modelos por su cuenta (backend/models): no hace falta servirlos al navegador.
rm -rf backend/src/main/resources/static/models backend/src/main/resources/static/ort
[ -s backend/models/plant-disease-mnv2-fp16.onnx ] || scripts/download-models.sh
(cd backend && ./mvnw -q -DskipTests package)
echo "Listo: java -jar backend/target/verdant-ai.jar  ->  http://localhost:8080"
