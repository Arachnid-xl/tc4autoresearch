@echo off
setlocal
rem 2026-11-01: zulu17 已从 17.0.20.1 升级到 17.0.21.0.3，旧路径失效。
rem 用通配符跟随本机实际的 zulu17*，避免下次升级再次断链。
set "JAVA="
for /d %%D in ("C:\Program Files\Java\zulu17*") do set "JAVA=%%D\bin\javac.exe"
if not defined JAVA (
    echo [ERROR] No zulu17* JDK found under "C:\Program Files\Java".
    exit /b 1
)
set "ROOT=D:\cursor\TC4AutoResearch-1.0.5-project"
rem Force the shared Gradle user home (sandbox temp cache lacks ForgeGradle MC artifacts).
rem 2026-11-01: moved to D:\cursor\mod-gradle\gradle-home to match build.bat.
set "GRADLE_USER_HOME=D:\cursor\mod-gradle\gradle-home"
set "OUT=%ROOT%\build\tmp-v2"
set "FG_CACHE=%GRADLE_USER_HOME%\caches\forge_gradle\minecraft_user_repo"

rem --- Classpath: forge mapped jar + MC client + gson + TC4 mod jar ---
rem 2026-11-01: 旧脚本写死了不存在的
rem   build\forge_user_dev\forge-1.20.1-47.3.0_mapped_official_1.20.1.jar
rem 实际工件在 Gradle 缓存里，且 forge 版本是 47.4.23（不是 47.3.0）。
rem 这里改成按文件名搜索 —— forge 小版本升级也不会再断链。
set "CP="
for /f "delims=" %%J in ('dir /b /s "%FG_CACHE%\forge-1.20.1-*_mapped_official_1.20.1.jar" 2^>nul') do if not defined CP set "CP=%%J"
if not defined CP (
    echo [ERROR] No mapped forge jar under "%FG_CACHE%".
    echo         Run build.bat once to populate the Gradle cache first.
    exit /b 1
)
for /f "delims=" %%J in ('dir /b /s "%FG_CACHE%\client.jar" 2^>nul') do if not defined MCP set "MCP=%%J"
for /f "delims=" %%J in ('dir /b /s "%GRADLE_USER_HOME%\caches\modules-2\files-2.1\com.google.code.gson\gson\2.10\gson-2.10.jar" 2^>nul') do if not defined GSON set "GSON=%%J"
set "TC4JAR=%ROOT%\libs\Thaumcraft-4-Modern-Port-0.4.107.jar"

rem FML core + loader (FMLPaths lives in fmlloader, not the main forge jar)
rem + log4j API (Logger)
set "MODS=%GRADLE_USER_HOME%\caches\modules-2\files-2.1\net.minecraftforge"
set "FMLCORE="
for /f "delims=" %%J in ('dir /b /s "%MODS%\fmlcore\fmlcore-1.20.1-47.4.23.jar" 2^>nul') do if not defined FMLCORE set "FMLCORE=%%J"
set "FMLLOADER="
for /f "delims=" %%J in ('dir /b /s "%MODS%\fmlloader\fmlloader-1.20.1-47.4.23.jar" 2^>nul') do if not defined FMLLOADER set "FMLLOADER=%%J"
set "LOG4J="
for /f "delims=" %%J in ('dir /b /s "%GRADLE_USER_HOME%\caches\modules-2\files-2.1\org.apache.logging.log4j\log4j-api\2.19.0\log4j-api-2.19.0.jar" 2^>nul') do if not defined LOG4J set "LOG4J=%%J"

set "CP=%ROOT%\build\classes\java\main;%CP%"
if defined MCP set "CP=%CP%;%MCP%"
if defined GSON set "CP=%CP%;%GSON%"
if defined FMLCORE set "CP=%CP%;%FMLCORE%"
if defined FMLLOADER set "CP=%CP%;%FMLLOADER%"
if defined LOG4J set "CP=%CP%;%LOG4J%"
if exist "%TC4JAR%" set "CP=%CP%;%TC4JAR%"

if exist "%OUT%" rmdir /s /q "%OUT%"
mkdir "%OUT%"

rem Only compile v2 + its direct deps (solver/* + domain/HexCoord)
set "V2="
set "DEPS="
for /r "%ROOT%\src\main\java\com\github\tc4auto\solver" %%F in (*.java) do call :add1 "%%F"
for /r "%ROOT%\src\main\java\com\github\tc4auto\solver\domain" %%F in (*.java) do call :add1 "%%F"
for /r "%ROOT%\src\main\java\com\github\tc4auto\config" %%F in (*.java) do call :add1 "%%F"
goto :compile

:add1
set "V2=%V2% "%~1""
exit /b

:compile
echo [compiling v2 + deps...]
echo [classpath: %CP%]
echo.
rem -J-Dfile.encoding=UTF-8 forces javac's diagnostics to UTF-8 so the
rem Chinese error messages stay readable instead of turning into mojibake.
"%JAVA%" -J-Dfile.encoding=UTF-8 -encoding UTF-8 -d "%OUT%" -cp "%CP%" %V2% > "%ROOT%\build\javac-v2.log" 2>&1
set "RC=%errorlevel%"
echo [exit %RC%]
echo.
echo === ERRORS ONLY ===
rem javac's Chinese output uses "错误:" / "error:" depending on locale - match both.
findstr /N /C:"error:" /C:"错误:" /C:"����:" "%ROOT%\build\javac-v2.log"
echo === END ===
if not "%RC%"=="0" (
    echo.
    echo --- first 40 log lines ---
    powershell -NoProfile -Command "Get-Content -LiteralPath '%ROOT%\build\javac-v2.log' -Encoding UTF8 -TotalCount 40"
)
endlocal
exit /b %RC%
