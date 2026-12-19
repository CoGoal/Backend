@echo off
setlocal
cd /d "%~dp0" || exit /b 1
if not exist .env (
  echo Create Backend/.env from .env.example and set a unique JWT_SECRET for the demo.
  exit /b 1
)
if not defined FRONTEND_CONTEXT if not exist Frontend\Dockerfile if exist ..\Frontend\Dockerfile set "FRONTEND_CONTEXT=../Frontend"
set "MODE=%~1"
if not defined MODE (
  set "MODE=local"
  if defined COMPOSE_FILE (
    set COMPOSE_FILE | findstr /I /L "docker-compose.neon.yml" >nul && set "MODE=neon"
  ) else (
    findstr /R /I "^COMPOSE_FILE=.*docker-compose\.neon\.yml" .env >nul && set "MODE=neon"
  )
)
set "STACK=docker compose -p cogoal-local --env-file .env -f docker-compose.yml -f compose.cogoal-local.yaml"
if /I "%MODE%"=="neon" (
  set "STACK=%STACK% -f docker-compose.neon.yml"
) else if /I not "%MODE%"=="local" (
  echo Usage: Start-CoGoal.cmd [local^|neon]
  exit /b 1
)
echo Starting CoGoal in %MODE% mode.
%STACK% config --quiet || exit /b 1
docker info >nul 2>&1 || docker desktop start --timeout 120 || goto failed
%STACK% up --build -d --wait --wait-timeout 300 gateway frontend || goto failed
for /L %%I in (1,1,45) do (
  powershell.exe -NoProfile -Command "try { $m=Invoke-RestMethod http://127.0.0.1:8088/main/v3/api-docs -TimeoutSec 6; $a=Invoke-RestMethod http://127.0.0.1:8088/auth/v3/api-docs -TimeoutSec 6; if ($m.paths.'/api/v1/goals' -and $m.paths.'/api/v1/pacts/{pactId}/deposits/me/demo'.post -and $a.paths) {exit 0} } catch {} ; exit 1" && goto ready
  timeout /t 2 /nobreak >nul
)
:failed
echo Check Docker Desktop and the service status below. Demo mode requires PACT_PAYMENT_EVENTS=false.
%STACK% ps -a
pause
exit /b 1
:ready
echo Frontend is ready at http://localhost:5173
start "" "http://localhost:5173"
echo CoGoal is ready at http://localhost:8088/swagger-ui.html
start "" "http://localhost:8088/swagger-ui.html"
