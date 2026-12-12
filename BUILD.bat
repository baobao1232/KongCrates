@echo off
cd /d "%~dp0"
where mvn >nul 2>&1
if errorlevel 1 (
  echo Maven not found. Install Maven and add it to PATH.
  pause
  exit /b 1
)
call mvn clean package
if errorlevel 1 (
  echo BUILD FAILED
  pause
  exit /b 1
)
echo BUILD SUCCESS - see target folder
pause
