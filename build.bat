@echo off
setlocal
cd /d "%~dp0"
call "%~dp0java-env.bat"
if errorlevel 1 exit /b 1
call mvn -version
if errorlevel 1 exit /b 1
java -version
javac -version
call mvn -B clean package
if errorlevel 1 exit /b 1
echo Built invoice-web\target\pdf_invoice.jar
