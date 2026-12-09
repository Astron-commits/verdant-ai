# VERDANT AI — imagen única (frontend React servido por el backend Spring Boot).
# Construcción en tres etapas; la imagen final solo contiene el JRE y el .jar.

# 1) Frontend
FROM node:22-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2) Backend (incluye el frontend compilado como recursos estáticos)
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app/backend
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /app/frontend/dist ./src/main/resources/static
RUN rm -rf src/main/resources/static/models src/main/resources/static/ort
RUN mvn -q -B -DskipTests package

# 3) Ejecución
FROM eclipse-temurin:21-jre
RUN useradd --system --create-home --uid 10001 verdant
WORKDIR /app
COPY --from=backend /app/backend/target/verdant-ai.jar /app/verdant-ai.jar
# Modelos de reconocimiento visual (Pl@ntNet, MobileCLIP y modelo de hojas PlantVillage con revisión fijada)
COPY --from=frontend /app/frontend/public/models /app/models
ADD https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX/resolve/95110a1ffcc188d1b5a36524d52e303e40c2403d/onnx/model_fp16.onnx /app/models/plant-disease-mnv2-fp16.onnx
RUN chmod -R a+r /app/models
USER verdant
ENV PORT=8080 \
    DB_PROFILE=postgres \
    VISION_MODELS_DIR=/app/models \
    FORWARD_HEADERS_STRATEGY=framework \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1 -Djava.awt.headless=true"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/verdant-ai.jar"]
