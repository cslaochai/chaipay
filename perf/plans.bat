@echo off
setlocal
set JM=D:\tool_jmeter\apache-jmeter-5.6.3\bin\jmeter.bat
set HERE=%~dp0

:menu
echo.
echo  ===== ChaiPay JMeter Plans =====
echo.
echo   1. Read-only  GET /api/payments      (no write)
echo   2. Order      POST /api/payments     (writes DB)
echo   3. Mixed      read 60%% + order 40%%
echo   4. Smoke run  CLI, writes report
echo   0. Exit
echo.
set CH=
set /p CH=Select 1-4: 

if "%CH%"=="1" goto plan1
if "%CH%"=="2" goto plan2
if "%CH%"=="3" goto plan3
if "%CH%"=="4" goto smoke
if "%CH%"=="0" goto end
goto menu

:ask
set T=
set /p T=Threads [20]: 
if "%T%"=="" set T=20
set D=
set /p D=Duration sec [60]: 
if "%D%"=="" set D=60
goto :eof

:plan1
call :ask
start "" "%JM%" -t "%HERE%readonly.jmx" -Jthreads=%T% -Jduration=%D%
goto end

:plan2
call :ask
start "" "%JM%" -t "%HERE%chaipay-payment.jmx" -Jthreads=%T% -Jduration=%D%
goto end

:plan3
call :ask
set /a R=%T%*3/5
set /a O=%T%-%R%
start "" "%JM%" -t "%HERE%mixed.jmx" -JreadThreads=%R% -JorderThreads=%O% -Jduration=%D%
goto end

:smoke
call :ask
call "%HERE%run.bat" 127.0.0.1 8099 %T% %D%
pause
goto menu

:end
endlocal