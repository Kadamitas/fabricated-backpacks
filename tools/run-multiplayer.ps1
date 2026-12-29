[CmdletBinding()]
param(
    [string]$RunId = [Guid]::NewGuid().ToString('D'),
    [ValidateSet('full', 'automation')][string]$Scenario = 'full',
    [string]$JavaHome,
    [switch]$PrepareOnly,
    [switch]$SkipPrepare,
    [ValidateRange(120, 3600)][int]$TimeoutSeconds = 900
)

$ErrorActionPreference = 'Stop'
$arguments = @('--scenario', $Scenario.ToLowerInvariant(), '--run-id', $RunId, '--timeout', $TimeoutSeconds)
if ($JavaHome) { $arguments += @('--java-home', $JavaHome) }
if ($PrepareOnly) { $arguments += '--prepare-only' }
if ($SkipPrepare) { $arguments += '--skip-prepare' }
& python (Join-Path $PSScriptRoot 'multiplayer.py') @arguments
if ($LASTEXITCODE -ne 0) { throw "Multiplayer verification exited with code $LASTEXITCODE." }
