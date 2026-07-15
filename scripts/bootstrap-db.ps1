[CmdletBinding()]
param(
    [string]$HostName = "127.0.0.1",
    [int]$Port = 43306,
    [string]$RootUser = "root",
    [string]$AppPassword = "StoragePulse@2026"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
$templatePath = Join-Path $projectRoot "infra\mysql\bootstrap.sql"
$mysql = (Get-Command mysql.exe -ErrorAction Stop).Source

function Convert-SecureToPlain([Security.SecureString]$SecureValue) {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($SecureValue)
    try { [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
}

function Set-DotEnvValues {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path,
        [Parameter(Mandatory = $true)]
        [System.Collections.IDictionary]$Values
    )

    $sourceLines = if (Test-Path -LiteralPath $Path) {
        @(Get-Content -LiteralPath $Path -Encoding UTF8)
    } else {
        @()
    }
    $outputLines = New-Object System.Collections.Generic.List[string]
    $writtenKeys = @{}

    foreach ($line in $sourceLines) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=') {
            $key = $Matches[1]
            if ($Values.Contains($key)) {
                if (-not $writtenKeys.ContainsKey($key)) {
                    $outputLines.Add(("{0}={1}" -f $key, $Values[$key]))
                    $writtenKeys[$key] = $true
                }
                continue
            }
        }
        $outputLines.Add($line)
    }

    foreach ($key in $Values.Keys) {
        if (-not $writtenKeys.ContainsKey($key)) {
            $outputLines.Add(("{0}={1}" -f $key, $Values[$key]))
        }
    }

    $utf8WithoutBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllLines($Path, $outputLines, $utf8WithoutBom)
}

$hasControlCharacter = @($AppPassword.ToCharArray() | Where-Object { [char]::IsControl($_) }).Count -gt 0
if ($AppPassword.Contains("'") -or $AppPassword.Contains("\") -or $hasControlCharacter) {
    throw "AppPassword cannot contain single quotes, backslashes, or control characters when used by this bootstrap script."
}

$rootPassword = Convert-SecureToPlain (Read-Host "MySQL root password" -AsSecureString)
$sql = (Get-Content -LiteralPath $templatePath -Raw -Encoding UTF8).Replace("__APP_PASSWORD__", $AppPassword)

$oldPassword = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $rootPassword
    $sql | & $mysql --protocol=TCP --host=$HostName --port=$Port --user=$RootUser
    if ($LASTEXITCODE -ne 0) { throw "MySQL bootstrap failed with exit code $LASTEXITCODE." }
}
finally {
    if ($null -eq $oldPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue }
    else { $env:MYSQL_PWD = $oldPassword }
    $rootPassword = $null
}

$envFile = Join-Path $projectRoot ".env"
if (-not (Test-Path -LiteralPath $envFile)) {
    Copy-Item -LiteralPath (Join-Path $projectRoot ".env.example") -Destination $envFile
}

Set-DotEnvValues -Path $envFile -Values ([ordered]@{
    DB_HOST = $HostName
    DB_PORT = [string]$Port
    DB_NAME = "storage_pulse"
    DB_USERNAME = "storage_pulse"
    DB_PASSWORD = $AppPassword
})

Write-Host "StoragePulse database, application user, and .env database settings are ready on $HostName`:$Port." -ForegroundColor Green
