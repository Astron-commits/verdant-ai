@echo off
REM VERDANT AI - instala las dependencias del frontend y descarga las del backend.
cd /d "%~dp0\..\.."
if not exist ".env" (
  copy ".env.example" ".env" >nul
  echo Se creo el archivo .env a partir de .env.example. Edita las claves antes de usar el analisis.
)
echo == Frontend: npm install ==
cd frontend
call npm install || goto :error
cd ..
echo == Backend: descarga de dependencias (Maven Wrapper) ==
cd backend
call mvnw.cmd -q -DskipTests package || goto :error
echo.
echo Instalacion completada.
goto :eof
:error
echo Ocurrio un error durante la instalacion.
exit /b 1
