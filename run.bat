@echo off
setlocal
cd /d "%~dp0"
call "%~dp0build\run.bat" %*
endlocal

