$ErrorActionPreference = "Continue"
$projectRoot = Split-Path $PSScriptRoot -Parent
$script:failureCount = 0

function Import-DotEnv([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path)) { return }
    foreach ($line in Get-Content -LiteralPath $Path -Encoding UTF8) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $name, $value = $line -split '=', 2
        [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
    }
}

function Report([string]$Name, [bool]$Ok, [string]$Detail) {
    $color = if ($Ok) { "Green" } else { "Red" }
    $mark = if ($Ok) { "PASS" } else { "FAIL" }
    Write-Host ("[{0}] {1} - {2}" -f $mark, $Name, $Detail) -ForegroundColor $color
    if (-not $Ok) { $script:failureCount += 1 }
}

Import-DotEnv (Join-Path $projectRoot ".env")
$dbHost = if ($env:DB_HOST) { $env:DB_HOST } else { "127.0.0.1" }
$dbPort = if ($env:DB_PORT) { [int]$env:DB_PORT } else { 43306 }
$checks = @(
    @{ Name = "MySQL"; Host = $dbHost; Port = $dbPort },
    @{ Name = "Redis"; Host = "127.0.0.1"; Port = 6379 },
    @{ Name = "Kafka"; Host = "127.0.0.1"; Port = 9092 },
    @{ Name = "Backend"; Host = "127.0.0.1"; Port = 8080 },
    @{ Name = "Frontend"; Host = "127.0.0.1"; Port = 5173 }
)

foreach ($check in $checks) {
    $ok = Test-NetConnection -ComputerName $check.Host -Port $check.Port -InformationLevel Quiet -WarningAction SilentlyContinue
    Report $check.Name $ok "$($check.Host):$($check.Port)"
}

try {
    $health = Invoke-RestMethod -Uri "http://127.0.0.1:8080/actuator/health" -TimeoutSec 4
    Report "Backend health" ($health.status -eq "UP") $health.status
} catch { Report "Backend health" $false $_.Exception.Message }

try {
    foreach ($container in @(
        @{ Name = "Redis container"; Container = "storagepulse-redis" },
        @{ Name = "Kafka container"; Container = "storagepulse-kafka" }
    )) {
        $healthOutput = & docker inspect --format "{{if .State.Health}}{{.State.Health.Status}}{{else}}no-healthcheck{{end}}" $container.Container 2>$null
        $inspectExitCode = $LASTEXITCODE
        $health = [string]($healthOutput | Select-Object -First 1)
        $health = $health.Trim()
        $detail = if ($inspectExitCode -eq 0) { $health } else { "container not found or Docker unavailable" }
        Report $container.Name ($inspectExitCode -eq 0 -and $health -eq "healthy") $detail
    }
} catch { Report "Docker middleware health" $false $_.Exception.Message }

try {
    $topics = & docker exec storagepulse-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
    $requiredTopics = @(
        "storage.task-events.v1", "storage.telemetry.v1",
        "storage.task-events.v1.DLT", "storage.telemetry.v1.DLT"
    )
    $missing = @($requiredTopics | Where-Object { $_ -notin $topics })
    Report "Kafka topics" ($missing.Count -eq 0) $(if ($missing.Count -eq 0) { "all required topics exist" } else { "missing: $($missing -join ', ')" })
} catch { Report "Kafka topics" $false $_.Exception.Message }

try {
    $loginBody = @{ username = "admin"; password = "StoragePulse@2026" } | ConvertTo-Json
    $login = Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:8080/api/auth/login" `
        -ContentType "application/json" -Body $loginBody -TimeoutSec 5
    $headers = @{ Authorization = "Bearer $($login.accessToken)" }
    $snapshot = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/dashboard/snapshot" -Headers $headers -TimeoutSec 5
    $seedOk = @($snapshot.agvs).Count -eq 5 -and @($snapshot.shelves).Count -eq 24 -and @($snapshot.skus).Count -eq 30
    Report "Demo seed" $seedOk "AGVs=$(@($snapshot.agvs).Count), shelves=$(@($snapshot.shelves).Count), SKUs=$(@($snapshot.skus).Count)"
} catch { Report "Demo seed" $false $_.Exception.Message }

if ($script:failureCount -gt 0) {
    Write-Host "$script:failureCount check(s) failed." -ForegroundColor Red
    exit 1
}
Write-Host "All StoragePulse demo checks passed." -ForegroundColor Green
