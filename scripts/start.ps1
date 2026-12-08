param([switch]$Production)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $projectRoot
try {
    $configArgs = @('scripts/configure.py')
    if ($Production) { $configArgs += '--production' }
    & python @configArgs
    if ($LASTEXITCODE -ne 0) { throw 'Configuration failed.' }
    & docker compose up -d --build --wait --wait-timeout 240
    if ($LASTEXITCODE -ne 0) { throw 'Startup failed. Inspect docker compose logs.' }
    $portLine = Get-Content -LiteralPath '.env' | Where-Object { $_ -match '^APP_PORT=' }
    $port = if ($portLine) { ($portLine -split '=', 2)[1] } else { '3000' }
    $address = "http://localhost:$port"
    Write-Host "AegisGate is ready at $address"
    Start-Process $address
} finally {
    Pop-Location
}
