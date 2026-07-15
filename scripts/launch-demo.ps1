[CmdletBinding()]
param(
    [switch]$SkipInstall,
    [switch]$NoBrowser,
    [int]$StartupTimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
$logsDirectory = Join-Path $projectRoot "logs"
$runtimeFile = Join-Path $logsDirectory "runtime.json"
$backendOutLog = Join-Path $logsDirectory "backend.out.log"
$backendErrLog = Join-Path $logsDirectory "backend.err.log"
$frontendOutLog = Join-Path $logsDirectory "frontend.out.log"
$frontendErrLog = Join-Path $logsDirectory "frontend.err.log"
$frontendUrl = "http://127.0.0.1:5173/"
$backendHealthUrl = "http://127.0.0.1:8080/actuator/health"
$backend = $null
$frontend = $null
$mutex = $null
$ownsMutex = $false
$global:LASTEXITCODE = 0

function Normalize-ProcessPathEnvironment {
    $environment = [Environment]::GetEnvironmentVariables("Process")
    $pathKeys = @($environment.Keys | Where-Object { [string]$_ -ieq "PATH" })
    if ($pathKeys.Count -le 1) { return }

    $pathValue = [string]$environment[$pathKeys[0]]
    foreach ($pathKey in $pathKeys) {
        [Environment]::SetEnvironmentVariable([string]$pathKey, $null, "Process")
    }
    [Environment]::SetEnvironmentVariable("Path", $pathValue, "Process")
}

function Import-DotEnv([string]$Path) {
    if (-not (Test-Path -LiteralPath $Path)) { return }
    foreach ($line in Get-Content -LiteralPath $Path -Encoding UTF8) {
        if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
        $name, $value = $line -split '=', 2
        [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), "Process")
    }
}

function Test-TcpPort {
    param(
        [string]$HostName,
        [int]$Port,
        [int]$TimeoutMilliseconds = 800
    )

    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $asyncResult = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $asyncResult.AsyncWaitHandle.WaitOne($TimeoutMilliseconds)) { return $false }
        $client.EndConnect($asyncResult)
        return $true
    }
    catch { return $false }
    finally { $client.Close() }
}

function Test-HttpReady([string]$Uri) {
    try {
        $response = Invoke-WebRequest -Uri $Uri -UseBasicParsing -TimeoutSec 2
        return $response.StatusCode -ge 200 -and $response.StatusCode -lt 400
    }
    catch { return $false }
}

function Wait-Until {
    param(
        [scriptblock]$Condition,
        [int]$TimeoutSeconds,
        [string]$Description
    )

    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    while ([DateTime]::UtcNow -lt $deadline) {
        if (& $Condition) { return }
        Start-Sleep -Seconds 1
    }
    throw "Timed out waiting for $Description after $TimeoutSeconds seconds."
}

function Test-MySqlApplicationLogin {
    param(
        [string]$MySql,
        [string]$HostName,
        [int]$Port,
        [string]$Database,
        [string]$Username,
        [string]$Password
    )

    $oldPassword = $env:MYSQL_PWD
    $oldErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        $env:MYSQL_PWD = $Password
        & $MySql --protocol=TCP --host=$HostName --port=$Port --user=$Username `
            --database=$Database --connect-timeout=3 --batch --skip-column-names `
            --execute="SELECT 1" 1>$null 2>$null
        $loginSucceeded = $LASTEXITCODE -eq 0
        return $loginSucceeded
    }
    finally {
        $ErrorActionPreference = $oldErrorActionPreference
        if ($null -eq $oldPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue }
        else { $env:MYSQL_PWD = $oldPassword }
    }
}

function Start-DockerDesktopIfNeeded {
    & docker info *> $null
    if ($LASTEXITCODE -eq 0) { return }

    $candidates = @(
        (Join-Path $env:ProgramFiles "Docker\Docker\Docker Desktop.exe"),
        "E:\Environment\Docker\DockerDesktop\Docker Desktop.exe"
    ) | Where-Object { $_ -and (Test-Path -LiteralPath $_) }

    if ($candidates.Count -eq 0) {
        throw "Docker Engine is not running and Docker Desktop could not be located."
    }

    Write-Host "Starting Docker Desktop..." -ForegroundColor Cyan
    Start-Process -FilePath $candidates[0] -WindowStyle Hidden | Out-Null
    Wait-Until -TimeoutSeconds $StartupTimeoutSeconds -Description "Docker Engine" -Condition {
        & docker info *> $null
        return $LASTEXITCODE -eq 0
    }
}

