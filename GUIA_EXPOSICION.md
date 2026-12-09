# VERDANT AI — Guía para la exposición

> «El conocimiento es libre. La naturaleza nos une.»

**Página pública:** https://astron-commits.github.io/verdant-ai/
**Código:** https://github.com/Astron-commits/verdant-ai

## 1. Idea en 30 segundos

VERDANT AI ayuda a identificar una planta y a evaluar su salud a partir de **hasta 3 fotos** y una **observación guiada**
(el usuario marca rasgos y síntomas). Con eso consulta una **base de conocimiento botánica** (25 especies, 27 enfermedades,
12 plagas y 13 fuentes) y genera resultados, un informe rápido, un informe completo y un **PDF de máximo 2 páginas**.

- **No usa inteligencia artificial.** Funciona con reglas claras y comprobables sobre la base de conocimiento.
- **Es honesta:** la identificación se marca como confirmada, probable, incierta o con información insuficiente, y las enfermedades como sospechadas o como hipótesis.
- **Es gratuita:** se publica en GitHub Pages. Todo el análisis se ejecuta en el navegador del visitante, así que no hace falta un servidor de pago y las fotos nunca salen del dispositivo.

## 2. Cómo fluye un análisis

```
Fotos (1–3) ──► imageFeatures.ts   luz, color y nitidez de cada foto → "indicios" sin confirmar
Observación ──► analysis.ts        rasgos → clave de identificación → especie(s) compatibles
                                    síntomas → coincidencia con enfermedades y plagas de la base
                                    → salud, causas, recomendaciones
Informe completo ─► external.ts    consulta en tiempo real a GBIF (base mundial de biodiversidad)
PDF ──────────► pdf.ts             informe A4 de máximo 2 páginas, generado en el navegador
```

## 3. Estructura de carpetas

| Carpeta | Para qué sirve |
|---|---|
| `frontend/` | **La página web** (React + TypeScript). Es lo que se publica en GitHub Pages. |
| `frontend/src/engine/` | **El "cerebro" de la versión publicada:** análisis, informes y PDF dentro del navegador. |
| `backend/src/main/resources/knowledge/` | **La base de conocimiento** en JSON. La usan la página publicada y el servidor. |
| `backend/` (resto) | Versión con servidor Java (Spring Boot), opcional: base de datos, historial y administración. |
| `.github/workflows/` | Publicación automática en GitHub Pages. |
| `docs/` | Informe técnico (PDF) e informe de desarrollo. |
| `database/`, `scripts/`, `Dockerfile`, `render.yaml` | Instalación local y despliegue en servidor (opcionales). |

## 4. Archivos principales y qué hace cada uno

### Página web (`frontend/`)

| Archivo | Qué hace |
|---|---|
| `index.html` | Página base: título, descripción y punto donde se monta la aplicación. |
| `vite.config.ts` | Configura la compilación. Define los dos modos (con servidor o estático) y la ruta `/verdant-ai/` de GitHub Pages. |
| `package.json` | Lista de dependencias (React, Vite, jsPDF) y comandos (`npm run dev`, `npm test`, `npm run build`). |
| `src/main.tsx` | Arranca la aplicación React. |
| `src/App.tsx` | Componente principal: une las secciones y guarda el estado (fotos, resultado, informes). |
| `src/types.ts` | Define la forma de los datos: identificación, salud, síntomas, causas e informes. |
| `src/api/client.ts` | Decide de dónde salen los datos: en la versión publicada usa el motor del navegador (`engine/localApi.ts`) y con servidor llama a la API Java. |
| `src/styles/global.css` | Diseño visual: paleta verde/beige, tarjetas, botones y adaptación a móvil. |

### Componentes de la interfaz (`frontend/src/components/`)

| Archivo | Qué hace |
|---|---|
| `Header.tsx` / `Footer.tsx` | Menú superior y pie de página. |
| `Hero.tsx`, `Logo.tsx` | Portada con el título, el botón «Analizar una planta», la foto de portada y el logotipo (hoja + lupa). |
| `src/assets/*.webp / .jpg` | Fotos de la página (portada, margaritas, hojas rojizas), optimizadas en dos tamaños para que cargue rápido en móvil y en escritorio. |
| `PhotoBand.tsx`, `photos.ts` | Franjas con fotos reales que acompañan cada etapa al ir bajando: margaritas después del formulario («Después de PLANTEAR») y un arbusto de hojas rojizas en «Acerca del proyecto» («Y después del informe»). |
| `HeroIllustration.tsx` | Ilustración vectorial anterior de la portada; se conserva por si se quiere volver a usar. |
| `UploadSection.tsx`, `UploadSlot.tsx` | Subida de las 3 fotos (planta completa, hojas, síntomas), con vista previa y validación. Contiene el botón **PLANTEAR**. |
| `ObservationForm.tsx` | Observación guiada: especie (si se conoce), rasgos de la planta, síntomas, dónde aparecen y contexto. |
| `AnalysisProgress.tsx` | Animación mientras se analiza. |
| `Results.tsx` | Tarjetas de resultados: identificación, salud, síntomas, causas sospechadas y recomendaciones. |
| `ReportOptions.tsx` | Botones **INFORME RÁPIDO** e **INFORME COMPLETO**. |
| `QuickReportView.tsx` | Muestra el informe rápido. |
| `CompleteReportView.tsx` | Muestra el informe completo y los botones **Ver PDF** / **Descargar PDF**. |
| `KnowledgeBase.tsx` | Sección «Base botánica»: navegar y buscar especies, enfermedades, plagas y fuentes. |
| `About.tsx` | «Acerca del proyecto»: qué hace la plataforma y sus límites. |
| `shared.tsx`, `ErrorBox.tsx`, `StatusBanner.tsx`, `icons.tsx` | Piezas reutilizables: insignias de estado, barras de compatibilidad, mensajes de error e iconos. |
| `src/lib/validation.ts`, `imageResize.ts` | Validan formato y tamaño de las fotos y reducen las muy grandes. |

