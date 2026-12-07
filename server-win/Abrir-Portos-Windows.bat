@echo off
title TM3voltmate - Abrir Portos na Firewall do Windows
set PORT=8080
if not "%~1"=="" set PORT=%~1

net session >nul 2>&1
if %errorlevel% neq 0 (
    echo A pedir permissoes de Administrador para abrir a porta TCP %PORT% na Firewall do Windows...
    powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -ArgumentList '%PORT%' -Verb RunAs"
    exit /b
)

echo ========================================================
echo   TM3voltmate Server - Abertura de Porta TCP %PORT%
echo ========================================================
netsh advfirewall firewall delete rule name="TM3voltmate Server TCP %PORT%" >nul 2>&1
netsh advfirewall firewall add rule name="TM3voltmate Server TCP %PORT%" dir=in action=allow protocol=TCP localport=%PORT% profile=any

if %errorlevel% equ 0 (
    echo [OK] Porta TCP %PORT% aberta na Firewall do Windows Defender!
    echo Agora podes ativar "Acesso Direto" em http://localhost:%PORT%
) else (
    echo [ERRO] Nao foi possivel adicionar a regra na Firewall.
)
echo.
pause
