@echo off
setlocal
cd /d "%~dp0"

:: Unblock downloaded DLLs if extracted from an internet archive (no-op if already unblocked)
powershell -NoProfile -ExecutionPolicy Bypass -Command "Get-ChildItem -Path '%~dp0' -Recurse -Filter *.dll -ErrorAction SilentlyContinue | Unblock-File -ErrorAction SilentlyContinue" >nul 2>&1

if exist "%~dp0build\run.bat" if exist "%~dp0build\Astra.jar" (
    call "%~dp0build\run.bat" %*
    exit /b %ERRORLEVEL%
)

call mvn javafx:run %*
endlocal
