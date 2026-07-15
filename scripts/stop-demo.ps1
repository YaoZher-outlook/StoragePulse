[CmdletBinding()]
param([switch]$KeepMiddleware)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
$runtimeFile = Join-Path $projectRoot "logs\runtime.json"

function Stop-TrackedProcess {
    param(
        [int]$ProcessId,
        [string]$ExpectedStartedAt,
        [string]$Name
    )

    $process = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
    if ($null -eq $process) {
        Write-Host "$Name is not running."
        return
    }

    $expected = [DateTime]::Parse($ExpectedStartedAt).ToUniversalTime()
    $actual = $process.StartTime.ToUniversalTime()
    if ([Math]::Abs(($actual - $expected).TotalSeconds) -gt 5) {
        Write-Warning "Skipped PID $ProcessId because it no longer matches the tracked $Name process."
        return
    }

    & taskkill.exe /PID $ProcessId /T /F *> $null
    Write-Host "Stopped $Name (PID $ProcessId)." -ForegroundColor Green
}

if (Test-Path -LiteralPath $runtimeFile) {
    $runtime = Get-Content -LiteralPath $runtimeFile -Raw -Encoding UTF8 | ConvertFrom-Json
    Stop-TrackedProcess -ProcessId ([int]$runtime.frontendPid) `
        -ExpectedStartedAt ([string]$runtime.frontendStartedAt) -Name "frontend"
    Stop-TrackedProcess -ProcessId ([int]$runtime.backendPid) `
        -ExpectedStartedAt ([string]$runtime.backendStartedAt) -Name "backend"
    Remove-Item -LiteralPath $runtimeFile -Force
} else {
    Write-Host "No tracked StoragePulse application processes were found."
}

if (-not $KeepMiddleware) {
    & docker compose -f (Join-Path $projectRoot "infra\compose.middleware.yml") stop
    if ($LASTEXITCODE -ne 0) { throw "Middleware shutdown failed." }
    Write-Host "Redis and Kafka have been stopped." -ForegroundColor Green
}
