@echo off
rem Instala Reel.apk en el celular conectado por USB. Doble clic para usarlo.
setlocal
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
cd /d "%~dp0"
if not exist "Reel.apk" (
  echo No encuentro Reel.apk en esta carpeta.
  pause
  exit /b 1
)
echo Celulares conectados:
"%ADB%" devices -l
echo.
echo Si arriba aparece "unauthorized", mira el celular y acepta "Permitir depuracion por USB".
echo Si no aparece ningun dispositivo, revisa el cable y la guia (GUIA.md).
echo.
pause
"%ADB%" -d install -r "Reel.apk"
if errorlevel 1 (
  echo.
  echo *** La instalacion FALLO. Revisa el mensaje de arriba y la guia. ***
) else (
  echo.
  echo Reel quedo instalada. Buscala en el cajon de apps del celular.
)
pause
