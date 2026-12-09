# VERDANT AI — Guía para la exposición

> «El conocimiento es libre. La naturaleza nos une.»

**Página pública:** https://astron-commits.github.io/verdant-ai/
**Código:** https://github.com/Astron-commits/verdant-ai

## 1. Idea en 30 segundos

VERDANT AI ayuda a identificar una planta y a evaluar su salud **solo con fotos**: la persona sube hasta 3 fotografías,
pulsa **PLANTEAR** y la plataforma hace el resto. No pregunta por síntomas, manchas, plagas ni enfermedades sospechadas.
Tres **modelos abiertos de reconocimiento visual** miran las fotos y sus resultados se contrastan con una **base de conocimiento
botánica** (25 especies, 27 enfermedades, 12 plagas y 13 fuentes). Resultado: la sección «ANÁLISIS DE SALUD VEGETAL», un
informe rápido, un informe completo y un **PDF de máximo 2 páginas**.

- **Reconocimiento visual real y gratuito:** Pl@ntNet (especie entre 7 806 plantas), MobileCLIP (qué muestra cada foto) y un modelo de hojas entrenado con PlantVillage (enfermedades). Se ejecutan dentro del navegador; no se usa Gemini, DeepSeek ni ningún servicio de pago.
- **Es honesta:** la especie nunca se da por confirmada (como máximo «probable»); lo que los modelos no ven con seguridad se descarta y se avisa; si las fotos no bastan lo dice y sugiere, de forma opcional, una foto más clara o desde otro ángulo.
- **Es gratuita:** se publica en GitHub Pages. Las fotos nunca salen del dispositivo.

## 2. Cómo fluye un análisis

```
Fotos (1–3) ──► vision.ts          MobileCLIP: ¿hoja, flor, planta, persona…?
                                    Pl@ntNet: especie · modelo de hojas: enfermedad (solo en hojas)
             ──► imageFeatures.ts   luz, color y nitidez → "indicios" de color sin confirmar
             ──► analysis.ts        fusión con umbrales y filtros de coherencia
                                    → especie (probable / incierta / insuficiente)
                                    → enfermedad con su ficha de la base → salud, recomendaciones, fuentes
Informe completo ─► external.ts    consulta en tiempo real a GBIF (base mundial de biodiversidad)
PDF ──────────► pdf.ts             informe A4 de máximo 2 páginas, generado en el navegador
```

## 3. Estructura de carpetas

| Carpeta | Para qué sirve |
|---|---|
| `frontend/` | **La página web** (React + TypeScript). Es lo que se publica en GitHub Pages. |
| `frontend/src/engine/` | **El "cerebro" de la versión publicada:** modelos de reconocimiento, análisis, informes y PDF dentro del navegador. |
| `frontend/public/models/` | Los modelos Pl@ntNet y MobileCLIP (formato ONNX, fp16), sus etiquetas y licencias. |
| `tools/vision/` | Scripts con los que se prepararon esos modelos y los vectores de texto. |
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
| `package.json` | Lista de dependencias (React, Vite, jsPDF, ONNX Runtime Web) y comandos (`npm run dev`, `npm test`, `npm run build`). |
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
| `UploadSection.tsx`, `UploadSlot.tsx` | Subida de las 3 fotos (general; hojas, flores o frutos de cerca; otro ángulo opcional), con vista previa y validación. Contiene el botón **PLANTEAR**. No hay preguntas. |
| `AnalysisProgress.tsx` | Animación y barra de progreso (descarga de modelos la primera vez y análisis de cada foto). |
| `Results.tsx` | «ANÁLISIS DE SALUD VEGETAL»: Identificación botánica, Estado de salud, Síntomas detectados, Diagnóstico probable, Recomendaciones y Fuentes científicas. |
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
| `kb.ts` | Carga la base de conocimiento (los JSON) y el vocabulario de síntomas. |
| `vision.ts` | Descarga (una vez, con caché) y ejecuta los 3 modelos con ONNX Runtime Web. Devuelve lo que ve en cada foto, sin interpretar. |
| `diseaseLabels.ts` | Las 38 clases del modelo de hojas en español, con su cultivo y su ficha en la base. |
| `imageFeatures.ts` | Analiza cada foto píxel a píxel: porcentaje de verde, amarillo, zonas marrones o blanquecinas, brillo y nitidez. Devuelve solo **indicios**, nunca diagnósticos. |
| `analysis.ts` | El núcleo: combina los modelos con umbrales (planta ≥ 35 %, probable ≥ 55 %, enfermedad ≥ 80 % y coherente con la familia), consulta la base y arma salud, síntomas, diagnóstico, recomendaciones e informes. |
| `text.ts` | Normaliza textos (tildes, plurales) para comparar síntomas con palabras clave. |
| `external.ts` | Consulta GBIF en tiempo real para el informe completo. Si no hay conexión, el informe sigue con la base local y lo indica. |
| `pdf.ts` | Genera el PDF (A4, logotipo, colores del proyecto). Si no cabe en 2 páginas, compacta el contenido. |
| `localApi.ts` | Conecta todo con la interfaz: guarda los análisis en memoria y genera los informes y el PDF. |
| `engine.test.ts` | Pruebas automáticas del motor con salidas de modelo fijas (fotos sin planta, especie probable o incierta, enfermedad aceptada o descartada, PDF de 2 páginas). |

