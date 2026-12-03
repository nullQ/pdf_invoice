@echo off
setlocal
cd /d "%~dp0"
call "%~dp0java-env.bat"
if errorlevel 1 exit /b 1
if not exist invoice-web\target\pdf_invoice.jar (
  echo Run build.bat first.
  exit /b 1
)
if not defined LIBREOFFICE_PATH set "LIBREOFFICE_PATH=C:\Program Files\LibreOffice\program\soffice.com"
if defined INVOICE_PASSWORD set "SPRING_SECURITY_USER_PASSWORD=%INVOICE_PASSWORD%"
java -jar invoice-web\target\pdf_invoice.jar