### Motor de análisis en el navegador (`frontend/src/engine/`)

| Archivo | Qué hace |
|---|---|
| `kb.ts` | Carga la base de conocimiento (los JSON) y el catálogo de la observación guiada. |
| `imageFeatures.ts` | Analiza cada foto píxel a píxel: porcentaje de verde, amarillo, zonas marrones o blanquecinas, brillo y nitidez. Devuelve solo **indicios**, nunca diagnósticos. |
| `analysis.ts` | El núcleo: clave de identificación por rasgos, coincidencia de síntomas con enfermedades y plagas, estado de salud, recomendaciones e informes rápido y completo. |
| `text.ts` | Normaliza textos (tildes, plurales) para comparar síntomas con palabras clave. |
| `external.ts` | Consulta GBIF en tiempo real para el informe completo. Si no hay conexión, el informe sigue con la base local y lo indica. |
| `pdf.ts` | Genera el PDF (A4, logotipo, colores del proyecto). Si no cabe en 2 páginas, compacta el contenido. |
| `localApi.ts` | Conecta todo con la interfaz: guarda los análisis en memoria y genera los informes y el PDF. |
| `engine.test.ts` | Pruebas automáticas del motor (identificación, síntomas, informes y límite de 2 páginas del PDF). |

### Base de conocimiento (`backend/src/main/resources/`)

| Archivo | Qué contiene |
|---|---|
| `knowledge/01-sources.json` | Las 13 fuentes de referencia (GBIF, POWO, CABI, EPPO, USDA…) con su fiabilidad y enlaces. |
| `knowledge/02-species.json` | Las 25 especies: descripción, hojas, flores, cultivo y **rasgos** para la identificación. |
| `knowledge/03-diseases.json` | Las 27 enfermedades y problemas: agente causal, síntomas, palabras clave, tratamiento y prevención. |
| `knowledge/04-pests.json` | Las 12 plagas: síntomas, especies afectadas y control. |
| `catalog/observation-catalog.json` | Las opciones de la observación guiada: rasgos, síntomas, ubicaciones y contexto. |

### Publicación y documentación

| Archivo | Qué hace |
|---|---|
| `.github/workflows/pages.yml` | Con cada cambio en `main`: ejecuta las pruebas, compila la página y la publica en GitHub Pages. |
| `README.md` | Manual completo: instalación, uso, funcionamiento, pruebas, seguridad y publicación (sección 14). |
| `docs/INFORME_DESARROLLO.md` | Qué se hizo, qué se probó y qué falta verificar. |
| `docs/VERDANT_AI_Informe_Tecnico.pdf` | Informe técnico de la publicación gratuita. |

### Versión con servidor (opcional, `backend/src/main/java/ai/verdant/`)

Es la misma lógica escrita en Java con Spring Boot: `analysis/` (fotos y clave de identificación), `service/` (análisis e informes),
`knowledge/` (carga e importación de la base), `search/` (GBIF y POWO), `pdf/` (PDF con OpenPDF), `web/` (API REST) y
`config/` (seguridad y límites). Sirve para instalar VERDANT en un servidor propio con base de datos e historial.

## 5. Cómo probarlo y modificarlo

```bat
cd frontend
npm install
set VITE_STATIC=true
npm run dev          (abre http://localhost:5173)
npm test             (pruebas automáticas)
```

Para añadir una especie o una enfermedad, edita el JSON correspondiente en `backend/src/main/resources/knowledge/` y súbelo a `main`. La página pública se actualiza sola en 1 o 2 minutos.

## 6. Preguntas que pueden hacer

- **¿Usa inteligencia artificial?** No. Usa reglas sobre una base de conocimiento con fuentes. Las fotos solo aportan indicios de color, luz y nitidez.
- **¿Puede equivocarse?** Sí, y lo dice: si faltan datos, marca la identificación como incierta o insuficiente y pide más rasgos o fotos.
- **¿Dónde se guardan las fotos?** En ningún servidor. Se analizan en el navegador y se descartan al cerrar la página.
- **¿Cuánto cuesta publicarla?** Nada: GitHub Pages es gratuito para repositorios públicos.
- **¿Sustituye a un especialista?** No. Es orientativa, y la confirmación requiere examen presencial o de laboratorio.
