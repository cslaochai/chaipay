@echo off
setlocal
set JM=C:\tools\apache-jmeter-5.6.3\bin\jmeter.bat
set HERE=%~dp0

set HOST=%1
set PORT=%2
set THREADS=%3
set DURATION=%4

if "%HOST%"=="" set HOST=127.0.0.1
if "%PORT%"=="" set PORT=8099
if "%THREADS%"=="" set THREADS=20
if "%DURATION%"=="" set DURATION=30

echo 目标 %HOST%:%PORT%  并发 %THREADS%  时长 %DURATION%s
if exist "%HERE%report" rmdir /s /q "%HERE%report"

call "%JM%" -n -t "%HERE%chaipay-payment.jmx" ^
  -Jhost=%HOST% -Jport=%PORT% -Jthreads=%THREADS% -Jduration=%DURATION% ^
  -l "%HERE%result.jtl" -e -o "%HERE%report" -j "%HERE%jmeter.log"

echo.
echo 报告: %HERE%report\index.html
endlocal