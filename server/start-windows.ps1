# Script de arranque rapido para Windows 11 (Docker Desktop + WSL 2)
$ErrorActionPreference = "Stop"

Write-Host "=== TM3voltmate / TeslaMate Server Setup (Windows 11) ===" -ForegroundColor Cyan

# 1. Verificar Docker
try {
    docker info | Out-Null
} catch {
    Write-Host "ERRO: O Docker Desktop nao esta a correr. Abre o Docker Desktop e tenta novamente." -ForegroundColor Red
    exit 1
}

# 2. Gerar .env automaticamente se nao existir
if (-not (Test-Path ".env")) {
    Write-Host "A gerar ficheiro .env com chaves aleatorias seguras..." -ForegroundColor Yellow

    function New-RandomSecret([int]$Length = 32) {
        $bytes = New-Object byte[] $Length
        [System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
        return ([System.BitConverter]::ToString($bytes) -replace '-', '').ToLower()
    }

    $encKey = New-RandomSecret 24
    $dbPass = New-RandomSecret 18
    $apiToken = New-RandomSecret 24

    @"
ENCRYPTION_KEY=$encKey
DATABASE_USER=teslamate
DATABASE_PASS=$dbPass
DATABASE_NAME=teslamate
API_TOKEN=$apiToken
TZ=Europe/Lisbon
"@ | Out-File -FilePath ".env" -Encoding utf8

    Write-Host "Ficheiro .env criado com sucesso." -ForegroundColor Green
}

# 3. Ler API_TOKEN do .env
$tokenLine = Get-Content ".env" | Where-Object { $_ -match "^API_TOKEN=" } | Select-Object -First 1
$apiTokenVal = if ($tokenLine) { $tokenLine.Split("=", 2)[1].Trim() } else { "" }

# 4. Iniciar containers
Write-Host "A iniciar TeslaMate, PostgreSQL, Grafana, MQTT e TeslaMateAPI..." -ForegroundColor Cyan
docker compose up -d

# 5. Descobrir IP local da rede Wi-Fi/Ethernet
$lanIp = (Get-NetIPAddress -AddressFamily IPv4 |
    Where-Object { $_.InterfaceAlias -notmatch "Loopback|vEthernet|WSL|Docker" -and $_.IPAddress -notlike "169.254.*" } |
    Select-Object -First 1 -ExpandProperty IPAddress)
if (-not $lanIp) { $lanIp = "localhost" }

Write-Host ""
Write-Host "=== Servidor Pronto! ===" -ForegroundColor Green
Write-Host "TeslaMate Web UI:  http://localhost:4000  (Inicia sessao Tesla aqui primeiro)" -ForegroundColor White
Write-Host "Grafana Dashboards: http://localhost:3000 (user: admin / pass: admin)" -ForegroundColor White
Write-Host ""
Write-Host "Dados para colocar na app TM3voltmate (aba Config -> Servidor TeslaMateAPI):" -ForegroundColor Cyan
Write-Host "  URL Base:  http://${lanIp}:8080" -ForegroundColor Yellow
Write-Host "  API Token: $apiTokenVal" -ForegroundColor Yellow
Write-Host "  Car ID:    1" -ForegroundColor Yellow
Write-Host ""
Write-Host "Nota Windows 11: Se o telemovel nao aceder via Wi-Fi, abre a porta TCP 8080 na Firewall do Windows ou usa Tailscale." -ForegroundColor DarkGray
