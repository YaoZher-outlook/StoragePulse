$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
& docker compose -f (Join-Path $projectRoot "infra\compose.middleware.yml") stop
if ($LASTEXITCODE -ne 0) { throw "Middleware shutdown failed." }
Write-Host "Middleware has been stopped. Use Ctrl+C in the start-demo terminal to stop the applications." -ForegroundColor Green
