@echo off
setlocal

title NovaCore Bank - Web Application Shutdown
echo ==============================================================================
echo                NOVACORE BANK - WEB APPLICATION SHUTDOWN
echo ==============================================================================
echo.

set "SCRIPT_DIR=%~dp0"
cd /d "%SCRIPT_DIR%.."

if exist "config\tomcat-path.local.bat" call "config\tomcat-path.local.bat"

if "%TOMCAT_HOME%"=="" if defined CATALINA_HOME set "TOMCAT_HOME=%CATALINA_HOME%"

if "%TOMCAT_HOME%"=="" (
    echo [ERROR] TOMCAT_HOME is not set.
    echo         Please configure TOMCAT_HOME in config\tomcat-path.local.bat
    exit /b 1
)

set "CATALINA_HOME=%TOMCAT_HOME%"
set "CATALINA_BASE=%TOMCAT_HOME%"
if defined JAVA_HOME set "JRE_HOME=%JAVA_HOME%"

if not exist "%TOMCAT_HOME%\bin\shutdown.bat" (
    echo [ERROR] shutdown.bat not found in "%TOMCAT_HOME%\bin".
    exit /b 1
)

echo [1/2] Sending graceful shutdown signal to Apache Tomcat...
call "%TOMCAT_HOME%\bin\shutdown.bat" >nul 2>&1

echo [2/2] Verifying server shutdown on port 8080...
powershell -NoProfile -Command "$stopped = $false; 1..10 | ForEach-Object { $conn = Test-NetConnection -ComputerName localhost -Port 8080 -WarningAction SilentlyContinue; if (-not $conn.TcpTestSucceeded) { $stopped = $true; break }; Start-Sleep -Seconds 1 }; if ($stopped) { Write-Host '[SUCCESS] NovaCore Bank web server stopped cleanly.' -ForegroundColor Green; exit 0 } else { Write-Host '[NOTICE] Port 8080 is still active. Please close the running Tomcat terminal window.' -ForegroundColor Yellow; exit 1 }"

if errorlevel 1 (
    echo.
    echo If Tomcat does not shut down, close its dedicated console window or run:
    echo   "%TOMCAT_HOME%\bin\shutdown.bat"
    exit /b 1
)

echo.
echo ==============================================================================
echo  SHUTDOWN COMPLETE: Database and project files are safely preserved.
echo ==============================================================================
exit /b 0
