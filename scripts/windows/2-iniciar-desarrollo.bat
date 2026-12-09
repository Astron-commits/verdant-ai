@echo off
REM VERDANT AI - inicia backend (http://localhost:8080) y frontend (http://localhost:5173) en dos ventanas.
cd /d "%~dp0\..\.."
start "VERDANT AI - Backend" cmd /k "cd backend && mvnw.cmd spring-boot:run"
start "VERDANT AI - Frontend" cmd /k "cd frontend && npm run dev"
echo Espera unos segundos y abre http://localhost:5173 en tu navegador.
