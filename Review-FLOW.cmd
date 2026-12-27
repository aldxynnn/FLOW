@echo off
setlocal
cd /d "%~dp0web" || exit /b 1
where node.exe >nul 2>&1
if errorlevel 1 (
  echo Install Node.js 22 or newer to run FLOW.
  pause
  exit /b 1
)
if not exist "node_modules\vite\bin\vite.js" (
  call npm.cmd ci --no-audit --no-fund
  if errorlevel 1 (
    pause
    exit /b 1
  )
)
if exist "local-preview\FLOW-Online.apk" set "VITE_FLOW_LOCAL_APK=1"
echo FLOW local review - choose Try demo for the sample workspace.
echo Leave this window open. Press Ctrl+C to stop.
call npm.cmd run dev -- --host 127.0.0.1 --port 5186 --open
if errorlevel 1 pause