function Resolve-PnpmRunner {
    $pnpm = Get-Command pnpm.cmd -ErrorAction SilentlyContinue
    if ($null -ne $pnpm) {
        return @{ FilePath = $pnpm.Source; Prefix = @() }
    }

    $corepackCandidates = @(
        (Get-Command corepack.cmd -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source -ErrorAction SilentlyContinue),
        "E:\Environment\Node.js\corepack.cmd"
    ) | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -Unique

    if ($corepackCandidates.Count -eq 0) {
        throw "pnpm is unavailable. Install pnpm 11.7.0 or enable Corepack, then retry."
    }
    return @{ FilePath = $corepackCandidates[0]; Prefix = @("pnpm@11.7.0") }
}

function Show-LogTail([string]$Name, [string]$Path) {
    if (-not (Test-Path -LiteralPath $Path)) { return }
    $lines = @(Get-Content -LiteralPath $Path -Tail 60 -ErrorAction SilentlyContinue)
    if ($lines.Count -eq 0) { return }
    Write-Host ""
    Write-Host "--- $Name ($Path) ---" -ForegroundColor Yellow
    $lines | ForEach-Object { Write-Host $_ }
}

function Stop-ChildProcessTree([System.Diagnostics.Process]$Process) {
    if ($null -eq $Process) { return }
    try { $Process.Refresh() } catch { return }
    if ($Process.HasExited) { return }
    & taskkill.exe /PID $Process.Id /T /F *> $null
}

function Open-DemoBrowser {
    Start-Process -FilePath $frontendUrl | Out-Null
}

Normalize-ProcessPathEnvironment
New-Item -ItemType Directory -Force -Path $logsDirectory | Out-Null

