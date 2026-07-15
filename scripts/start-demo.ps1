[CmdletBinding()]
param([switch]$SkipInstall)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
$envFile = Join-Path $projectRoot ".env"
if (-not (Test-Path -LiteralPath $envFile)) {
    Copy-Item -LiteralPath (Join-Path $projectRoot ".env.example") -Destination $envFile
    Write-Warning "Created .env from .env.example. Run scripts/bootstrap-db.ps1 if necessary."
}

foreach ($line in Get-Content -LiteralPath $envFile -Encoding UTF8) {
    if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
    $name, $value = $line -split '=', 2
    [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
}

& docker info *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Docker Engine is not running. Start Docker Desktop and run this script again."
}
& docker compose -f (Join-Path $projectRoot "infra\compose.middleware.yml") up -d --wait --wait-timeout 120
if ($LASTEXITCODE -ne 0) { throw "Middleware startup failed." }

$pnpm = (Get-Command pnpm.cmd -ErrorAction Stop).Source
$rootModules = Join-Path $projectRoot "node_modules"
$frontendModules = Join-Path $projectRoot "frontend\node_modules"
if (-not $SkipInstall -and (
    -not (Test-Path -LiteralPath $rootModules) -or
    -not (Test-Path -LiteralPath $frontendModules)
)) {
    & $pnpm --dir $projectRoot install --frozen-lockfile
    if ($LASTEXITCODE -ne 0) { throw "Workspace dependency installation failed." }
}

Write-Host "Starting backend and frontend. Keep this terminal open; press Ctrl+C to stop them." -ForegroundColor Cyan
Write-Host "Application URL: http://127.0.0.1:5173"
& $pnpm --dir $projectRoot dev
