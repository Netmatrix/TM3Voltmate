# TM3voltmate / TeslaMate Server (Windows 11 + Docker Desktop)

Esta pasta contém o servidor completo **TeslaMate + PostgreSQL + Grafana + MQTT + TeslaMateAPI** pronto a correr num PC com **Windows 11** (ou Linux/VPS/Raspberry Pi) e já compatível com a app Android **TM3voltmate**.

## Requisitos no Windows 11
1. Instalar o **Docker Desktop para Windows** (com o backend **WSL 2** ativado — opção predefinida).
2. Abrir o Docker Desktop e aguardar que fique em estado *Running*.

## Arranque Rápido (Windows 11)
1. Abre o **PowerShell** dentro desta pasta `server/`.
2. Executa:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\start-windows.ps1
   ```
   O script gera automaticamente o `.env` com chaves seguras, lança os 5 containers com volumes Docker nativos (evitando problemas de permissões NTFS no Windows) e mostra o **URL Base** e o **API Token** para colares na app **TM3voltmate**.

## Configuração Inicial
1. Abre `http://localhost:4000` no browser do PC e inicia sessão na tua conta Tesla no TeslaMate.
2. Abre a app **TM3voltmate** → aba **Config** → **Servidor TeslaMateAPI** e preenche:
   - **URL Base:** `http://<IP-DO-TEU-PC>:8080`
   - **API Token:** o token mostrado pelo script (ou no ficheiro `.env`)
   - **Car ID:** `1`
3. Carrega em **Guardar & Sincronizar Agora**.

## Acesso na Rede Wi-Fi & Fora de Casa
- **Mesma rede Wi-Fi:** Se a Firewall do Windows bloquear a porta `8080`, executa no PowerShell (como Administrador):
  ```powershell
  New-NetFirewallRule -DisplayName "TeslaMateAPI 8080" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow
  ```
- **Fora de casa (Recomendado e Seguro):** Instala **Tailscale** no PC Windows 11 e no telemóvel Android, ou usa **Cloudflare Tunnel** para obter HTTPS sem abrir portas no router.
- **Manter a gravar 24/7:** Nas definições de energia do Windows 11, evita suspender o PC automaticamente para que o TeslaMate continue a registar viagens e carregamentos em contínuo.
