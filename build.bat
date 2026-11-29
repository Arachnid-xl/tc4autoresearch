@echo off
rem ============================================
rem  TC4AutoResearch - standalone ForgeGradle build
rem  Keeps GRADLE_USER_HOME pointed at the real user cache
rem  (the sandbox temp cache has no ForgeGradle MC artifacts)
rem    JDK    : C:\Program Files\Java\zulu17*
rem    Gradle : D:\cursor\mod-gradle\gradle-8.14 (default) or 8.5
rem    Cache  : D:\cursor\mod-gradle\gradle-home  (shared by all versions)
rem  NOTE: this file must stay pure ASCII with CRLF line endings.
rem        cmd.exe reads it as ANSI/GBK; non-ASCII bytes get mangled.
rem ============================================
setlocal enabledelayedexpansion

rem --- Shared Gradle user home (cache lives here, NOT in the gradle-* dirs) ---
rem 2026-11-01: moved here from C:\Users\32174\.gradle so that both
rem gradle-8.5 and gradle-8.14 share ONE set of ForgeGradle/Minecraft
rem artifacts. The gradle-8* folders are DISTRIBUTIONS (the gradle program);
rem putting the cache next to them would be pointless -- Gradle never
rem looks there. The full cache was copied over (forge_gradle + modules-2).
set "GRADLE_USER_HOME=D:\cursor\mod-gradle\gradle-home"
if not exist "%GRADLE_USER_HOME%\caches\forge_gradle" (
    echo [WARN] No forge_gradle cache under %GRADLE_USER_HOME% - first build will re-download MC
)

rem --- Locate JDK 17 ---
rem 2026-11-28: the JDK moved. It used to live under "C:\Program Files\Java\zulu17*",
rem but that directory no longer exists on this machine. The current install is
rem "C:\Program Files\Zulu\zulu-17". Search BOTH layouts (and a couple of common
rem vendors) so a future move does not break the build again.
set "JAVA_HOME="
for /d %%D in ("C:\Program Files\Java\zulu17*") do set "JAVA_HOME=%%D"
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Zulu\zulu-17*") do set "JAVA_HOME=%%D"
)
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Zulu\zulu-17") do set "JAVA_HOME=%%D"
)
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%D"
)
if not defined JAVA_HOME (
    for /d %%D in ("C:\Program Files\Microsoft\jdk-17*") do set "JAVA_HOME=%%D"
)
if not defined JAVA_HOME (
    echo [ERROR] No JDK 17 found. Checked:
    echo         C:\Program Files\Java\zulu17*
    echo         C:\Program Files\Zulu\zulu-17
    echo         C:\Program Files\Eclipse Adoptium\jdk-17*
    echo         C:\Program Files\Microsoft\jdk-17*
    echo         Or set JAVA_HOME manually before running this script.
    pause
    exit /b 1
)

rem --- Locate Gradle ---
rem Usage:  build.bat              -> default (8.14, cache in gradle-home)
rem          build.bat 8.5          -> force gradle 8.5
rem          build.bat 8.14         -> force gradle 8.14
rem
rem 2026-11-01: the shared Gradle user home moved to
rem   D:\cursor\mod-gradle\gradle-home  (the "gradle-*" folders next to it are
rem   Gradle DISTRIBUTIONS, not caches -- caches live in GRADLE_USER_HOME).
rem The full ForgeGradle/Minecraft cache was copied there so 8.5 and 8.14
rem share one set of MC artifacts instead of each re-downloading ~1 GB.
set "GRADLE_VERSION=%~1"
if not defined GRADLE_VERSION set "GRADLE_VERSION=8.14"

set "GRADLE_BAT=D:\cursor\mod-gradle\gradle-%GRADLE_VERSION%\bin\gradle.bat"
if not exist "%GRADLE_BAT%" (
    set "GRADLE_BAT="
    for /d %%D in ("D:\cursor\mod-gradle\gradle-8*") do (
        if not defined GRADLE_BAT set "GRADLE_BAT=%%D\bin\gradle.bat"
    )
)
if not defined GRADLE_BAT (
    echo [ERROR] No gradle-8* found under "D:\cursor\mod-gradle". Fix this path.
    pause
    exit /b 1
)

rem --- Required dependency jar ---
rem 2026-11-28: the prerequisite mod was renamed by its author
rem (Thaumcraft-4-Modern-Port 0.4.107 -> TC4Continuation Thaumcraft 4.3.1).
rem Accept ANY jar in libs/ so a future rename does not break the build,
rem but require at least one to exist.
if not exist "libs\*.jar" (
    echo [ERROR] No prerequisite jar found in libs\
    echo         Put the TC4 jar there, e.g. TC4Continuation Thaumcraft-4.3.1.jar
    pause
    exit /b 1
)

rem --- Clean stale generated client jar ---
if exist "libs\client-1.20.1.jar" del /f /q "libs\client-1.20.1.jar" >nul 2>nul

rem --- Sanity check: right build.gradle revision ---
findstr /c:"tc4auto-build-v14" build.gradle >nul 2>nul
if errorlevel 1 (
    echo [ERROR] build.gradle does not contain the v14 marker. Wrong folder? Delete it and re-extract.
    pause
    exit /b 1
)

rem --- Force srg conversion to re-run ---
if exist "build\srg-convert.done" del /f /q "build\srg-convert.done" >nul 2>nul

rem --- Log file ---
set "LOGDIR=%~dp0build\logs"
if not exist "%LOGDIR%" mkdir "%LOGDIR%"
set "STAMP=%DATE:~0,4%%DATE:~5,2%%DATE:~8,2%-%TIME:~0,2%%TIME:~3,2%%TIME:~6,2%"
set "STAMP=%STAMP: =0%"
set "LOG=%LOGDIR%\build-%STAMP%.log"

echo Using JDK   : %JAVA_HOME%
echo Using Gradle: %GRADLE_BAT%
echo Using Cache : %GRADLE_USER_HOME%
echo ============================================================
echo First build takes 15~30 min: ForgeGradle must decompile/recompile MC.
echo Later builds reuse the cache and are much faster.
echo ============================================================
echo.

rem 2026-11-28:                       org.gradle.java.home     daemon   
rem Gradle daemon           gradle.properties        java.home               JDK          
rem     daemon                                   "Java home supplied is invalid"   
rem --stop                          daemon                 0                        
call "%GRADLE_BAT%" --stop >nul 2>nul

call "%GRADLE_BAT%" build
set "RC=%errorlevel%"

if "%RC%"=="0" goto SUCCESS

echo.
echo [FAIL] First build attempt failed (exit code %RC%). Collecting diagnostic log...
echo.
powershell -NoProfile -Command "$null = & '%GRADLE_BAT%' showDeps build --info 2>&1 | Tee-Object -FilePath '%LOG%'; exit $LASTEXITCODE"
set "RC=%errorlevel%"
copy /y "%LOG%" "%LOGDIR%\last-failed-build.log" >nul
echo.
echo [FAIL] Rebuild failed (exit code %RC%)
echo Build log   : %LOG%
echo Fixed log   : %LOGDIR%\last-failed-build.log
echo.
echo ---------- last 40 log lines ----------
powershell -NoProfile -Command "Get-Content -LiteralPath '%LOG%' -Tail 40"
echo ---------- end of log ----------
goto END

:SUCCESS
echo.
echo [OK] Build succeeded. See build\libs for the output jar (version 1.0.7).

:END
pause
exit /b %RC%
