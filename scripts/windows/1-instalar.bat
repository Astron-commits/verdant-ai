@echo off
REM VERDANT AI - instala las dependencias del frontend y descarga las del backend.
cd /d "%~dp0\..\.."
if not exist ".env" (
  copy ".env.example" ".env" >nul
  echo Se creo el archivo .env a partir de .env.example. Revisa los datos de la base de datos (no hace falta ninguna clave de API).
)
echo == Frontend: npm install ==
cd frontend
call npm install || goto :error
cd ..
echo == Backend: descarga de dependencias (Maven Wrapper) ==
cd backend
call mvnw.cmd -q -DskipTests package || goto :error
echo.
cd ..
echo == Modelos de reconocimiento visual para el backend ==
call scripts\windows\0-descargar-modelos.bat < nul
echo.
echo Instalacion completada.
goto :eof
:error
echo Ocurrio un error durante la instalacion.
exit /b 1
