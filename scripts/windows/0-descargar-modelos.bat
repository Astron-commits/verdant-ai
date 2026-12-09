@echo off
REM Instala los modelos de reconocimiento visual para el backend Java en backend\models.
cd /d "%~dp0\..\.."
if not exist backend\models mkdir backend\models
for %%f in (plantclef-mnv4s-fp16.onnx mobileclip-s0-vision-fp16.onnx clip-classes.json plantclef-labels.json LICENSE-plantclef-Apache-2.0.txt LICENSE-mobileclip-Apple.txt) do copy /Y "frontend\public\models\%%f" "backend\models\%%f" >nul
if not exist backend\models\plant-disease-mnv2-fp16.onnx curl -fL --retry 3 -o backend\models\plant-disease-mnv2-fp16.onnx "https://huggingface.co/onnx-community/mobilenet_v2_1.0_224-plant-disease-identification-ONNX/resolve/95110a1ffcc188d1b5a36524d52e303e40c2403d/onnx/model_fp16.onnx"
echo Modelos instalados en backend\models
pause
