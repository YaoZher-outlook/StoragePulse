[CmdletBinding()]
param(
    [switch]$SkipInstall,
    [switch]$NoBrowser,
    [int]$StartupTimeoutSeconds = 180
)

$launcher = Join-Path $PSScriptRoot "launch-demo.ps1"
& $launcher -SkipInstall:$SkipInstall -NoBrowser:$NoBrowser -StartupTimeoutSeconds $StartupTimeoutSeconds
if (-not $?) { exit 1 }
exit 0
