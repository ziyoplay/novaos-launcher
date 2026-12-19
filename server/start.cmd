@echo off
setlocal
cd /d "%~dp0"
where node >nul 2>nul || (echo Install Node.js 24 LTS first. & exit /b 1)
if not exist node_modules\.package-lock.json (
  call npm.cmd ci --ignore-scripts --no-fund --no-audit
  if errorlevel 1 exit /b 1
)
node launch.mjs --open
