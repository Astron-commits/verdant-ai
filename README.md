# VERDANT AI

> «El conocimiento es libre. La naturaleza nos une.»

VERDANT AI es una plataforma web que ayuda a cualquier persona a **identificar plantas**, **evaluar su estado de salud** y **conocer posibles enfermedades, causas y soluciones**. **La persona solo sube las fotografías y pulsa PLANTEAR**: VERDANT no le pregunta por síntomas, manchas, plagas ni enfermedades sospechadas. El análisis es automático: **modelos abiertos de reconocimiento visual** (Pl@ntNet para la especie, MobileCLIP para saber qué muestra cada foto y un modelo de hojas entrenado con PlantVillage para enfermedades), una **medición de color** de las fotos y la **base de conocimiento botánica** con fuentes registradas, además de **consultas a fuentes especializadas** (GBIF y Plants of the World Online) en el informe completo. No usa Gemini, DeepSeek ni ningún servicio de pago: los modelos se ejecutan en el navegador (edición pública) o en el propio servidor (backend Java).

**Página pública (gratis, sin registro):** https://astron-commits.github.io/verdant-ai/ — edición estática publicada en GitHub Pages: todo el análisis (incluidos los modelos de reconocimiento, unos 53 MB que se descargan la primera vez) se ejecuta en el navegador del visitante con la misma base de conocimiento, y las fotos no salen de su dispositivo.

Principios del proyecto: no inventar resultados, no dar nunca una identificación automática por confirmada (como máximo «probable»), descartar lo que los modelos no ven con seguridad, separar lo que detecta el modelo de hojas de los indicios de color y citar solo las fuentes y modelos realmente utilizados.

---

## 1. Tecnologías

| Capa | Tecnología |
|---|---|
| Backend | Java 17+ (probado con Java 21), Spring Boot 4.1, Spring Web MVC, Spring Data JPA, Bean Validation, Caffeine (caché) |
| Base de datos | PostgreSQL 16 (principal) · SQLite (alternativa sin instalación) |
| Reconocimiento visual | ONNX Runtime (Java 1.32 en el servidor, Web 1.31 en el navegador) con Pl@ntNet MobileNetV4 PlantCLEF 2024, MobileCLIP-S0 y MobileNetV2 PlantVillage |
| Análisis | Determinista: fusión de los modelos con umbrales y filtros de coherencia, medición de color (HSV, laplaciano) y búsqueda en la base local |
| Fuentes externas | GBIF API v1 (concordancia taxonómica) · POWO (búsqueda de taxones) |
| PDF | OpenPDF 3.0 (licencia LGPL 2.1 / MPL 2.0, apta para uso comercial y libre) |
| Imágenes | Java ImageIO + TwelveMonkeys (lectura de WEBP, licencia BSD-3) |
| Frontend | React 19 + TypeScript + Vite 8, CSS propio (sin frameworks de UI) |
| Pruebas | JUnit 5, Spring Boot Test, MockMvc, Vitest |

## 2. Organización del código

```
verdant-ai/
├── backend/                         API REST en Java (Spring Boot)
│   ├── pom.xml, mvnw, mvnw.cmd      Maven Wrapper (no hace falta instalar Maven)
│   └── src/main/java/ai/verdant/
│       ├── vision/                  Reconocimiento visual: OnnxVisionAnalyzer (3 modelos ONNX), DiseaseLabels
│       ├── analysis/                ImageFeatureExtractor (color, luz, nitidez) y vocabulario de síntomas
│       ├── search/                  Búsqueda especializada: GbifClient, PowoClient, ExternalSearchService
│       ├── knowledge/               Base de conocimiento: recuperación, importación, semilla, sincronización GBIF
│       ├── service/                 AnalysisCoordinator, AutoAnalysisEngine (fusión) y ResultAssembler
│       ├── pdf/                     ReportPdfGenerator y LogoPainter (OpenPDF)
│       ├── image/                   Validación y normalización de imágenes
│       ├── domain/, repository/     Entidades JPA y repositorios
│       ├── web/                     Controladores REST y manejo de errores
│       └── config/                  Configuración, caché, CORS, límite de solicitudes, token de administración
│   └── src/main/resources/
│       ├── application.yml          Configuración (lee variables de entorno / .env)
│       ├── knowledge/*.json         Base de conocimiento inicial (fuentes, especies con rasgos, enfermedades, plagas)
│       ├── catalog/observation-catalog.json  Vocabulario de síntomas (traduce los signos de color a las fichas)
│       └── vision/disease-labels.json       Clases del modelo de hojas en español y su ficha
├── frontend/                        Interfaz web (React + TypeScript)
│   ├── src/components/              Header, Hero, UploadSection, Results, ReportOptions, KnowledgeBase…
│   ├── src/engine/                  Edición del navegador: vision.ts (modelos), analysis.ts (fusión), pdf.ts
│   └── public/models/               Modelos Pl@ntNet y MobileCLIP (fp16), vectores de texto, etiquetas y licencias
├── tools/vision/                    Scripts que generaron los modelos fp16, los vectores de texto y las etiquetas
├── database/                        Script de creación y esquema PostgreSQL de referencia
├── docs/                            Informe técnico (PDF) e informe de desarrollo
├── scripts/                         Instalación, modelos (download-models.sh / 0-descargar-modelos.bat), arranque y construcción
├── Dockerfile, render.yaml          Publicación en la nube (Render + PostgreSQL en Neon)
├── docker-compose.yml               PostgreSQL opcional con Docker
└── .env.example                     Plantilla de variables de entorno
```

