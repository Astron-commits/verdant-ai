# VERDANT AI — Informe de desarrollo (v2.2, análisis automático, 9 de diciembre de 2026)

## 1. Qué cambió
- **Se eliminaron todas las preguntas al usuario**: selector de especie («¿Sabes qué planta es?»), los 10 rasgos morfológicos, los 41 síntomas marcables, la ubicación de los síntomas, el contexto (riego, exterior…), la extensión y la casilla «No veo síntomas». En el backend desaparecen el parámetro `observation` de `POST /api/analyses`, el modelo `Observation`, la clave de rasgos `SpeciesKeyMatcher`, el motor `LocalAnalysisEngine` y los endpoints `/api/knowledge/observation-catalog` y `/api/knowledge/species-index`.
- **Análisis visual real**: Pl@ntNet MobileNetV4 (PlantCLEF 2024, 7 806 especies), MobileCLIP-S0 (tipo de foto y especies de la base no cubiertas) y MobileNetV2 PlantVillage (enfermedades de hoja). En la web se ejecutan con ONNX Runtime Web en el navegador; en el backend, con ONNX Runtime para Java (`ai.verdant.vision`). Mismo algoritmo de fusión en `analysis.ts` y `AutoAnalysisEngine`.
- Nueva sección **«ANÁLISIS DE SALUD VEGETAL»** con 6 tarjetas; informes rápido, completo y PDF (≤ 2 páginas) a partir del análisis automático; mensaje acordado cuando las fotos no bastan.

## 2. Pruebas
- Frontend: 17 pruebas (Vitest) y comprobación de tipos. Backend: 37 pruebas (JUnit), incluida una con los modelos reales.
- Navegador (Chrome, escritorio 1366 px y móvil 390 px) sobre la compilación estática y sobre la versión con servidor: subir fotos → PLANTEAR → análisis automático (unos 4 s con los modelos ya en caché) → 6 tarjetas → informe rápido → informe completo → PDF descargado (1–2 páginas), sin errores de consola y sin ninguna pregunta de síntomas.
- Casos comprobados: margaritas (Leucanthemum maximum, probable 94 %, fuera de la base), hoja de manzano con sarna (manzano probable + sarna sospechada con tratamiento de la ficha), hojas de papa con tizón temprano (sospechado), foto de una persona (fotos insuficientes) y hoja de papa de campo que los modelos no reconocen (estado indeterminado, sin diagnóstico inventado).