### Base de conocimiento (`backend/src/main/resources/`)

| Archivo | Qué contiene |
|---|---|
| `knowledge/01-sources.json` | Las 13 fuentes de referencia (GBIF, POWO, CABI, EPPO, USDA…) con su fiabilidad y enlaces. |
| `knowledge/02-species.json` | Las 25 especies: descripción, hojas, flores y cultivo. |
| `knowledge/03-diseases.json` | Las 27 enfermedades y problemas: agente causal, síntomas, palabras clave, tratamiento y prevención. |
| `knowledge/04-pests.json` | Las 12 plagas: síntomas, especies afectadas y control. |
| `catalog/observation-catalog.json` | Vocabulario de síntomas: traduce los cambios de color medidos a las palabras clave de las fichas (ya no se muestra como cuestionario). |

### Publicación y documentación

| Archivo | Qué hace |
|---|---|
| `.github/workflows/pages.yml` | Con cada cambio en `main`: ejecuta las pruebas, compila la página y la publica en GitHub Pages. |
| `README.md` | Manual completo: instalación, uso, funcionamiento, pruebas, seguridad y publicación (sección 14). |
| `docs/INFORME_DESARROLLO.md` | Qué se hizo, qué se probó y qué falta verificar. |
| `docs/VERDANT_AI_Informe_Tecnico.pdf` | Informe técnico de la publicación gratuita. |

### Versión con servidor (opcional, `backend/src/main/java/ai/verdant/`)

Es la misma lógica escrita en Java con Spring Boot: `vision/` (los mismos 3 modelos con ONNX Runtime para Java; se instalan con
`scripts\windows\0-descargar-modelos.bat`), `analysis/` (color de las fotos), `service/` (`AutoAnalysisEngine`: fusión; informes),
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

- **¿Usa inteligencia artificial?** Usa modelos abiertos de reconocimiento de imágenes (redes neuronales ya entrenadas: Pl@ntNet, MobileCLIP y un modelo PlantVillage) que se ejecutan en el navegador. No usa servicios externos como Gemini o DeepSeek, y cada resultado indica qué modelo lo propuso y qué ficha de la base lo respalda.
- **¿Qué tan preciso es?** Reconoce bien plantas completas y flores. Con hojas sueltas y fotos de campo se equivoca más; por eso solo acepta enfermedades con confianza alta y coherentes con la especie, y si duda lo dice.
- **¿Puede equivocarse?** Sí, y lo dice: marca la identificación como incierta o insuficiente y sugiere una foto más clara o desde otro ángulo.
- **¿Dónde se guardan las fotos?** En ningún servidor. Se analizan en el navegador y se descartan al cerrar la página. La primera vez se descargan unos 53 MB de modelos, que quedan guardados en el navegador.
- **¿Tengo que decirle qué síntomas tiene la planta?** No. Solo subes las fotos; VERDANT detecta los síntomas por sí misma.
- **¿Cuánto cuesta publicarla?** Nada: GitHub Pages es gratuito para repositorios públicos.
- **¿Sustituye a un especialista?** No. Es orientativa, y la confirmación requiere examen presencial o de laboratorio.
