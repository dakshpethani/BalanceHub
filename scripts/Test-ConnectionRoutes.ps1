# A healthy pre-MP-006 JVM can still return its catch-all 403 on both routes.
# Send no credentials or target email. Even an accidental public route cannot invite anyone.
param([switch]$IncludeVite)

$ErrorActionPreference = 'Stop'
$ports = @(8080)
if ($IncludeVite) { $ports += 5173 }
$failed = $false
foreach ($port in $ports) {
    foreach ($path in 'connections', 'connections/requests') {
        $options = @('--silent', '--show-error', '--max-time', '8', '--noproxy', '*',
            '--header', 'Origin: http://127.0.0.1:5173', '--header', 'X-BalanceHub: 1',
            '--header', 'Authorization: Bearer invalid-test-token', '--write-out', '\n%{http_code}')
        $method = 'GET'
        if ($path -eq 'connections/requests') {
            $method = 'POST'
            $options += @('--header', 'Content-Type: application/json', '--data', '{}')
        }
        $result = @(curl.exe @options "http://127.0.0.1:$port/api/v1/$path")
        if ($LASTEXITCODE -ne 0) { throw "Cannot reach port $port." }
        $status = $result[-1]
        $body = ($result | Select-Object -SkipLast 1) -join ''
        $valid = $status -eq '401' -and ($body | ConvertFrom-Json).code -eq 'UNAUTHENTICATED'
        Write-Output "Port $port $method /api/v1/$path HTTP $status"
        if (-not $valid) { $failed = $true }
    }
}
if ($failed) {
    throw 'Expected 401 UNAUTHENTICATED. Check the backend build and restart it after route changes. If only Vite fails, check BALANCEHUB_API_TARGET.'
}
