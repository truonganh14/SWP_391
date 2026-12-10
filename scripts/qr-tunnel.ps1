# Mo Cloudflare Tunnel cho customer-fe (cong 5173) de quet QR ban bang dien thoai.
# - Tu ghi link tunnel vao admin-fe/.env.development.local (VITE_CUSTOMER_BASE_URL) => QR chua link nay.
# - Bam Ctrl+C de tat: link QR tu tra ve http://localhost:5173.
# Chi can 1 tunnel: customer-fe tu chuyen /api va /socket.io sang backend (server.proxy trong vite.config.ts).
#
# Chay tu thu muc goc repo (backend, admin-fe, customer-fe dang chay san):
#   powershell -ExecutionPolicy Bypass -File scripts\qr-tunnel.ps1

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root "admin-fe\.env.development.local"
$localUrl = "http://localhost:5173"

$cloudflared = (Get-Command cloudflared -ErrorAction SilentlyContinue).Source
if (-not $cloudflared) { $cloudflared = "C:\Program Files (x86)\cloudflared\cloudflared.exe" }
if (-not (Test-Path $cloudflared)) { throw "Chua cai cloudflared. Chay: winget install --id Cloudflare.cloudflared" }

function Set-CustomerUrl([string]$url) {
    $lines = @()
    if (Test-Path $envFile) { $lines = @(Get-Content $envFile | Where-Object { $_ -notmatch '^VITE_CUSTOMER_BASE_URL=' }) }
    if (-not ($lines -match '^VITE_API_BASE_URL=')) { $lines = @("VITE_API_BASE_URL=http://localhost:3800") + $lines }
    $lines += "VITE_CUSTOMER_BASE_URL=$url"
    Set-Content -Path $envFile -Value $lines -Encoding ascii
}

$log = Join-Path $env:TEMP "dineaura-qr-tunnel.log"
Remove-Item $log -ErrorAction SilentlyContinue
$proc = Start-Process -FilePath $cloudflared -ArgumentList "tunnel", "--url", $localUrl `
    -RedirectStandardError $log -NoNewWindow -PassThru

try {
    $url = $null
    for ($i = 0; $i -lt 60 -and -not $url; $i++) {
        Start-Sleep -Seconds 1
        if ($proc.HasExited) { throw "cloudflared da dung. Xem log: $log" }
        if (Test-Path $log) {
            $m = Select-String -Path $log -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' | Select-Object -First 1
            if ($m) { $url = $m.Matches[0].Value }
        }
    }
    if (-not $url) { throw "Khong lay duoc link tunnel sau 60 giay. Xem log: $log" }

    Set-CustomerUrl $url
    Write-Host ""
    Write-Host "Link khach (QR): $url" -ForegroundColor Green
    Write-Host "Da ghi vao admin-fe/.env.development.local. Bam F5 trang admin roi mo lai hop QR."
    Write-Host "Giu cua so nay mo trong luc test. Bam Ctrl+C de tat tunnel."
    Wait-Process -Id $proc.Id
}
finally {
    if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -ErrorAction SilentlyContinue }
    Set-CustomerUrl $localUrl
    Write-Host "Da tat tunnel, QR tro lai $localUrl."
}
