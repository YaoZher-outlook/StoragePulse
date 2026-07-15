[CmdletBinding(SupportsShouldProcess, ConfirmImpact = "High")]
param([switch]$Force)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path $PSScriptRoot -Parent
$envFile = Join-Path $projectRoot ".env"
if (-not (Test-Path -LiteralPath $envFile)) { throw ".env does not exist." }

foreach ($line in Get-Content -LiteralPath $envFile -Encoding UTF8) {
    if ($line -match '^\s*#' -or $line -notmatch '=') { continue }
    $name, $value = $line -split '=', 2
    [Environment]::SetEnvironmentVariable($name.Trim(), $value.Trim(), 'Process')
}
if ($env:DB_NAME -ne "storage_pulse") { throw "Refusing to reset database '$env:DB_NAME'." }

if ($Force) { $ConfirmPreference = "None" }
if (-not $PSCmdlet.ShouldProcess("storage_pulse demo data", "Reset")) { return }
$mysql = (Get-Command mysql.exe -ErrorAction Stop).Source
$sql = @"
SET FOREIGN_KEY_CHECKS=0;
TRUNCATE TABLE processed_event;
TRUNCATE TABLE outbox_event;
TRUNCATE TABLE alert;
TRUNCATE TABLE task_event;
TRUNCATE TABLE dispatch_task;
UPDATE inventory SET reserved_quantity=0;
UPDATE agv SET
  status='IDLE',
  grid_x=1,
  grid_y=CASE code
    WHEN 'AGV-01' THEN 2 WHEN 'AGV-02' THEN 4 WHEN 'AGV-03' THEN 6
    WHEN 'AGV-04' THEN 8 WHEN 'AGV-05' THEN 10 ELSE grid_y END,
  version=version+1,
  updated_at=CURRENT_TIMESTAMP
WHERE enabled=1;
SET FOREIGN_KEY_CHECKS=1;
"@

$oldPassword = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = $env:DB_PASSWORD
    $sql | & $mysql --protocol=TCP --host=$env:DB_HOST --port=$env:DB_PORT --user=$env:DB_USERNAME $env:DB_NAME
    if ($LASTEXITCODE -ne 0) { throw "MySQL reset failed." }
} finally {
    if ($null -eq $oldPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue }
    else { $env:MYSQL_PWD = $oldPassword }
}

$redisResult = & docker exec storagepulse-redis redis-cli FLUSHDB
if ($LASTEXITCODE -ne 0 -or $redisResult -notcontains "OK") {
    throw "Redis reset failed. Ensure storagepulse-redis is running and healthy."
}
Write-Host "StoragePulse demo state has been reset." -ForegroundColor Green
