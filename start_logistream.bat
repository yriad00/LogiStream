@echo off
REM ============================================================
REM LogiStream - One-Click Startup Script
REM Starts Redis, Python AI Service, and Spring Backend
REM ============================================================

echo ============================================================
echo           LogiStream System Startup
echo ============================================================
echo.

REM Get the directory where this script is located
set LOGISTREAM_ROOT=%~dp0

echo [1/3] Starting Redis...
start "LogiStream - Redis" cmd /k "cd /d %LOGISTREAM_ROOT% && docker-compose up redis"

REM Wait for Redis to start
timeout /t 3 /nobreak > nul

echo [2/3] Starting Python AI Service...
start "LogiStream - AI Service" cmd /k "cd /d %LOGISTREAM_ROOT%ai-service && call venv\Scripts\activate && set GEMINI_API_KEY=AIzaSyCGf4FFb44xswJX7_bw3CMtk4rBDAB8Mek && uvicorn main:app --host 0.0.0.0 --port 8000"

REM Wait for AI Service to start
timeout /t 5 /nobreak > nul

echo [3/3] Starting Spring Backend...
start "LogiStream - Backend" cmd /k "cd /d %LOGISTREAM_ROOT%backend && mvn spring-boot:run"

echo.
echo ============================================================
echo All services starting in separate windows!
echo.
echo   - Redis:       http://localhost:6379
echo   - AI Service:  http://localhost:8000
echo   - Backend:     http://localhost:8080
echo.
echo Test: curl -X POST http://localhost:8080/api/logistream/trigger
echo ============================================================
echo.
pause
