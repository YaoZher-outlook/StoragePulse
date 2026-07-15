[CmdletBinding()]
param()

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent

$environment = [Environment]::GetEnvironmentVariables("Process")
$pathKeys = @($environment.Keys | Where-Object { [string]$_ -ieq "PATH" })
if ($pathKeys.Count -gt 1) {
    $pathValue = [string]$environment[$pathKeys[0]]
    foreach ($pathKey in $pathKeys) {
        [Environment]::SetEnvironmentVariable([string]$pathKey, $null, "Process")
    }
    [Environment]::SetEnvironmentVariable("Path", $pathValue, "Process")
}

$pnpm = (Get-Command pnpm.cmd -ErrorAction Stop).Source
$mavenCommand = Get-Command mvn.cmd -ErrorAction SilentlyContinue
if ($null -eq $mavenCommand) {
    $mavenCommand = Get-Command mvn.exe -ErrorAction Stop
}
$maven = $mavenCommand.Source
$pomPath = Join-Path $projectRoot "backend\pom.xml"
$backend = $null
$frontend = $null

function Stop-ChildProcessTree([System.Diagnostics.Process]$Process) {
    if ($null -eq $Process -or $Process.HasExited) { return }
    & taskkill.exe /PID $Process.Id /T /F *> $null
}

try {
    $backend = Start-Process -FilePath $maven `
        -ArgumentList @("-f", "`"$pomPath`"", "spring-boot:run") `
        -WorkingDirectory $projectRoot -NoNewWindow -PassThru
    $frontend = Start-Process -FilePath $pnpm `
        -ArgumentList @("--filter", "storage-pulse-frontend", "dev", "--host", "127.0.0.1", "--strictPort") `
        -WorkingDirectory $projectRoot -NoNewWindow -PassThru

    while (-not $backend.HasExited -and -not $frontend.HasExited) {
        Start-Sleep -Milliseconds 500
        $backend.Refresh()
        $frontend.Refresh()
    }

    if ($backend.HasExited -and $backend.ExitCode -ne 0) {
        throw "Backend exited with code $($backend.ExitCode)."
    }
    if ($frontend.HasExited -and $frontend.ExitCode -ne 0) {
        throw "Frontend exited with code $($frontend.ExitCode)."
    }
}
finally {
    Stop-ChildProcessTree $frontend
    Stop-ChildProcessTree $backend
}
