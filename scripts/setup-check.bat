@echo off
setlocal

title NovaCore Bank - System and Setup Diagnostic Check
echo ==============================================================================
echo                NOVACORE BANK - ENVIRONMENT DIAGNOSTIC CHECK
echo ==============================================================================
echo.

set "SCRIPT_DIR=%~dp0"
cd /d "%SCRIPT_DIR%.."

if exist "config\tomcat-path.local.bat" call "config\tomcat-path.local.bat"

set "ALL_OK=1"

echo [1/6] Inspecting Java Runtime and JDK...
set "JAVA_EXE=java"
set "JAVAC_EXE=javac"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JAVAC_EXE=%JAVA_HOME%\bin\javac.exe"

"%JAVA_EXE%" -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java runtime not found in PATH or JAVA_HOME.
    set "ALL_OK=0"
) else (
    echo [OK] Java runtime detected:
    "%JAVA_EXE%" -version
)

"%JAVAC_EXE%" -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java compiler javac not found. Ensure full JDK is installed.
    set "ALL_OK=0"
) else (
    echo [OK] Java compiler javac detected.
)

echo.
echo [2/6] Inspecting Apache Maven...
set "MVN_CMD=mvn"
if defined MAVEN_HOME if exist "%MAVEN_HOME%\bin\mvn.cmd" set "MVN_CMD=%MAVEN_HOME%\bin\mvn.cmd"

call "%MVN_CMD%" -v >nul 2>&1
if errorlevel 1 (
    echo [WARNING] Apache Maven command mvn not found.
    echo           Please define MAVEN_HOME in config\tomcat-path.local.bat
    set "ALL_OK=0"
) else (
    echo [OK] Apache Maven detected.
)

echo.
echo [3/6] Inspecting Apache Tomcat 10.1...
if "%TOMCAT_HOME%"=="" if defined CATALINA_HOME set "TOMCAT_HOME=%CATALINA_HOME%"

if "%TOMCAT_HOME%"=="" (
    echo [WARNING] TOMCAT_HOME is not set.
    echo           Please copy config\tomcat-path.example.bat to config\tomcat-path.local.bat
    echo           and define your local Apache Tomcat 10.1 folder path.
    set "ALL_OK=0"
) else (
    if exist "%TOMCAT_HOME%\bin\catalina.bat" (
        echo [OK] Apache Tomcat detected at: %TOMCAT_HOME%
        if exist "%TOMCAT_HOME%\webapps" (
            echo [OK] webapps deployment directory verified.
        ) else (
            echo [ERROR] webapps directory missing in %TOMCAT_HOME%.
            set "ALL_OK=0"
        )
    ) else (
        echo [ERROR] catalina.bat not found in "%TOMCAT_HOME%\bin".
        set "ALL_OK=0"
    )
)

echo.
echo [4/6] Checking Port 8080 Availability...
netstat -ano | findstr /c:":8080 " >nul 2>&1
if errorlevel 1 (
    echo [OK] Port 8080 is available for NovaCore Bank.
) else (
    echo [NOTICE] Port 8080 is currently in use.
    echo          If Tomcat is already running, run .\scripts\stop-web.bat before launching.
)

echo.
echo [5/6] Checking Project Structure and SQLite Assets...
set "STRUCT_OK=1"
if not exist "src\com\bank\Main.java" set "STRUCT_OK=0"
if not exist "web\customer-dashboard.html" set "STRUCT_OK=0"
if not exist "data\schema.sql" set "STRUCT_OK=0"
if not exist "pom.xml" set "STRUCT_OK=0"

if "%STRUCT_OK%"=="1" (
    echo [OK] Core project assets verified: src, web, data, pom.xml.
) else (
    echo [ERROR] Project root appears incomplete.
    set "ALL_OK=0"
)

if exist "data\bank_master.db" (
    echo [OK] SQLite database verified: data\bank_master.db.
) else (
    echo [INFO] data\bank_master.db will be initialized automatically on first launch.
)

echo.
echo [6/6] Overall Diagnostic Summary:
echo ==============================================================================
if "%ALL_OK%"=="1" (
    echo  STATUS: READY FOR ONE-COMMAND LAUNCH - .\scripts\run-web.bat
    echo  All prerequisites satisfied: Java, Maven, Tomcat 10.1, Project Assets.
) else (
    echo  STATUS: PREREQUISITES REQUIRE ATTENTION
    echo  Please review the warnings above and configure config\tomcat-path.local.bat
)
echo ==============================================================================
echo.

if "%ALL_OK%"=="1" (
    exit /b 0
) else (
    exit /b 1
)
