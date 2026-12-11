@echo off
rem Build a portable Windows app (ExamGuard.exe + bundled Java) into dist\ExamGuard.
rem The target PC does NOT need Java. Needs JDK 14+ (jpackage) on this PC. ASCII only.
setlocal
cd /d "%~dp0"

set "JDKBIN="
for /f "delims=" %%i in ('where javac 2^>nul') do if not defined JDKBIN set "JDKBIN=%%~dpi"
if not defined JDKBIN (
  echo [ERROR] javac not found. Install JDK 17 or newer and add it to PATH.
  exit /b 1
)
if not exist "%JDKBIN%jpackage.exe" (
  echo [ERROR] jpackage not found in %JDKBIN%. Use JDK 17 or newer.
  exit /b 1
)

rem jpackage can fail on non-ASCII paths, so build in an ASCII temp folder.
set "WORK=%TEMP%\examguard-build"
if exist "%WORK%" rmdir /s /q "%WORK%"
mkdir "%WORK%\classes" "%WORK%\input"
copy /y packaging\console.properties "%WORK%\console.properties" >nul

echo [1/3] Compile
"%JDKBIN%javac" -encoding UTF-8 -d "%WORK%\classes" src\examguard\*.java src\examguard\model\*.java src\examguard\fingerprint\*.java src\examguard\display\*.java src\examguard\analysis\*.java src\examguard\data\*.java src\examguard\exam\*.java src\examguard\ui\*.java src\examguard\ui\cbt\*.java src\examguard\bridge\*.java src\examguard\suspicion\*.java
if errorlevel 1 exit /b 1
copy /y src\examguard\suspicion\*.html "%WORK%\classes\examguard\suspicion\" >nul

echo [2/3] Jar
"%JDKBIN%jar" --create --file "%WORK%\input\examguard.jar" --main-class examguard.Main -C "%WORK%\classes" .
if errorlevel 1 exit /b 1

echo [3/3] jpackage (app image with bundled Java)
"%JDKBIN%jpackage" --type app-image --name ExamGuard --app-version 1.0 ^
  --input "%WORK%\input" --main-jar examguard.jar --main-class examguard.Main ^
  --java-options "-Dfile.encoding=UTF-8" ^
  --add-launcher ExamGuard-console="%WORK%\console.properties" ^
  --dest "%WORK%\dist"
if errorlevel 1 exit /b 1

if exist dist\ExamGuard rmdir /s /q dist\ExamGuard
if not exist dist mkdir dist
xcopy /e /i /q "%WORK%\dist\ExamGuard" dist\ExamGuard >nul
copy /y .env.example dist\ExamGuard\.env.example >nul
rem Question files (questions\*.txt) are read from the folder next to the app.
xcopy /e /i /q /y questions dist\ExamGuard\questions >nul
copy /y packaging\README-run.txt dist\ExamGuard\README-run.txt >nul

rem "build-exe.bat withkey" also copies .env.local (contains the API key) for a one-step demo.
if /i "%~1"=="withkey" (
  if exist .env.local (
    copy /y .env.local dist\ExamGuard\.env.local >nul
    echo [WARN] .env.local with API key copied. Do not share this folder; delete it after the demo.
  ) else (
    echo [WARN] withkey given but .env.local not found.
  )
)

echo.
echo Done: %~dp0dist\ExamGuard\ExamGuard.exe
echo Copy the whole dist\ExamGuard folder to the other PC.
endlocal
