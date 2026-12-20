@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0"
set LOG=%~dp0build-log.txt
echo Luma - compilacao > "%LOG%"
echo ===== Verificando ambiente ===== >> "%LOG%"

where java >nul 2>nul
if errorlevel 1 (
  echo [ERRO] Java nao encontrado. Instale o JDK 17 ^(Temurin^) e tente de novo.
  echo [ERRO] Java nao encontrado >> "%LOG%"
  goto fim
)
java -version >> "%LOG%" 2>&1

if not exist local.properties (
  if defined ANDROID_HOME (
    set "SDK=%ANDROID_HOME%"
  ) else if exist "%LOCALAPPDATA%\Android\Sdk" (
    set "SDK=%LOCALAPPDATA%\Android\Sdk"
  )
  if not defined SDK (
    echo [ERRO] Android SDK nao encontrado. Instale o Android Studio ^(ele baixa o SDK^) e tente de novo.
    echo [ERRO] Android SDK nao encontrado >> "%LOG%"
    goto fim
  )
  set "SDK_ESC=%SDK:\=\\%"
  echo sdk.dir=%SDK_ESC%> local.properties
)
echo local.properties: >> "%LOG%"
type local.properties >> "%LOG%"

echo ===== Testes unitarios ===== >> "%LOG%"
echo Rodando testes... (a primeira vez baixa muita coisa, pode levar varios minutos)
call gradlew.bat --no-daemon --console=plain testDebugUnitTest >> "%LOG%" 2>&1

echo ===== APK de debug ===== >> "%LOG%"
echo Compilando o APK de debug...
call gradlew.bat --no-daemon --console=plain assembleDebug >> "%LOG%" 2>&1
if errorlevel 1 (
  echo.
  echo [FALHOU] Envie o arquivo build-log.txt para o Claude.
) else (
  echo.
  echo [OK] APK: app\build\outputs\apk\debug\app-debug.apk
  echo [OK] APK gerado >> "%LOG%"
)

:fim
echo.
echo Log salvo em: %LOG%
pause
