@echo off
rem Vuelve a construir Reel.apk firmado con tu clave. Doble clic para usarlo.
setlocal
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
cd /d "%~dp0"
call gradlew.bat assembleRelease
if errorlevel 1 (
  echo.
  echo *** La compilacion FALLO. Revisa los mensajes de arriba. ***
  pause
  exit /b 1
)
copy /y "app\build\outputs\apk\release\app-release.apk" "Reel.apk" >nul
echo.
echo Listo: Reel.apk actualizado.
pause
