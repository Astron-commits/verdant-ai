@echo off
REM VERDANT AI - construye una version unica: el backend sirve tambien la pagina web.
REM Resultado: backend\target\verdant-ai.jar  ->  java -jar backend\target\verdant-ai.jar
cd /d "%~dp0\..\.."
cd frontend
call npm run build || goto :error
cd ..
if exist "backend\src\main\resources\static" rmdir /s /q "backend\src\main\resources\static"
xcopy /e /i /q "frontend\dist" "backend\src\main\resources\static" >nul
REM El backend ejecuta los modelos desde backend\models: no hace falta servirlos al navegador.
if exist "backend\src\main\resources\static\models" rmdir /s /q "backend\src\main\resources\static\models"
if exist "backend\src\main\resources\static\ort" rmdir /s /q "backend\src\main\resources\static\ort"
if not exist "backend\models\plant-disease-mnv2-fp16.onnx" call scripts\windows\0-descargar-modelos.bat
cd backend
call mvnw.cmd -q -DskipTests package || goto :error
cd ..
echo.
echo Listo. Ejecuta desde la carpeta backend:  java -jar target\verdant-ai.jar
echo y abre http://localhost:8080
goto :eof
:error
echo Error al construir.
exit /b 1