try {
    $createdNew = $false
    $mutex = New-Object System.Threading.Mutex($true, "Local\StoragePulseDemoLauncher", [ref]$createdNew)
    $ownsMutex = $createdNew
    if (-not $createdNew) {
        Write-Host "Another StoragePulse launcher is already active. Waiting for the page..." -ForegroundColor Yellow
        Wait-Until -TimeoutSeconds 60 -Description "the existing StoragePulse instance" -Condition {
            (Test-HttpReady $backendHealthUrl) -and (Test-HttpReady $frontendUrl)
        }
        if (-not $NoBrowser) { Open-DemoBrowser }
        return
    }

    Write-Host "StoragePulse one-click startup" -ForegroundColor Cyan
    Write-Host "Project: $projectRoot"

    foreach ($commandName in @("java.exe", "node.exe", "docker.exe", "mysql.exe")) {
        if ($null -eq (Get-Command $commandName -ErrorAction SilentlyContinue)) {
            throw "Required command was not found: $commandName"
        }
    }
    if ($null -eq (Get-Command mvn.cmd -ErrorAction SilentlyContinue) -and
        $null -eq (Get-Command mvn.exe -ErrorAction SilentlyContinue)) {
        throw "Required command was not found: mvn"
    }

    $envFile = Join-Path $projectRoot ".env"
    if (-not (Test-Path -LiteralPath $envFile)) {
        Copy-Item -LiteralPath (Join-Path $projectRoot ".env.example") -Destination $envFile
        Write-Host "Created .env from .env.example."
    }
    Import-DotEnv $envFile

    $dbHost = if ($env:DB_HOST) { $env:DB_HOST } else { "127.0.0.1" }
    $dbPort = if ($env:DB_PORT) { [int]$env:DB_PORT } else { 43306 }
    $dbName = if ($env:DB_NAME) { $env:DB_NAME } else { "storage_pulse" }
    $dbUsername = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { "storage_pulse" }
    $dbPassword = if ($env:DB_PASSWORD) { $env:DB_PASSWORD } else { "StoragePulse@2026" }

    if (-not (Test-TcpPort -HostName $dbHost -Port $dbPort)) {
        $mysqlService = Get-Service -Name "MySQL84_1" -ErrorAction SilentlyContinue
        if ($null -ne $mysqlService -and $mysqlService.Status -ne "Running") {
            Write-Host "Starting MySQL84_1..." -ForegroundColor Cyan
            Start-Service -Name "MySQL84_1"
        }
        Wait-Until -TimeoutSeconds 30 -Description "MySQL at $dbHost`:$dbPort" -Condition {
            Test-TcpPort -HostName $dbHost -Port $dbPort
        }
    }

    $mysql = (Get-Command mysql.exe -ErrorAction Stop).Source
    if (-not (Test-MySqlApplicationLogin -MySql $mysql -HostName $dbHost -Port $dbPort `
        -Database $dbName -Username $dbUsername -Password $dbPassword)) {
        if ($dbUsername -ne "storage_pulse" -or $dbName -ne "storage_pulse") {
            throw "The configured MySQL account cannot log in. Check DB_* values in .env."
        }

        Write-Host ""
        Write-Host "The StoragePulse database account is not initialized." -ForegroundColor Yellow
        Write-Host "Enter the local MySQL root password at the secure prompt below."
        Write-Host "The root password is used only by mysql.exe and is not saved." -ForegroundColor DarkGray
        & (Join-Path $PSScriptRoot "bootstrap-db.ps1") -HostName $dbHost -Port $dbPort -AppPassword $dbPassword
        if ($LASTEXITCODE -ne 0) { throw "Database bootstrap failed." }

        Import-DotEnv $envFile
        $dbPassword = $env:DB_PASSWORD
        if (-not (Test-MySqlApplicationLogin -MySql $mysql -HostName $dbHost -Port $dbPort `
            -Database $dbName -Username $dbUsername -Password $dbPassword)) {
            throw "MySQL application login still fails after bootstrap."
        }
    }
    Write-Host "MySQL application login: OK" -ForegroundColor Green

    Start-DockerDesktopIfNeeded
    Write-Host "Starting Redis and Kafka..." -ForegroundColor Cyan
    & docker compose -f (Join-Path $projectRoot "infra\compose.middleware.yml") `
        up -d --wait --wait-timeout $StartupTimeoutSeconds
    if ($LASTEXITCODE -ne 0) { throw "Middleware startup failed." }
    Write-Host "Redis and Kafka: healthy" -ForegroundColor Green

    $frontendDirectory = Join-Path $projectRoot "frontend"
    $vite = Join-Path $frontendDirectory "node_modules\.bin\vite.cmd"
    if (-not $SkipInstall -and -not (Test-Path -LiteralPath $vite)) {
        Write-Host "Installing frontend dependencies..." -ForegroundColor Cyan
        $pnpmRunner = Resolve-PnpmRunner
        $installArguments = @($pnpmRunner.Prefix) + @("--dir", $projectRoot, "install", "--frozen-lockfile")
        & $pnpmRunner.FilePath @installArguments
        if ($LASTEXITCODE -ne 0) { throw "Workspace dependency installation failed." }
    }
    if (-not (Test-Path -LiteralPath $vite)) {
        throw "Vite is missing. Run pnpm install --frozen-lockfile and retry."
    }

    $backendPortOpen = Test-TcpPort -HostName "127.0.0.1" -Port 8080
    $frontendPortOpen = Test-TcpPort -HostName "127.0.0.1" -Port 5173
    $backendAlreadyReady = Test-HttpReady $backendHealthUrl
    $frontendAlreadyReady = Test-HttpReady $frontendUrl

    if ($backendAlreadyReady -and $frontendAlreadyReady) {
        Write-Host "StoragePulse is already running." -ForegroundColor Green
        if (-not $NoBrowser) { Open-DemoBrowser }
        return
    }
    if ($backendPortOpen -or $frontendPortOpen) {
        throw "Port 8080 or 5173 is already occupied by an incomplete or unknown process. Stop it before retrying."
    }

    foreach ($logPath in @($backendOutLog, $backendErrLog, $frontendOutLog, $frontendErrLog)) {
        if (Test-Path -LiteralPath $logPath) { Clear-Content -LiteralPath $logPath }
    }

    $mavenCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($null -eq $mavenCommand) { $mavenCommand = Get-Command mvn.exe -ErrorAction Stop }
    $maven = $mavenCommand.Source
    $pomPath = Join-Path $projectRoot "backend\pom.xml"
    Write-Host "Starting backend and frontend..." -ForegroundColor Cyan
    $backend = Start-Process -FilePath $maven `
        -ArgumentList @("-f", "`"$pomPath`"", "spring-boot:run") `
        -WorkingDirectory $projectRoot -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $backendOutLog -RedirectStandardError $backendErrLog
    $frontend = Start-Process -FilePath $vite `
        -ArgumentList @("--configLoader", "runner", "--host", "127.0.0.1", "--strictPort") `
        -WorkingDirectory $frontendDirectory -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $frontendOutLog -RedirectStandardError $frontendErrLog

    [ordered]@{
        projectRoot = $projectRoot
        backendPid = $backend.Id
        backendStartedAt = $backend.StartTime.ToUniversalTime().ToString("o")
        frontendPid = $frontend.Id
        frontendStartedAt = $frontend.StartTime.ToUniversalTime().ToString("o")
    } | ConvertTo-Json | Set-Content -LiteralPath $runtimeFile -Encoding UTF8

    $deadline = [DateTime]::UtcNow.AddSeconds($StartupTimeoutSeconds)
    while ([DateTime]::UtcNow -lt $deadline) {
        $backend.Refresh()
        $frontend.Refresh()
        if ($backend.HasExited) { throw "Backend exited with code $($backend.ExitCode)." }
        if ($frontend.HasExited) { throw "Frontend exited with code $($frontend.ExitCode)." }
        if ((Test-HttpReady $backendHealthUrl) -and (Test-HttpReady $frontendUrl)) { break }
        Start-Sleep -Seconds 1
    }
    if (-not (Test-HttpReady $backendHealthUrl)) { throw "Backend health check timed out." }
    if (-not (Test-HttpReady $frontendUrl)) { throw "Frontend health check timed out." }

    Write-Host ""
    Write-Host "StoragePulse is ready: $frontendUrl" -ForegroundColor Green
    Write-Host "Logs: $logsDirectory"
    Write-Host "Keep this window open. Press Ctrl+C to stop the applications." -ForegroundColor DarkGray
    if (-not $NoBrowser) { Open-DemoBrowser }

    while ($true) {
        Start-Sleep -Seconds 1
        $backend.Refresh()
        $frontend.Refresh()
        if ($backend.HasExited) { throw "Backend exited with code $($backend.ExitCode)." }
        if ($frontend.HasExited) { throw "Frontend exited with code $($frontend.ExitCode)." }
    }
}
catch {
    Write-Host ""
    Write-Host "StoragePulse startup failed: $($_.Exception.Message)" -ForegroundColor Red
    Show-LogTail "backend stderr" $backendErrLog
    Show-LogTail "backend stdout" $backendOutLog
    Show-LogTail "frontend stderr" $frontendErrLog
    Show-LogTail "frontend stdout" $frontendOutLog
    $global:LASTEXITCODE = 1
}
finally {
    if ($null -ne $backend -or $null -ne $frontend) {
        Write-Host "Stopping StoragePulse application processes..." -ForegroundColor DarkGray
    }
    Stop-ChildProcessTree $frontend
    Stop-ChildProcessTree $backend
    if ($ownsMutex -and (Test-Path -LiteralPath $runtimeFile)) {
        Remove-Item -LiteralPath $runtimeFile -Force
    }
    if ($ownsMutex -and $null -ne $mutex) {
        try { $mutex.ReleaseMutex() } catch {}
    }
    if ($null -ne $mutex) { $mutex.Dispose() }
}

if ($global:LASTEXITCODE -eq 1) { exit 1 }