## 3. Requisitos (Windows)

1. **Java 17 o superior** (recomendado 21 LTS): por ejemplo [Eclipse Temurin](https://adoptium.net/). Comprueba con `java -version`.
2. **Node.js 20 o superior** (recomendado 22 LTS): [nodejs.org](https://nodejs.org/). Comprueba con `node -v`.
3. **Base de datos**, una de estas opciones:
   - **PostgreSQL 16** ([instalador para Windows](https://www.postgresql.org/download/windows/)) o con Docker Desktop (`docker compose up -d`).
   - **SQLite**: no requiere instalar nada (pon `DB_PROFILE=sqlite` en `.env`).

> **Poco espacio en C:** puedes copiar la carpeta `verdant-ai` a `D:\verdant-ai` y trabajar ahí. Con SQLite, define `SQLITE_PATH=D:/verdant-ai/verdant.db`. Maven guarda sus descargas en `%USERPROFILE%\.m2`; para moverlas a D: añade `-Dmaven.repo.local=D:\m2` a los comandos de `mvnw.cmd` o crea `%USERPROFILE%\.m2\settings.xml` con `<localRepository>D:\m2</localRepository>`.

## 4. Instalación

```bat
cd D:\verdant-ai
copy .env.example .env
notepad .env          REM datos de la base de datos (no hace falta ninguna clave de API)
scripts\windows\1-instalar.bat
scripts\windows\0-descargar-modelos.bat   REM modelos de reconocimiento para el backend (backend\models)
```

Los modelos Pl@ntNet y MobileCLIP ya están en el repositorio (`frontend/public/models`); el script los copia a `backend/models` y descarga de Hugging Face el modelo de hojas (5 MB, revisión fijada). Sin modelos, el backend responde «Los modelos de reconocimiento visual no están disponibles» y no inventa resultados.

Si usas PostgreSQL instalado en Windows, crea la base de datos una vez (pgAdmin o terminal):

```bat
psql -U postgres -f database\create-database.sql
```

y usa la misma contraseña en `DB_PASSWORD`.

## 5. Ejecución

**Modo desarrollo** (recarga automática de la interfaz):

```bat
scripts\windows\2-iniciar-desarrollo.bat
```

Abre <http://localhost:5173>. El backend queda en <http://localhost:8080>.

Manualmente, en dos terminales:

```bat
cd backend  &&  mvnw.cmd spring-boot:run
cd frontend &&  npm run dev
```

**Versión única** (un solo proceso sirve la API y la página):

```bat
scripts\windows\3-construir-version-unica.bat
java -jar backend\target\verdant-ai.jar
```

Abre <http://localhost:8080>. (En Linux/macOS: `scripts/build-single.sh`.)

## 6. Cómo funciona el análisis automático

El usuario no responde ninguna pregunta: solo sube de 1 a 3 fotos (general; hojas, flores o frutos de cerca; otro ángulo opcional) y pulsa PLANTEAR. El mismo algoritmo existe en TypeScript (`frontend/src/engine/analysis.ts`, edición del navegador) y en Java (`AutoAnalysisEngine` + `ResultAssembler`), con los mismos umbrales.

1. **Preparación de las fotos**: se validan por firma de bytes, se reducen a 1280 px y se recodifican sin metadatos (EXIF/GPS).
2. **Reconocimiento visual** (`vision.ts` / `OnnxVisionAnalyzer`):
   - **MobileCLIP-S0** compara la foto con descripciones precalculadas para saber qué muestra (hoja, flor, fruto, planta, árbol, jardín, persona, edificio, animal, objeto o imagen borrosa) y para puntuar las especies de la base que Pl@ntNet no cubre.
   - **Pl@ntNet MobileNetV4 (PlantCLEF 2024)** propone la especie entre 7 806 plantas; se suma la probabilidad de las especies de la base local (13 de las 25 están cubiertas) y la de cada familia.
   - **Modelo de hojas PlantVillage** (38 clases: 26 enfermedades y 12 estados sanos de 14 cultivos), solo en fotos cuya clase principal es «hoja».
3. **Medición de color** (`ImageFeatureExtractor` / `imageFeatures.ts`): vegetación, amarilleo, zonas oscuras o blanquecinas, manchas, luz y nitidez. Son indicios sin confirmar.
4. **Fusión con filtros** (umbrales en el código):
   - Una foto muestra una planta si hoja + flor + fruto + planta + árbol + jardín ≥ 0,35. Si ninguna la muestra: «Las fotografías no permiten identificar con suficiente precisión…».
   - Especie: Pl@ntNet (una foto segura basta salvo que otra foto muestre con seguridad otra especie), MobileCLIP × 0,85 para las especies que Pl@ntNet no cubre y el cultivo reconocido por el modelo de hojas (× 0,7); +0,1 si coinciden varias fuentes. **Probable** ≥ 0,55, **incierta** ≥ 0,25, si no **insuficiente**. Nunca «confirmada».
   - Enfermedad: el resultado del modelo de hojas solo se acepta con confianza ≥ 0,8 y si no contradice la familia que ve Pl@ntNet (≥ 0,5) ni la especie identificada. Lo descartado se muestra en los avisos.
   - Estado de salud: «requiere atención» si hay enfermedad aceptada, «posible estrés» si hay signos de color, «buena» solo si la especie es probable o el modelo ve la hoja sana; en cualquier otro caso «indeterminado» con el mensaje de fotos insuficientes.
5. **Base de conocimiento**: la enfermedad detectada se enlaza con su ficha (síntomas, agente, tratamiento, prevención y fuentes); los signos de color se traducen al vocabulario de las fichas y solo generan **hipótesis**. Las recomendaciones y fuentes proceden de esas fichas y de la ficha de la especie; los modelos aparecen como fuentes de tipo «Modelo de reconocimiento».
6. **Resultados**: sección «ANÁLISIS DE SALUD VEGETAL» con Identificación botánica, Estado de salud, Síntomas detectados, Diagnóstico probable, Recomendaciones y Fuentes científicas; informe rápido, informe completo (con GBIF y POWO) y PDF de máximo 2 páginas.

**Precisión medida (orientativa).** Pl@ntNet acierta bien con plantas completas y flores. MobileCLIP reconoce la especie a partir de una hoja en solo un 10 % de los casos aproximadamente, por eso pesa menos. El modelo de hojas es muy preciso con fotos de laboratorio (PlantVillage) pero en fotos de campo (PlantDoc) solo 39 de 108 superaron los filtros y 24 de esas tenían el cultivo correcto; por eso se exigen confianza alta y coherencia con la especie. El tomate no está entre las especies de PlantCLEF. Los resultados son orientativos y no sustituyen a un especialista.

**Licencias de los modelos:** Pl@ntNet PlantCLEF 2024 (Apache 2.0) y MobileCLIP (licencia de Apple que permite redistribuirlo con su aviso) se incluyen en `frontend/public/models` con sus licencias. El modelo de hojas (licencia «other») no se redistribuye: se descarga de Hugging Face con revisión fijada.

## 7. Uso

1. Pulsa **Analizar una planta** o ve a **Identificar planta**.
2. Sube de 1 a 3 fotografías: general de la planta; hojas, flores o frutos de cerca; y otro ángulo (opcional). Puedes arrastrar y soltar, sustituir o eliminar cada una. No hay que responder nada.
3. Pulsa **PLANTEAR**. El análisis empieza solo (la primera vez en el navegador se descargan los modelos, con barra de progreso).
4. En **ANÁLISIS DE SALUD VEGETAL** verás: Identificación botánica, Estado de salud, Síntomas detectados, Diagnóstico probable, Recomendaciones y Fuentes científicas. Si las fotos no bastan, se indica y se sugiere (opcionalmente) una foto más clara o desde otro ángulo.
5. Elige **INFORME RÁPIDO** (en la página) o **INFORME COMPLETO** (consulta GBIF y POWO, diagnóstico diferencial y PDF de máximo 2 páginas A4 para ver o descargar).
6. En **Base botánica** puedes consultar especies, enfermedades, plagas y fuentes.

## 8. API REST (resumen)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/status` | Estado del servicio y modo de análisis |
| POST | `/api/analyses` | PLANTEAR: multipart `images` (1–3) y `slots` (1–3). Sin síntomas ni observaciones |
| GET | `/api/analyses/{id}` | Resultado del análisis |
| POST | `/api/analyses/{id}/quick-report` | Informe rápido |
| POST | `/api/analyses/{id}/complete-report` | Informe completo |
| GET | `/api/analyses/{id}/report.pdf[?download=true]` | PDF del informe completo |
| GET | `/api/knowledge/{species,diseases,pests}?q=&page=` | Consulta de la base botánica |
| GET | `/api/knowledge/sources`, `/api/knowledge/stats` | Fuentes registradas y estadísticas |
| GET | `/api/knowledge/audit` | Registros incompletos de la base y qué les falta |
| POST | `/api/admin/knowledge/import?overwrite=false` | Importar registros (cabecera `X-Admin-Token`) |
| POST | `/api/admin/knowledge/sync-gbif` | Verificar taxonomía con GBIF (cabecera `X-Admin-Token`) |

## 9. Ampliar la base de conocimiento

- **Reconocimiento de especies nuevas:** si la especie está entre las 7 806 de PlantCLEF se reconocerá con Pl@ntNet; si no, añade su nombre en `tools/vision/classes.json` y vuelve a generar `clip-classes.json` con `tools/vision/prepare.mjs` para que MobileCLIP la tenga en cuenta.
- **Manual (archivos):** añade registros a `backend/src/main/resources/knowledge/*.json` (o un archivo nuevo `05-*.json`). Al arrancar se importan los nuevos y se omiten los duplicados; si un registro existente no tenía rasgos, se le añaden sin sobrescribir nada más.
- **Manual (API):** `POST /api/admin/knowledge/import` con el mismo formato JSON; responde con creados, actualizados, duplicados, errores y avisos.
- **Programada:** `KNOWLEDGE_SCHEDULED_SYNC=true` verifica semanalmente la taxonomía con GBIF (1 petición/segundo, lote limitado), guardando la clave GBIF y una nota de verificación.

> Nota de honestidad: el contenido inicial de la base (descripciones, síntomas, tratamientos) fue redactado a partir de conocimiento botánico y fitopatológico establecido y **está pendiente de verificación** registro a registro. Cada ficha enlaza a las fuentes de referencia (GBIF, POWO, CABI, EPPO, etc.) para contrastarla; el indicador «Taxonomía verificada con GBIF» se activa solo tras la sincronización automática.

## 10. Pruebas

```bat
cd backend  && mvnw.cmd test
cd frontend && npm test && npm run typecheck
```

Las pruebas del frontend (17) cubren el motor automático con salidas de modelo fijas: fotos sin planta, especie probable dentro y fuera de la base, incierta, enfermedad detectada con su ficha y tratamiento, descarte por familia incoherente o poca confianza, salud indeterminada y PDF de máximo 2 páginas. Las pruebas del backend (37) hacen lo mismo de punta a punta con MockMvc (PLANTEAR sin observación → informes → PDF), comprueban que el cuestionario ya no existe y ejecutan los **modelos reales** sobre una foto de margaritas (se omite si no están instalados). Usan SQLite temporal y un servidor local que **simula** GBIF y POWO.

## 11. Solución de errores frecuentes

| Problema | Solución |
|---|---|
| `'java' no se reconoce…` | Instala Java 17+ y reinicia la terminal. Comprueba `JAVA_HOME`. |
| `Connection to localhost:5432 refused` | PostgreSQL no está en marcha o los datos de `.env` no coinciden. Alternativa: `DB_PROFILE=sqlite`. |
| `password authentication failed for user "verdant"` | La contraseña de `DB_PASSWORD` no coincide con la del usuario creado. |
| La web dice «No se pudo contactar con el backend» | Inicia el backend (puerto 8080) antes que el frontend. Revisa `VITE_BACKEND_URL`. |
| «Especie no identificada» o «Estado indeterminado» | Los modelos no reconocen la planta con seguridad: sube una foto más nítida de la planta completa o de una flor, con luz natural. |
| «Los modelos de reconocimiento visual no están disponibles» | Backend sin modelos: ejecuta `scripts\windows\0-descargar-modelos.bat` (o `scripts/download-models.sh`). En la web, revisa la conexión la primera vez (descarga de unos 53 MB). |
| «Necesitamos otra fotografía» | Las fotos están muy oscuras o no muestran vegetación: repítelas con luz natural. |
| La web pública no muestra un cambio | Espera 1–2 minutos a que termine el despliegue (pestaña *Actions* del repositorio) y recarga con Ctrl+F5. |
| GBIF/POWO «No respondió» | Sin internet, cortafuegos o proxy corporativo. El informe se genera igualmente con la base local. |
| `Port 8080 was already in use` | Cambia `BACKEND_PORT` (y `VITE_BACKEND_URL`). |
| Error 413 o «supera el tamaño máximo» | Reduce la imagen o sube `UPLOAD_MAX_FILE_MB`. |
| Caracteres extraños en `.env` | Guarda `.env` sin tildes ni «ñ» en los valores (se lee como archivo de propiedades). |

## 12. Seguridad y privacidad

Sin claves de API; validación de imágenes por firma de bytes; límite de tamaño y resolución; recodificación a JPEG que elimina metadatos EXIF/GPS; fotos solo en memoria (la principal, 30 min para el PDF); sin datos personales; decodificación con submuestreo para no agotar memoria con fotos de 48 MP; límites por IP (por minuto y por día), tope global diario y como máximo 2 análisis simultáneos; la API pública es de solo lectura sobre la base botánica y las rutas de administración exigen token (deshabilitadas si no hay token); los análisis se consultan solo con su identificador aleatorio (UUID); CORS restringido; cabeceras de seguridad; errores sin detalles internos.

## 14. Publicación gratuita (GitHub Pages)

La página pública es la **edición estática**: el mismo frontend compilado con `VITE_STATIC=true`, que en lugar de llamar al backend usa el motor de `frontend/src/engine/` (mismo algoritmo que el backend Java, con ONNX Runtime Web para los modelos) y los mismos JSON de `backend/src/main/resources/knowledge/` y `catalog/`.

- **Coste:** 0 €. GitHub Pages es gratuito para repositorios públicos, sin tarjeta, sin prueba que caduque y sin suspensión por inactividad (la página no "duerme").
- **Límites oficiales:** sitio publicado ≤ 1 GB; ancho de banda orientativo (límite flexible) de 100 GB/mes; cada despliegue debe terminar en 10 minutos; no se permite usarlo como tienda, negocio o SaaS ni para enviar contraseñas o tarjetas. Ver https://docs.github.com/en/pages/getting-started-with-github-pages/github-pages-limits
- **Qué cambia respecto al servidor:** no hay base de datos ni historial (cada análisis vive en la pestaña abierta); el PDF se genera en el navegador (jsPDF); la consulta en tiempo real es a GBIF (POWO no admite llamadas desde navegadores; se mantiene como enlace en las fichas); la importación por API de administración no existe: la base se amplía editando los JSON del repositorio.
- **Cómo se publica:** cada `git push` a `main` ejecuta `.github/workflows/pages.yml` (pruebas → compilación → despliegue). También se puede lanzar a mano en *Actions → Publicar en GitHub Pages → Run workflow*. Requisito único en *Settings → Pages*: *Source = GitHub Actions*.
- **Mantenimiento:** para añadir especies, enfermedades o plagas, edita los JSON (o hazlo desde la web de GitHub con el lápiz ✏️) y guarda en `main`; la página se actualiza sola en 1–2 minutos. Si el despliegue falla, la pestaña *Actions* muestra qué prueba o paso falló y la versión anterior sigue publicada.
- **Probar la edición estática en tu PC:** `cd frontend`, `set VITE_STATIC=true` y `npm run dev` (o `npm run build` y `npm run preview`).

El backend Java (con PostgreSQL/SQLite, historial y API de administración) sigue en el repositorio para uso local o en un servidor propio. Las plataformas gratuitas para servidores Java revisadas (Render, Koyeb) exigen tarjeta, por eso la publicación pública usa la edición estática. `Dockerfile` y `render.yaml` se conservan por si en el futuro se dispone de un servidor.

## 15. Licencia de dependencias

Spring Boot (Apache 2.0), ONNX Runtime y ONNX Runtime Web (MIT), OpenPDF (LGPL 2.1 / MPL 2.0), TwelveMonkeys (BSD-3), PostgreSQL JDBC (BSD-2), sqlite-jdbc (Apache 2.0), Caffeine (Apache 2.0), React (MIT), Vite (MIT), jsPDF (MIT). Modelos: Pl@ntNet PlantCLEF 2024 (Apache 2.0), MobileCLIP-S0 (licencia de Apple, ver `frontend/public/models/LICENSE-mobileclip-Apple.txt`), MobileNetV2 PlantVillage (descargado de Hugging Face, no redistribuido).
