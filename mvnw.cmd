@echo off
setlocal EnableDelayedExpansion

REM -----------------------------------------------------------------------
REM oracle-ai-bridge Maven Wrapper for Windows
REM
REM Priority:
REM   1. Use mvn already in PATH (fastest)
REM   2. Use a previously downloaded Maven in %USERPROFILE%\.m2\wrapper
REM   3. Download Maven 3.9.9 via PowerShell
REM -----------------------------------------------------------------------

set MAVEN_VERSION=3.9.9
set MAVEN_DIST=apache-maven-%MAVEN_VERSION%
set MAVEN_HOME=%USERPROFILE%\.m2\wrapper\dists\%MAVEN_DIST%\bin
set MAVEN_DOWNLOAD_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip

REM --- 1. Check PATH ---
where mvn >nul 2>&1
if %ERRORLEVEL% == 0 (
    mvn %*
    exit /B %ERRORLEVEL%
)

REM --- 2. Check local wrapper cache ---
if exist "%MAVEN_HOME%\mvn.cmd" (
    "%MAVEN_HOME%\mvn.cmd" %*
    exit /B %ERRORLEVEL%
)

REM --- 3. Download Maven ---
echo Maven not found in PATH. Downloading Apache Maven %MAVEN_VERSION%...
echo URL: %MAVEN_DOWNLOAD_URL%

set MAVEN_ZIP=%TEMP%\apache-maven-%MAVEN_VERSION%-bin.zip
set MAVEN_PARENT=%USERPROFILE%\.m2\wrapper\dists

if not exist "%MAVEN_PARENT%" mkdir "%MAVEN_PARENT%"

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
    "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; ^
     Write-Host 'Downloading...'; ^
     (New-Object Net.WebClient).DownloadFile('%MAVEN_DOWNLOAD_URL%', '%MAVEN_ZIP%'); ^
     Write-Host 'Extracting...'; ^
     Expand-Archive -Path '%MAVEN_ZIP%' -DestinationPath '%MAVEN_PARENT%' -Force; ^
     Remove-Item '%MAVEN_ZIP%' -Force; ^
     Write-Host 'Done.'"

if not exist "%MAVEN_HOME%\mvn.cmd" (
    echo ERROR: Maven download or extraction failed.
    echo Please install Maven manually from https://maven.apache.org/download.cgi
    exit /B 1
)

echo Maven %MAVEN_VERSION% ready.
"%MAVEN_HOME%\mvn.cmd" %*
exit /B %ERRORLEVEL%
