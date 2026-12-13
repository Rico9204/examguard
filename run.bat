@echo off
rem Compile and run (Windows). ASCII only so it works in any console code page.
rem Uses java.exe from the SAME folder as javac.exe, so an older Java on PATH cannot break it.
rem
rem   run.bat              exam client only (no server needed)
rem   run.bat linked       exam client that sends signals to the supervisor server (start "run.bat supervisor" first)
rem   run.bat supervisor   supervisor server: webcam demo http://localhost:8787/  dashboard http://localhost:8787/dashboard
rem   run.bat leak         leaked-photo tracing page http://localhost:8788/
rem   run.bat selftest     self tests (exam client + supervisor)
cd /d "%~dp0"

set "JDKBIN="
for /f "delims=" %%i in ('where javac 2^>nul') do if not defined JDKBIN set "JDKBIN=%%~dpi"
if not defined JDKBIN (
  echo [ERROR] javac not found. Install JDK 17 or newer and add it to PATH.
  pause
  exit /b 1
)
echo Using JDK in: %JDKBIN%
"%JDKBIN%javac" -version

if exist out rmdir /s /q out
mkdir out
"%JDKBIN%javac" -encoding UTF-8 -d out src\examguard\*.java src\examguard\model\*.java src\examguard\fingerprint\*.java src\examguard\display\*.java src\examguard\analysis\*.java src\examguard\data\*.java src\examguard\exam\*.java src\examguard\ui\*.java src\examguard\ui\cbt\*.java src\examguard\bridge\*.java src\examguard\suspicion\*.java
if errorlevel 1 (
  echo [ERROR] Compile failed. See messages above.
  pause
  exit /b 1
)
copy /y src\examguard\suspicion\*.html out\examguard\suspicion\ >nul

set "JOPTS=-Dfile.encoding=UTF-8"
set "MAIN=examguard.Main"
if /i "%~1"=="linked" set "JOPTS=%JOPTS% -Dexamguard.signal.url=http://127.0.0.1:8787/exam-signal"
if /i "%~1"=="supervisor" set "MAIN=examguard.suspicion.DemoServer"
if /i "%~1"=="leak" set "MAIN=examguard.suspicion.LeakServer"
if /i "%~1"=="selftest" (
  "%JDKBIN%java" %JOPTS% -cp out examguard.SelfTest
  "%JDKBIN%java" %JOPTS% -cp out examguard.suspicion.SelfTest
  pause
  exit /b
)

echo Starting %MAIN% ... (keep this window open; errors will be shown here)
"%JDKBIN%java" %JOPTS% -cp out %MAIN%
if errorlevel 1 (
  echo.
  echo [ERROR] The program stopped with an error. Copy the messages above.
  pause
)
