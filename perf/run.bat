@echo off
setlocal
set JM=D:\tool_jmeter\apache-jmeter-5.6.3\bin\jmeter.bat
set HERE=%~dp0

set HOST=%1
set PORT=%2
set THREADS=%3
set DURATION=%4

if "%HOST%"=="" set HOST=127.0.0.1
if "%PORT%"=="" set PORT=8099
if "%THREADS%"=="" set THREADS=20
if "%DURATION%"=="" set DURATION=30

echo Target %HOST%:%PORT%  Threads %THREADS%  Duration %DURATION%s
if exist "%HERE%report" rmdir /s /q "%HERE%report"
if exist "%HERE%result.jtl" del /q "%HERE%result.jtl"
if exist "%HERE%jmeter.log" del /q "%HERE%jmeter.log"

call "%JM%" -n -t "%HERE%chaipay-payment.jmx" -Jhost=%HOST% -Jport=%PORT% -Jthreads=%THREADS% -Jduration=%DURATION% -l "%HERE%result.jtl" -e -o "%HERE%report" -j "%HERE%jmeter.log"

echo.
echo Report: %HERE%report\index.html
endlocal