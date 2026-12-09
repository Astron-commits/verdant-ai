# VERDANT AI

> «El conocimiento es libre. La naturaleza nos une.»

VERDANT AI es una plataforma web que ayuda a cualquier persona a **identificar plantas**, **evaluar su estado de salud** y **conocer posibles enfermedades, causas y soluciones**. Desde la versión 2.0 **no usa servicios de inteligencia artificial** (se retiraron Gemini y DeepSeek): combina un **análisis local de las fotografías** (luz, color y nitidez), una **observación guiada** que rellena el usuario y una **base de conocimiento botánica** con fuentes registradas, además de **consultas a fuentes especializadas** (GBIF y Plants of the World Online) en el informe completo.

**Página pública (gratis, sin registro):** https://astron-commits.github.io/verdant-ai/ — edición estática publicada en GitHub Pages: todo el análisis se ejecuta en el navegador del visitante con la misma base de conocimiento, y las fotos no salen de su dispositivo.

Principios del proyecto: no inventar resultados, distinguir claramente lo confirmado de lo probable o incierto, separar los síntomas indicados de los indicios calculados en la imagen y citar solo las fuentes realmente utilizadas.

---

## 1. Tecnologías

| Capa | Tecnología |
|---|---|
| Backend | Java 17+ (probado con Java 21), Spring Boot 4.1, Spring Web MVC, Spring Data JPA, Bean Validation, Caffeine (caché) |
| Base de datos | PostgreSQL 16 (principal) · SQLite (alternativa sin instalación) |
| Análisis | Local y determinista, en Java: rasgos de imagen (HSV, laplaciano), clave de rasgos morfológicos y búsqueda de síntomas en la base local |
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
│       ├── analysis/                Análisis local: ImageFeatureExtractor (color, luz, nitidez),
│       │                            ObservationCatalog, SpeciesKeyMatcher (clave de rasgos)
│       ├── search/                  Búsqueda especializada: GbifClient, PowoClient, ExternalSearchService
│       ├── knowledge/               Base de conocimiento: recuperación, importación, semilla, sincronización GBIF
│       ├── service/                 AnalysisCoordinator, LocalAnalysisEngine y ResultAssembler
│       ├── pdf/                     ReportPdfGenerator y LogoPainter (OpenPDF)
│       ├── image/                   Validación y normalización de imágenes
│       ├── domain/, repository/     Entidades JPA y repositorios
│       ├── web/                     Controladores REST y manejo de errores
│       └── config/                  Configuración, caché, CORS, límite de solicitudes, token de administración
│   └── src/main/resources/
│       ├── application.yml          Configuración (lee variables de entorno / .env)
│       ├── knowledge/*.json         Base de conocimiento inicial (fuentes, especies con rasgos, enfermedades, plagas)
│       └── catalog/observation-catalog.json  Rasgos y síntomas de la observación guiada
├── frontend/                        Interfaz web (React + TypeScript)
│   └── src/components/              Header, Hero, UploadSection, Results, ReportOptions, KnowledgeBase…
├── database/                        Script de creación y esquema PostgreSQL de referencia
├── docs/                            Informe técnico (PDF) e informe de desarrollo
├── scripts/                         Scripts de instalación, arranque y construcción (Windows y Linux)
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
```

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

## 6. Cómo funciona el análisis (sin inteligencia artificial)

1. **Fotografías** (1 a 3): se validan por firma de bytes, se reducen a 1280 px y se recodifican a JPEG sin metadatos. `ImageFeatureExtractor` clasifica los píxeles por tono, saturación y brillo y calcula: porcentaje de vegetación, de tonos amarillos dentro de la planta, de zonas marrones o blanquecinas rodeadas de verde, número de manchas aisladas, luminosidad y nitidez (varianza del laplaciano). Si ninguna foto es utilizable (muy oscura o sin vegetación) se piden fotos nuevas. Los resultados se muestran como **indicios sin confirmar**: no identifican especies ni enfermedades.
2. **Observación guiada**: el usuario puede indicar la especie (lista de la base local), describir rasgos (porte, tipo, forma, borde y textura de la hoja, aroma, espinas, látex, color de la flor, tipo de fruto) y marcar síntomas, su ubicación, extensión y condiciones recientes.
3. **Identificación** (`SpeciesKeyMatcher`): los rasgos se comparan con los rasgos registrados en cada ficha. Estados:
   - **Confirmada por información suficiente**: el usuario indicó la especie y al menos 2 rasgos coinciden con su ficha sin contradicciones.
   - **Probable**: sin especie indicada, al menos 4 rasgos coinciden con una única especie sin contradicciones y con ventaja clara; o especie indicada sin contradicciones pero con menos de 2 rasgos.
   - **Incierta**: varias especies compatibles, o la especie indicada contradice rasgos de su ficha (se muestran las contradicciones).
   - **Información insuficiente**: sin especie ni rasgos, o ningún rasgo coincide con la base local.
4. **Salud y causas**: los síntomas marcados usan exactamente las palabras clave de las fichas de enfermedades y plagas, así que se buscan coincidencias en la base local, priorizando los problemas registrados para la especie identificada. Cada causa es **sospechada** (3 o más términos coincidentes y la especie figura como hospedante, o el problema es general) o **hipótesis**, con lo que falta comprobar. El estado de salud se deriva de la gravedad registrada de los síntomas, su extensión y si hay un problema transmisible sospechado. Nunca se da un diagnóstico por confirmado.
5. **Recomendaciones y fuentes**: proceden de los campos de tratamiento, prevención y cultivo de las fichas utilizadas, con sus fuentes. El informe completo añade GBIF y POWO.

**Para un análisis visual real** (reconocer especies o enfermedades directamente en la foto) haría falta un modelo de visión entrenado con imágenes etiquetadas: por ejemplo, un clasificador de especies (Pl@ntNet API, iNaturalist) y un modelo de enfermedades entrenado con conjuntos como PlantVillage, servido con ONNX Runtime o TensorFlow Serving. VERDANT está preparado para incorporarlo como una etapa más que proponga candidatos, que después se contrastarían con la base local.

## 7. Uso

1. Pulsa **Analizar una planta** o ve a **Identificar planta**.
2. Sube de 1 a 3 fotografías (vista general, hojas o flores de cerca, zona con síntomas). Puedes arrastrar y soltar, sustituir o eliminar cada una.
3. Responde a la **observación guiada** (especie si la conoces, rasgos de la planta y síntomas). Todo es opcional, pero sin especie ni rasgos no habrá identificación.
4. Pulsa **PLANTEAR**. Verás las tarjetas: Identificación, Estado de salud, Síntomas, Posibles causas, Recomendaciones y Fuentes, además del resumen «Estado de salud de tu planta».
5. Elige **INFORME RÁPIDO** (en la página) o **INFORME COMPLETO** (consulta GBIF y POWO, diagnóstico diferencial y PDF de máximo 2 páginas A4 para ver o descargar).
6. En **Base botánica** puedes consultar especies, enfermedades, plagas y fuentes.

## 8. API REST (resumen)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/status` | Estado del servicio y modo de análisis |
| POST | `/api/analyses` | PLANTEAR: multipart `images` (1–3), `slots` (1–3) y `observation` (JSON) |
| GET | `/api/analyses/{id}` | Resultado del análisis |
| POST | `/api/analyses/{id}/quick-report` | Informe rápido |
| POST | `/api/analyses/{id}/complete-report` | Informe completo |
| GET | `/api/analyses/{id}/report.pdf[?download=true]` | PDF del informe completo |
| GET | `/api/knowledge/{species,diseases,pests}?q=&page=` | Consulta de la base botánica |
| GET | `/api/knowledge/sources`, `/api/knowledge/stats` | Fuentes registradas y estadísticas |
| GET | `/api/knowledge/observation-catalog`, `/api/knowledge/species-index` | Catálogo de la observación guiada y lista de especies |
| GET | `/api/knowledge/audit` | Registros incompletos de la base y qué les falta |
| POST | `/api/admin/knowledge/import?overwrite=false` | Importar registros (cabecera `X-Admin-Token`) |
| POST | `/api/admin/knowledge/sync-gbif` | Verificar taxonomía con GBIF (cabecera `X-Admin-Token`) |

## 9. Ampliar la base de conocimiento

- **Rasgos de identificación:** cada especie de `02-species.json` tiene un objeto `traits` con los códigos del catálogo (`catalog/observation-catalog.json`). Una especie sin rasgos se puede consultar, pero no aparecerá en la clave de identificación (la auditoría lo indica).
- **Manual (archivos):** añade registros a `backend/src/main/resources/knowledge/*.json` (o un archivo nuevo `05-*.json`). Al arrancar se importan los nuevos y se omiten los duplicados; si un registro existente no tenía rasgos, se le añaden sin sobrescribir nada más.
- **Manual (API):** `POST /api/admin/knowledge/import` con el mismo formato JSON; responde con creados, actualizados, duplicados, errores y avisos.
- **Programada:** `KNOWLEDGE_SCHEDULED_SYNC=true` verifica semanalmente la taxonomía con GBIF (1 petición/segundo, lote limitado), guardando la clave GBIF y una nota de verificación.

> Nota de honestidad: el contenido inicial de la base (descripciones, síntomas, tratamientos) fue redactado a partir de conocimiento botánico y fitopatológico establecido y **está pendiente de verificación** registro a registro. Cada ficha enlaza a las fuentes de referencia (GBIF, POWO, CABI, EPPO, etc.) para contrastarla; el indicador «Taxonomía verificada con GBIF» se activa solo tras la sincronización automática.

## 10. Pruebas

```bat
cd backend  && mvnw.cmd test
cd frontend && npm test && npm run typecheck
```

Las pruebas del frontend incluyen el motor de la edición estática (`src/engine/engine.test.ts`: clave de identificación, síntomas, informes y PDF de máximo 2 páginas). Las pruebas del backend (40) usan SQLite temporal, imágenes sintéticas y un servidor local que **simula** GBIF y POWO (no consumen las APIs reales).

## 11. Solución de errores frecuentes

| Problema | Solución |
|---|---|
| `'java' no se reconoce…` | Instala Java 17+ y reinicia la terminal. Comprueba `JAVA_HOME`. |
| `Connection to localhost:5432 refused` | PostgreSQL no está en marcha o los datos de `.env` no coinciden. Alternativa: `DB_PROFILE=sqlite`. |
| `password authentication failed for user "verdant"` | La contraseña de `DB_PASSWORD` no coincide con la del usuario creado. |
| La web dice «No se pudo contactar con el backend» | Inicia el backend (puerto 8080) antes que el frontend. Revisa `VITE_BACKEND_URL`. |
| «Especie no identificada» | Indica la especie o describe al menos 4 rasgos en la observación guiada. |
| «Necesitamos otra fotografía» | Las fotos están muy oscuras o no muestran vegetación: repítelas con luz natural. |
| La web pública no muestra un cambio | Espera 1–2 minutos a que termine el despliegue (pestaña *Actions* del repositorio) y recarga con Ctrl+F5. |
| GBIF/POWO «No respondió» | Sin internet, cortafuegos o proxy corporativo. El informe se genera igualmente con la base local. |
| `Port 8080 was already in use` | Cambia `BACKEND_PORT` (y `VITE_BACKEND_URL`). |
| Error 413 o «supera el tamaño máximo» | Reduce la imagen o sube `UPLOAD_MAX_FILE_MB`. |
| Caracteres extraños en `.env` | Guarda `.env` sin tildes ni «ñ» en los valores (se lee como archivo de propiedades). |

## 12. Seguridad y privacidad

Sin claves de API; validación de imágenes por firma de bytes; límite de tamaño y resolución; recodificación a JPEG que elimina metadatos EXIF/GPS; fotos solo en memoria (la principal, 30 min para el PDF); sin datos personales; decodificación con submuestreo para no agotar memoria con fotos de 48 MP; límites por IP (por minuto y por día), tope global diario y como máximo 2 análisis simultáneos; la API pública es de solo lectura sobre la base botánica y las rutas de administración exigen token (deshabilitadas si no hay token); los análisis se consultan solo con su identificador aleatorio (UUID); CORS restringido; cabeceras de seguridad; errores sin detalles internos.

## 14. Publicación gratuita (GitHub Pages)

La página pública es la **edición estática**: el mismo frontend compilado con `VITE_STATIC=true`, que en lugar de llamar al backend usa el motor de `frontend/src/engine/` (port fiel en TypeScript del análisis Java) y los mismos JSON de `backend/src/main/resources/knowledge/` y `catalog/`.

- **Coste:** 0 €. GitHub Pages es gratuito para repositorios públicos, sin tarjeta, sin prueba que caduque y sin suspensión por inactividad (la página no "duerme").
- **Límites oficiales:** sitio publicado ≤ 1 GB; ancho de banda orientativo (límite flexible) de 100 GB/mes; cada despliegue debe terminar en 10 minutos; no se permite usarlo como tienda, negocio o SaaS ni para enviar contraseñas o tarjetas. Ver https://docs.github.com/en/pages/getting-started-with-github-pages/github-pages-limits
- **Qué cambia respecto al servidor:** no hay base de datos ni historial (cada análisis vive en la pestaña abierta); el PDF se genera en el navegador (jsPDF); la consulta en tiempo real es a GBIF (POWO no admite llamadas desde navegadores; se mantiene como enlace en las fichas); la importación por API de administración no existe: la base se amplía editando los JSON del repositorio.
- **Cómo se publica:** cada `git push` a `main` ejecuta `.github/workflows/pages.yml` (pruebas → compilación → despliegue). También se puede lanzar a mano en *Actions → Publicar en GitHub Pages → Run workflow*. Requisito único en *Settings → Pages*: *Source = GitHub Actions*.
- **Mantenimiento:** para añadir especies, enfermedades o plagas, edita los JSON (o hazlo desde la web de GitHub con el lápiz ✏️) y guarda en `main`; la página se actualiza sola en 1–2 minutos. Si el despliegue falla, la pestaña *Actions* muestra qué prueba o paso falló y la versión anterior sigue publicada.
- **Probar la edición estática en tu PC:** `cd frontend`, `set VITE_STATIC=true` y `npm run dev` (o `npm run build` y `npm run preview`).

El backend Java (con PostgreSQL/SQLite, historial y API de administración) sigue en el repositorio para uso local o en un servidor propio. Las plataformas gratuitas para servidores Java revisadas (Render, Koyeb) exigen tarjeta, por eso la publicación pública usa la edición estática. `Dockerfile` y `render.yaml` se conservan por si en el futuro se dispone de un servidor.

## 15. Licencia de dependencias

Spring Boot (Apache 2.0), OpenPDF (LGPL 2.1 / MPL 2.0), TwelveMonkeys (BSD-3), PostgreSQL JDBC (BSD-2), sqlite-jdbc (Apache 2.0), Caffeine (Apache 2.0), React (MIT), Vite (MIT), jsPDF (MIT).
