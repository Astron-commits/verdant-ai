#!/usr/bin/env bash
# Construye la versión única (backend que sirve también el frontend) en Linux/macOS.
set -euo pipefail
cd "$(dirname "$0")/.."
(cd frontend && npm run build)
rm -rf backend/src/main/resources/static
cp -r frontend/dist backend/src/main/resources/static
(cd backend && ./mvnw -q -DskipTests package)
echo "Listo: java -jar backend/target/verdant-ai.jar  ->  http://localhost:8080"
