# VERDANT AI

> «El conocimiento es libre. La naturaleza nos une.»

VERDANT AI es una plataforma web que ayuda a cualquier persona a **identificar plantas**, **evaluar su estado de salud** y **conocer posibles enfermedades, causas y soluciones**. Combina inteligencia artificial (Gemini para el análisis visual y DeepSeek para la investigación y el razonamiento), una **base de conocimiento botánica local** con fuentes registradas y **búsqueda en fuentes especializadas** (GBIF y Plants of the World Online).

Principios del proyecto: no inventar resultados, mostrar niveles de confianza, diferenciar hipótesis de conclusiones y citar solo las fuentes realmente utilizadas.

---

## 1. Tecnologías

| Capa | Tecnología |
|---|---|
| Backend | Java 17+ (probado con Java 21), Spring Boot 4.1, Spring Web MVC, Spring Data JPA, Bean Validation, Caffeine (caché) |
| Base de datos | PostgreSQL 16 (principal) · SQLite (alternativa sin instalación) |
| IA | API oficial de Gemini (REST `generateContent`) · API oficial de DeepSeek (`/chat/completions`, compatible con OpenAI) |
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
│       ├── ai/                      Servicios de IA: interfaces VisionAnalyzer y ReasoningEngine,
│       │                            GeminiVisionAnalyzer, DeepSeekReasoningEngine, Prompts
│       ├── search/                  Búsqueda especializada: GbifClient, PowoClient, ExternalSearchService
│       ├── knowledge/               Base de conocimiento: recuperación, importación, semilla, sincronización GBIF
│       ├── service/                 AnalysisCoordinator (sistema de coordinación) y ResultAssembler
│       ├── pdf/                     ReportPdfGenerator y LogoPainter (OpenPDF)
│       ├── image/                   Validación y normalización de imágenes
│       ├── domain/, repository/     Entidades JPA y repositorios
│       ├── web/                     Controladores REST y manejo de errores
│       └── config/                  Configuración, caché, CORS, límite de solicitudes, token de administración
│   └── src/main/resources/
│       ├── application.yml          Configuración (lee variables de entorno / .env)
│       └── knowledge/*.json         Base de conocimiento inicial (fuentes, especies, enfermedades, plagas)
├── frontend/                        Interfaz web (React + TypeScript)
│   └── src/components/              Header, Hero, UploadSection, Results, ReportOptions, KnowledgeBase…
├── database/                        Script de creación y esquema PostgreSQL de referencia
├── docs/                            Informe técnico (PDF) e informe de desarrollo
├── scripts/                         Scripts de instalación, arranque y construcción (Windows y Linux)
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
notepad .env          REM rellena las claves y la base de datos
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

## 6. Configuración de las APIs

Edita `.env` (nunca lo subas a un repositorio; las claves solo viven en el servidor y nunca llegan al navegador):

| Variable | Para qué | Dónde se obtiene |
|---|---|---|
| `GEMINI_API_KEY` | Análisis visual de las fotografías (**obligatoria** para analizar) | [Google AI Studio](https://aistudio.google.com/apikey) |
| `GEMINI_MODEL` | Modelo con soporte de imágenes (por defecto `gemini-3.8-flash`) | [Lista de modelos](https://ai.google.dev/gemini-api/docs/models) |
| `DEEPSEEK_API_KEY` | Razonamiento, diagnóstico diferencial y recomendaciones (opcional pero recomendada) | [Plataforma DeepSeek](https://platform.deepseek.com/api_keys) |
| `DEEPSEEK_QUICK_MODEL` / `DEEPSEEK_COMPLETE_MODEL` | Modelos para cada informe (por defecto `deepseek-flash` / `deepseek-v4-pro`) | [Documentación DeepSeek](https://api-docs.deepseek.com/) |

GBIF y POWO **no requieren clave**. Comportamiento sin claves:

- Sin `GEMINI_API_KEY`: la web muestra un aviso y el botón PLANTEAR responde con un mensaje claro. **No se generan resultados inventados.**
- Sin `DEEPSEEK_API_KEY`: el análisis funciona, pero las causas y el diagnóstico diferencial se ordenan solo por coincidencia con la base local, y la interfaz y el PDF lo indican.
- `VERDANT_DEMO_MODE=true`: permite recorrer toda la aplicación sin claves usando una observación visual **de ejemplo**, señalada en la web y en el PDF. Úsalo solo para probar la interfaz.

**Cambiar de proveedor o modelo:** los modelos se cambian en `.env` sin recompilar. `DEEPSEEK_BASE_URL` acepta cualquier API compatible con OpenAI. Para otro proveedor de visión, implementa la interfaz `VisionAnalyzer` (o `ReasoningEngine`) como un nuevo `@Component`.

## 7. Uso

1. Pulsa **Analizar una planta** o ve a **Identificar planta**.
2. Sube de 1 a 3 fotografías (vista general, hojas o flores de cerca, zona con síntomas). Puedes arrastrar y soltar, sustituir o eliminar cada una.
3. Pulsa **PLANTEAR**. Verás las tarjetas: Identificación, Estado de salud, Síntomas, Posibles causas, Recomendaciones y Fuentes, además del resumen «Estado de salud de tu planta».
4. Elige **INFORME RÁPIDO** (en la página) o **INFORME COMPLETO** (consulta GBIF y POWO, diagnóstico diferencial y PDF de máximo 2 páginas A4 para ver o descargar).
5. En **Base botánica** puedes consultar especies, enfermedades, plagas y fuentes.

## 8. API REST (resumen)

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/status` | Estado de configuración (sin revelar claves) |
| POST | `/api/analyses` | PLANTEAR: multipart `images` (1–3) y `slots` (1–3) |
| GET | `/api/analyses/{id}` | Resultado del análisis |
| POST | `/api/analyses/{id}/quick-report` | Informe rápido |
| POST | `/api/analyses/{id}/complete-report` | Informe completo |
| GET | `/api/analyses/{id}/report.pdf[?download=true]` | PDF del informe completo |
| GET | `/api/knowledge/{species,diseases,pests}?q=&page=` | Consulta de la base botánica |
| GET | `/api/knowledge/sources`, `/api/knowledge/stats` | Fuentes registradas y estadísticas |
| POST | `/api/admin/knowledge/import?overwrite=false` | Importar registros (cabecera `X-Admin-Token`) |
| POST | `/api/admin/knowledge/sync-gbif` | Verificar taxonomía con GBIF (cabecera `X-Admin-Token`) |

## 9. Ampliar la base de conocimiento

- **Manual (archivos):** añade registros a `backend/src/main/resources/knowledge/*.json` (o un archivo nuevo `05-*.json`). Al arrancar se importan los nuevos y se omiten los duplicados.
- **Manual (API):** `POST /api/admin/knowledge/import` con el mismo formato JSON; responde con creados, actualizados, duplicados, errores y avisos.
- **Programada:** `KNOWLEDGE_SCHEDULED_SYNC=true` verifica semanalmente la taxonomía con GBIF (1 petición/segundo, lote limitado), guardando la clave GBIF y una nota de verificación.

> Nota de honestidad: el contenido inicial de la base (descripciones, síntomas, tratamientos) fue redactado a partir de conocimiento botánico y fitopatológico establecido y **está pendiente de verificación** registro a registro. Cada ficha enlaza a las fuentes de referencia (GBIF, POWO, CABI, EPPO, etc.) para contrastarla; el indicador «Taxonomía verificada con GBIF» se activa solo tras la sincronización automática.

## 10. Pruebas

```bat
cd backend  && mvnw.cmd test
cd frontend && npm test && npm run typecheck
```

Las pruebas del backend usan SQLite temporal y un servidor local que **simula** Gemini, DeepSeek, GBIF y POWO (no consumen las APIs reales).

## 11. Solución de errores frecuentes

| Problema | Solución |
|---|---|
| `'java' no se reconoce…` | Instala Java 17+ y reinicia la terminal. Comprueba `JAVA_HOME`. |
| `Connection to localhost:5432 refused` | PostgreSQL no está en marcha o los datos de `.env` no coinciden. Alternativa: `DB_PROFILE=sqlite`. |
| `password authentication failed for user "verdant"` | La contraseña de `DB_PASSWORD` no coincide con la del usuario creado. |
| La web dice «No se pudo contactar con el backend» | Inicia el backend (puerto 8080) antes que el frontend. Revisa `VITE_BACKEND_URL`. |
| «falta configurar GEMINI_API_KEY» | Añade la clave en `.env` y reinicia el backend. |
| «El modelo de Gemini '…' no existe» | Cambia `GEMINI_MODEL` por un modelo vigente con soporte de imágenes. |
| «DeepSeek rechazó la clave» / «sin saldo» | Revisa `DEEPSEEK_API_KEY` y el saldo de tu cuenta. |
| GBIF/POWO «No respondió» | Sin internet, cortafuegos o proxy corporativo. El informe se genera igualmente con la base local. |
| `Port 8080 was already in use` | Cambia `BACKEND_PORT` (y `VITE_BACKEND_URL`). |
| Error 413 o «supera el tamaño máximo» | Reduce la imagen o sube `UPLOAD_MAX_FILE_MB`. |
| Caracteres extraños en `.env` | Guarda `.env` sin tildes ni «ñ» en los valores (se lee como archivo de propiedades). |

## 12. Seguridad y privacidad

Claves solo en el servidor; validación de imágenes por firma de bytes; límite de tamaño y resolución; recodificación a JPEG que elimina metadatos EXIF/GPS; fotos solo en memoria (la principal, 30 min para el PDF); sin datos personales; límite de solicitudes por IP; rutas de administración con token; CORS restringido; el usuario no puede escribir instrucciones a la IA y los prompts ordenan ignorar texto incrustado en imágenes o evidencias; las citas inventadas por el modelo se descartan.

## 13. Licencia de dependencias

Spring Boot (Apache 2.0), OpenPDF (LGPL 2.1 / MPL 2.0), TwelveMonkeys (BSD-3), PostgreSQL JDBC (BSD-2), sqlite-jdbc (Apache 2.0), Caffeine (Apache 2.0), React (MIT), Vite (MIT).
