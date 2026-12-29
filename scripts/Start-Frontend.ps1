[CmdletBinding()]
param([switch]$CheckOnly)
$ErrorActionPreference='Stop'
$origin='http://127.0.0.1:5173'
$target='http://127.0.0.1:8080'
function Confirm-BalanceEmailMode([string]$Base) {
    $mode=Invoke-RestMethod -Method Post -Uri "$Base/api/v1/auth/recovery/mode" -TimeoutSec 5 -Headers @{Origin=$origin;'X-BalanceHub'='1'}
    if($mode.mode -cne 'email'){throw "Expected email mode on $Base. Check the backend and proxy."}
    Write-Host "$Base reports email mode."
}
Confirm-BalanceEmailMode $target
if($CheckOnly){Confirm-BalanceEmailMode $origin;return}
$oldTarget=$env:BALANCEHUB_API_TARGET
Push-Location "$PSScriptRoot\..\frontend"
try {
    $env:BALANCEHUB_API_TARGET=$target
    npm.cmd run dev -- --host 127.0.0.1 --port 5173 --strictPort
    if($LASTEXITCODE){throw 'Vite failed. Check dependencies and port 5173.'}
} finally {
    Pop-Location
    $env:BALANCEHUB_API_TARGET=$oldTarget
}
