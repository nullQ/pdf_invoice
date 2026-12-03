@echo off
rem Called from build.bat or start.bat. Set PDF_INVOICE_JAVA_HOME to override.
if defined PDF_INVOICE_JAVA_HOME (
    set "JAVA_HOME=%PDF_INVOICE_JAVA_HOME%"
) else (
    set "JAVA_HOME=D:\Program Files\jdk21\jdk21.0.13_1"
)
if not exist "%JAVA_HOME%\bin\javac.exe" (
    echo [ERROR] JDK not found: %JAVA_HOME%
    echo Set PDF_INVOICE_JAVA_HOME to your JDK 21 directory.
    exit /b 1
)
"%JAVA_HOME%\bin\javac.exe" -version 2>&1 | findstr /r /c:"^javac 21\." /c:"^javac 21$" >nul
if errorlevel 1 (
    echo [ERROR] JDK 21 is required.
    exit /b 1
)
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo JAVA_HOME=%JAVA_HOME%
exit /b 0
