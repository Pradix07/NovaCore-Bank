@echo off
setlocal

title NovaCore Bank - One-Command Startup
echo ==========================================
echo           NOVACORE BANK
echo        ONE-COMMAND STARTUP
echo ==========================================
echo.

set "SCRIPT_DIR=%~dp0"
cd /d "%SCRIPT_DIR%.."

REM 1. Load Local Configuration if present
if exist "config\tomcat-path.local.bat" call "config\tomcat-path.local.bat"

REM --- Step 1: Check Java ---
echo [1/6] Checking Java...
set "JAVA_EXE=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"

"%JAVA_EXE%" -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java runtime not detected in PATH or JAVA_HOME.
    echo Please install JDK 25 and configure JAVA_HOME.
    exit /b 1
)
echo [SUCCESS] Java detected
echo.

REM --- Step 2: Check Maven ---
echo [2/6] Checking Maven...
set "MVN_CMD=mvn"
if defined MAVEN_HOME if exist "%MAVEN_HOME%\bin\mvn.cmd" set "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"

call "%MVN_CMD%" -v >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Apache Maven command not detected.
    echo Please install Maven 3.9+ or configure MAVEN_HOME in config\tomcat-path.local.bat.
    exit /b 1
)
echo [SUCCESS] Maven detected
echo.

REM --- Step 3: Check Apache Tomcat 10.1 ---
echo [3/6] Checking Apache Tomcat...
if "%TOMCAT_HOME%"=="" if defined CATALINA_HOME set "TOMCAT_HOME=%CATALINA_HOME%"

if "%TOMCAT_HOME%"=="" (
    echo [ERROR] Apache Tomcat 10.1 is not located.
    echo Please copy config\tomcat-path.example.bat to config\tomcat-path.local.bat
    echo and specify your local TOMCAT_HOME path.
    exit /b 1
)

if not exist "%TOMCAT_HOME%\bin\catalina.bat" (
    echo [ERROR] Apache Tomcat installation invalid: catalina.bat missing in "%TOMCAT_HOME%\bin".
    exit /b 1
)

if not exist "%TOMCAT_HOME%\webapps" (
    echo [ERROR] Apache Tomcat webapps directory missing in "%TOMCAT_HOME%".
    exit /b 1
)
set "CATALINA_HOME=%TOMCAT_HOME%"
set "CATALINA_BASE=%TOMCAT_HOME%"
if defined JAVA_HOME set "JRE_HOME=%JAVA_HOME%"
echo [SUCCESS] Tomcat 10.1 detected
echo.

REM --- Step 4: Build Application with Maven ---
echo [4/6] Building application...
call "%MVN_CMD%" clean package -DskipTests
if errorlevel 1 (
    echo.
    echo [ERROR] Maven build failed.
    echo Please inspect the compiler output above. Outdated WAR will not be deployed.
    exit /b 1
)

if not exist "target\novacore-bank.war" (
    echo [ERROR] Build completed but target\novacore-bank.war was not generated.
    exit /b 1
)
echo [SUCCESS] Maven BUILD SUCCESS
echo.

REM --- Step 5: Deploy WAR ---
echo [5/6] Deploying WAR...
copy /Y "target\novacore-bank.war" "%TOMCAT_HOME%\webapps\novacore-bank.war" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Failed to copy WAR file to "%TOMCAT_HOME%\webapps\novacore-bank.war".
    echo Check folder write permissions and ensure Tomcat is not locking the file.
    exit /b 1
)
echo [SUCCESS] WAR deployed
echo.

REM --- Step 6: Start Application & Verify Readiness ---
echo [6/6] Starting application...

REM Check if Tomcat is already listening on port 8080
netstat -ano | findstr /c:":8080 " >nul 2>&1
if errorlevel 1 (
    REM Start Tomcat in dedicated background console window with bin as working directory
    start "Apache Tomcat 10.1 - NovaCore Bank" /d "%TOMCAT_HOME%\bin" cmd /k "catalina.bat run"
)

REM Wait and probe for application HTTP readiness (Timeout: 45 seconds)
powershell -NoProfile -Command "$ready = $false; 1..45 | ForEach-Object { try { $res = Invoke-WebRequest -Uri 'http://localhost:8080/novacore-bank/' -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop; if ($res.StatusCode -eq 200) { $ready = $true; break } } catch {}; Start-Sleep -Seconds 1 }; if ($ready) { exit 0 } else { exit 1 }"

if errorlevel 1 (
    echo [ERROR] Application failed to respond at http://localhost:8080/novacore-bank/ within timeout.
    echo Please inspect Tomcat deployment logs at:
    echo   "%TOMCAT_HOME%\logs"
    exit /b 1
)

echo [SUCCESS] Application is ready
echo.

REM --- Launch Default Browser ---
start http://localhost:8080/novacore-bank/

echo ==========================================
echo        NOVACORE BANK IS RUNNING
echo ==========================================
echo.
echo Application:
echo http://localhost:8080/novacore-bank/
echo.
echo Customer Portal:
echo http://localhost:8080/novacore-bank/customer-dashboard.html
echo.
echo Admin Portal:
echo http://localhost:8080/novacore-bank/admin-dashboard.html
echo.
echo To stop the server gracefully, run:
echo .\scripts\stop-web.bat
echo ==========================================
exit /b 0
