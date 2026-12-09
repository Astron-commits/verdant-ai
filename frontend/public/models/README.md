# Modelos de visión de VERDANT AI

En la página pública se ejecutan **dentro del navegador** con ONNX Runtime Web (las fotos no se envían a ningún servidor). El backend Java usa los mismos archivos con ONNX Runtime para Java: `scripts/download-models.sh` (o `scripts\windows\0-descargar-modelos.bat`) los copia a `backend/models` y descarga el modelo de hojas.

| Archivo | Modelo original | Licencia | Uso en VERDANT |
|---|---|---|---|
| `plantclef-mnv4s-fp16.onnx` + `plantclef-labels.json` | [PlantNet/mobilenetv4-conv-s-plantclef2024](https://huggingface.co/PlantNet/mobilenetv4-conv-s-plantclef2024) (revisión `119d3f3`), convertido a fp16 | Apache 2.0 (`LICENSE-plantclef-Apache-2.0.txt`) | Identificar la especie entre 7 806 especies (flora del suroeste de Europa, Pl@ntCLEF 2024). |
| `mobileclip-s0-vision-fp16.onnx` + `clip-classes.json` | [Xenova/mobileclip_s0](https://huggingface.co/Xenova/mobileclip_s0) (revisión `757d59c`), codificador de imagen | Apple (`LICENSE-mobileclip-Apple.txt`) | Saber qué muestra cada foto (hoja, flor, planta, persona…) y reconocer especies de la base local que Pl@ntNet no cubre. |
| Se descarga de Hugging Face al analizar | [onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX](https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX) (revisión `95110a1`), fp16 | «other» (sin licencia explícita; por eso no se redistribuye aquí) | Detectar 38 enfermedades o estados sanos en hojas de 14 cultivos (PlantVillage). |

`clip-classes.json` y `plantclef-labels.json` se generan con `tools/vision/prepare.mjs`; el fp16 de Pl@ntNet con `tools/vision/convert_fp16.py`.