- **Publicado y comprobado en la web real** (https://astron-commits.github.io/verdant-ai/, 9 de diciembre de 2026, 10:00 hora de Lima): manzano con sarna (escritorio), margaritas + dalia (móvil, incierta entre dos especies), foto de una persona (fotos insuficientes) y hoja de papa con tizón temprano (móvil). En los cuatro casos: sin preguntas de síntomas, análisis automático, 6 tarjetas, informe rápido, informe completo y PDF descargado (1–2 páginas), sin errores en la consola.

## 3. Límites conocidos
- Precisión medida: Pl@ntNet es fiable con plantas completas y flores; MobileCLIP identifica especies por la hoja en ~10 % de los casos; el modelo de hojas, en fotos de campo (PlantDoc), solo pasó los filtros en 39 de 108 fotos y acertó el cultivo en 24 de ellas. El tomate no está en PlantCLEF.
- La primera visita a la web descarga unos 53 MB de modelos (después quedan en caché).
- El modelo de hojas solo conoce 14 cultivos y 26 enfermedades; las demás plantas se evalúan con la medición de color (solo hipótesis).

---

# Historial: informe de la versión 2.1 (publicación gratuita)

## 1. Publicación

- **Página pública:** https://astron-commits.github.io/verdant-ai/ (HTTPS, sin registro ni inicio de sesión).
- **Código fuente:** https://github.com/Astron-commits/verdant-ai (repositorio público, rama `main`).
- **Plataforma:** GitHub Pages, gratis para repositorios públicos, sin tarjeta, sin periodo de prueba y sin suspensión por inactividad.
- **Por qué:** las plataformas gratuitas que ejecutan Java en un servidor (Render, Koyeb) piden tarjeta según sus páginas y foros oficiales. Al llevar el análisis al navegador, la plataforma solo necesita servir archivos, y eso lo hace GitHub Pages gratis y sin dormir.

## 2. Adaptaciones técnicas (v2.0 → v2.1)

| Pieza | Servidor (v2.0, se conserva) | Edición pública (v2.1) |
|---|---|---|
| Análisis de fotos (luz, color, nitidez) | `ImageFeatureExtractor.java` | `frontend/src/engine/imageFeatures.ts` (mismos umbrales, en canvas) |
| Clave de identificación y síntomas | `SpeciesKeyMatcher`, `KnowledgeRetrievalService`, `LocalAnalysisEngine` | `engine/analysis.ts` (mismas reglas) |
| Base de conocimiento | PostgreSQL/SQLite cargada desde JSON | Los mismos JSON empaquetados en la página (`engine/kb.ts`) |
| Informes rápido y completo | `ResultAssembler` | `engine/analysis.ts` |
| PDF (máx. 2 páginas) | OpenPDF | jsPDF (`engine/pdf.ts`), con la misma compactación progresiva |
| Fuentes en tiempo real | GBIF y POWO | GBIF (`engine/external.ts`); POWO no admite llamadas desde navegadores y queda como enlace |
| Publicación | Docker/Render | `.github/workflows/pages.yml` (pruebas → compilación → despliegue) |

La interfaz no se reconstruyó: el cliente `api/client.ts` elige el motor local cuando la página se compila con `VITE_STATIC=true`. No se usa Gemini, DeepSeek ni ningún otro servicio de IA, y no hay claves en el repositorio.

## 3. Pruebas realizadas sobre la página publicada

- Abierta desde fuera del PC de Amos (entorno en la nube), sin cookies ni sesión, en Chrome de escritorio (1366×900) y en emulación de móvil (390×844).
- Flujo completo: 2 fotos → observación guiada → PLANTEAR → identificación «probable» (tomate) y tizón temprano «sospechado» → informe rápido → informe completo con 3 resultados de GBIF en tiempo real → PDF descargado de 2 páginas.
- Base botánica: 25 especies, 27 enfermedades, 12 plagas y 13 fuentes navegables, con búsqueda.
- Sin errores en la consola. Pruebas automáticas del frontend: 14/14 (incluye el motor y el límite de 2 páginas del PDF); backend: 40/40.
- Solo se probó con el motor de Chrome; Firefox y Safari no estaban disponibles en el entorno de pruebas.

## 4. Límites y mantenimiento

Ver `README.md`, sección 14 (límites oficiales de GitHub Pages, cómo actualizar la base de conocimiento y cómo republicar).

---

# Historial: informe de la versión 1.0


## 1. Qué archivos se crearon

127 archivos de código y documentación (sin contar dependencias descargadas):

| Carpeta | Contenido |
|---|---|
| `backend/src/main/java/ai/verdant/` | 64 clases Java: `ai/` (Gemini, DeepSeek, prompts), `search/` (GBIF, POWO, búsqueda paralela), `knowledge/` (recuperación, importación, semilla, sincronización GBIF), `service/` (coordinador del análisis), `pdf/` (informe y logotipo), `image/` (validación de fotos), `domain/` y `repository/` (base de datos), `web/` (API REST y errores), `config/` (seguridad, caché, CORS, límites) |
| `backend/src/main/resources/` | `application.yml` y la base de conocimiento inicial en `knowledge/01-sources.json`, `02-species.json`, `03-diseases.json`, `04-pests.json` |
| `backend/src/test/java/` | 11 archivos de prueba (18 pruebas) y un servidor que simula las APIs externas |
| `frontend/src/` | 26 archivos TypeScript/React: componentes (`Header`, `Hero`, `HeroIllustration`, `UploadSection`, `UploadSlot`, `Results`, `ReportOptions`, `QuickReportView`, `CompleteReportView`, `KnowledgeBase`, `About`…), cliente de la API, tipos, utilidades y estilos (`styles/global.css`) |
| `database/` | `create-database.sql` y `schema-postgresql.sql` (esquema real generado) |
| `scripts/` | `windows/1-instalar.bat`, `2-iniciar-desarrollo.bat`, `3-construir-version-unica.bat` y `build-single.sh` |
| raíz | `README.md`, `.env.example`, `docker-compose.yml`, `.gitignore` |
| `docs/` | `VERDANT_AI_Informe_Tecnico.pdf` (14 páginas) y este informe |

## 2. Tecnologías utilizadas

Java 17+ con Spring Boot 4.1.3 (Web MVC, Data JPA, Validation, Actuator), Caffeine, PostgreSQL 16 / SQLite, OpenPDF 3.0.7, TwelveMonkeys (WEBP), React 19, TypeScript, Vite 8, JUnit 5, MockMvc y Vitest. APIs: Gemini, DeepSeek, GBIF y POWO.

## 3. Qué partes están funcionando (probadas)

- Carga de 1 a 3 imágenes con arrastrar y soltar, vista previa, sustituir, eliminar y validación de formato y tamaño (navegador y servidor).
- Flujo PLANTEAR → tarjetas de resultados → informe rápido → informe completo → PDF (ver y descargar, máximo 2 páginas comprobado).
- Reglas científicas: candidatos con confianza, aviso de identificación no definitiva, petición de más fotos, hipótesis frente a «probable», nunca «confirmado», citas inventadas descartadas.
- Base botánica: 77 registros iniciales, consulta y búsqueda en la web, importación con control de duplicados, errores y avisos.
- PostgreSQL (arranque real) y SQLite (pruebas y versión única).
- Seguridad: claves solo en el servidor, validación por firma de bytes, eliminación de EXIF, límite de solicitudes, token de administración, CORS.
- Interfaz probada en Chrome (escritorio y móvil) sin errores de consola.
- Pruebas automáticas: backend 18/18, frontend 3/3, comprobación de tipos y compilación correctas.

## 4. Qué requiere configuración adicional o no se pudo probar

- **Gemini y DeepSeek:** el código está listo, pero no se llamó a las APIs reales porque no hay claves. Se probó contra un servidor que imita su formato. Al poner las claves, revisa el primer análisis por si algún modelo devuelve un formato ligeramente distinto.
- **GBIF y POWO:** el entorno de desarrollo bloqueaba esos dominios, así que solo se probaron con datos simulados. Desde tu PC con internet deberían funcionar; si no responden, el informe se genera igualmente con la base local y lo indica.
- **Contenido de la base botánica:** redactado a partir de conocimiento establecido, pendiente de verificar registro a registro. Activa `KNOWLEDGE_SCHEDULED_SYNC=true` o llama a `/api/admin/knowledge/sync-gbif` para verificar la taxonomía con GBIF.
- **Ilustración principal:** es una ilustración vectorial original (SVG) dibujada para el proyecto, no una imagen generada con un modelo de imágenes. Puedes sustituirla en `frontend/src/components/HeroIllustration.tsx`.

## 5. APIs que necesitan claves

| API | Variable | Obligatoria |
|---|---|---|
| Gemini | `GEMINI_API_KEY` | Sí, para analizar fotografías |
| DeepSeek | `DEEPSEEK_API_KEY` | No (sin ella los informes usan solo la base local) |
| GBIF, POWO | — | No requieren clave |

## 6. Comandos (Windows)

```bat
copy .env.example .env            REM editar claves y base de datos
scripts\windows\1-instalar.bat
scripts\windows\2-iniciar-desarrollo.bat     REM http://localhost:5173
REM o bien una versión única:
scripts\windows\3-construir-version-unica.bat
java -jar backend\target\verdant-ai.jar      REM http://localhost:8080
```

Pruebas: `cd backend && mvnw.cmd test` · `cd frontend && npm test`.
Para probar la interfaz sin claves: `VERDANT_DEMO_MODE=true` en `.env` (los resultados se marcan como demostración).

## 7. Cómo modificar la página

- Colores y estilos: variables al inicio de `frontend/src/styles/global.css`.
- Textos de la bienvenida: `frontend/src/components/Hero.tsx`; sección del proyecto: `About.tsx`.
- Logotipo: `frontend/src/components/Logo.tsx` (y `backend/.../pdf/LogoPainter.java` para el PDF).
- Tarjetas de resultados: `Results.tsx`; informes: `QuickReportView.tsx` y `CompleteReportView.tsx`.
- Diseño del PDF: `backend/src/main/java/ai/verdant/pdf/ReportPdfGenerator.java`.
- Instrucciones a la IA: `backend/src/main/java/ai/verdant/ai/Prompts.java`.
- Umbrales de identificación (70 %, 15 puntos, 30 %): `service/ResultAssembler.java`.

## 8. Cómo acceder al código

El proyecto se entrega como `verdant-ai.zip` (incluye el historial de Git). Descomprímelo, por ejemplo, en `D:\verdant-ai`. Para subirlo a GitHub: crea un repositorio vacío y ejecuta `git remote add origin <url>` y `git push -u origin master`.

## 9. Cómo continuar el desarrollo

1. Configurar las claves y probar con fotos reales; ajustar los prompts si hace falta.
2. Verificar y ampliar la base de conocimiento (añadir archivos `05-*.json` o usar el endpoint de importación).
3. Añadir migraciones con Flyway antes de pasar a producción.
4. Desplegar con Docker y un PostgreSQL gestionado; sustituir las cachés en memoria por Redis si hay varias instancias.
5. Integrar EPPO (requiere token) y búsqueda en artículos de acceso abierto (Europe PMC).
