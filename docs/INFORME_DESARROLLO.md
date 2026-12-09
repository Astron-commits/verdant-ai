# VERDANT AI — Informe de desarrollo (v1.0, 9 de diciembre de 2026)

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
