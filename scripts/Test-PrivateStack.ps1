# Disposable stack only. Start with a unique name, generated credentials and a RAM database.
[CmdletBinding()]
param([int]$Port=5196,[switch]$Build,[switch]$Interactive,[switch]$GmailStartup)
$ErrorActionPreference='Stop'
Push-Location (Split-Path $PSScriptRoot -Parent)
$project='bhcheck'+[Guid]::NewGuid().ToString('N').Substring(0,12)
$base=@('compose','--env-file','.env.example','-p',$project,'-f','compose.sandbox.yml')
if($GmailStartup){$base+=@('-f','compose.gmail-check.yml')}
$names=@('BH_TEST_ADMIN','BH_TEST_MIGRATION','BH_TEST_APP','BH_TEST_JWT','BH_TEST_PORT')
$old=@{}
foreach($key in $names){$old[$key]=[Environment]::GetEnvironmentVariable($key)}
$started=$false
function Invoke-SandboxCompose {
    & docker @base @args
    if($LASTEXITCODE){throw 'Isolated Compose command failed'}
}
try {
    if($Port -lt 1024 -or $Port -gt 65535){throw 'Invalid port'}
    $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
    foreach($key in $names){
        $bytes=New-Object byte[] 32
        $rng.GetBytes($bytes)
        [Environment]::SetEnvironmentVariable($key,[Convert]::ToBase64String($bytes))
    }
    $rng.Dispose()
    $env:BH_TEST_PORT="$Port"
    Invoke-SandboxCompose config --quiet
    if($Build){Invoke-SandboxCompose build migrate frontend}
    $started=$true
    Invoke-SandboxCompose up -d --no-build --pull never frontend
    $origin="http://127.0.0.1:$Port"
    $ready=$false
    for($i=0;$i -lt 40;$i++){
        try{if((Invoke-WebRequest -UseBasicParsing "$origin/healthz" -TimeoutSec 2).Content -match 'ok'){$ready=$true;break}}catch{}
        Start-Sleep 1
    }
    if(!$ready){throw 'Web health failed'}
    foreach($service in 'db','api','frontend'){
        $id=Invoke-SandboxCompose ps -q $service
        for($i=0;$i -lt 50;$i++){
            $state=docker inspect --format '{{.State.Health.Status}}' $id
            if($state -ne 'starting'){break}
            Start-Sleep 1
        }
        "$service health $state"
        if($state -ne 'healthy'){throw 'Container health failed'}
        if($service -ne 'frontend' -and (docker port $id)){throw 'Private service exposed'}
        if($service -ne 'db'){
            if((docker inspect --format '{{.HostConfig.ReadonlyRootfs}}' $id) -ne 'true'){throw 'Writable application root'}
            if((docker exec $id id -u) -notmatch '^[1-9][0-9]*$'){throw 'Unexpected container user'}
        }
    }
    $network=docker network inspect --format '{{.Internal}}' "$($project)_database"
    $frontId=Invoke-SandboxCompose ps -q frontend
    if($network -ne 'true' -or (docker inspect --format '{{len .NetworkSettings.Networks}}' $frontId) -ne '1'){throw 'Network mismatch'}
    docker exec $frontId getent hosts db *> $null
    if(!$LASTEXITCODE){throw 'Frontend unexpectedly resolves database'}
    $apiId=Invoke-SandboxCompose ps -q api
    docker exec $apiId sh -c 'test -z "$SPRING_FLYWAY_PASSWORD" && test -z "$POSTGRES_PASSWORD"'
    if($LASTEXITCODE){throw 'Unexpected API credentials'}
    $role=Invoke-SandboxCompose exec -T db psql -XAtw -U balancehub_admin -d balancehub -c "select distinct usename from pg_stat_activity where application_name='PostgreSQL JDBC Driver'"
    if($role -ne 'balancehub_app'){throw 'Unexpected API database user'}
    $version=Invoke-SandboxCompose exec -T db psql -XAtw -U balancehub_admin -d balancehub -c "select version from flyway_schema_history where success order by installed_rank desc limit 1"
    if($version -ne '15'){throw 'Unexpected schema version'}
    "Private PostgreSQL, application role and Flyway V$version verified"
    if((Invoke-WebRequest -UseBasicParsing "$origin/budget").Content -notmatch 'Collaborative Expense Management System'){throw 'SPA fallback failed'}
    $api="$origin/api/v1"
    try {
        $null=Invoke-WebRequest -UseBasicParsing "$api/planning"
        throw 'Anonymous planning request accepted'
    } catch {
        if([int]$_.Exception.Response.StatusCode -ne 401){throw 'Expected anonymous planning denial'}
    }
    'Anonymous denial and read-only non-root containers verified'
    $headers=@{Origin=$origin;'X-BalanceHub'='1'}
    $mode=Invoke-RestMethod -Method Post -Uri "$api/auth/recovery/mode" -Headers $headers
    if($GmailStartup){
        if($mode.mode -ne 'email'){throw 'Expected production email mode'}
        'Gmail API production startup verified with synthetic settings. No send requested.'
        return
    }
    if($mode.mode -ne 'test'){throw 'Expected the isolated test inbox'}
    'Sandbox recovery mode OK'
    $body=@{email='sandbox@example.test';password=('A9!'+[Guid]::NewGuid().ToString('N'))}
    $signup=$body.Clone()
    $signup.displayName='Sandbox'
    $null=Invoke-RestMethod -Method Post -Uri "$api/auth/register" -Headers $headers -ContentType application/json -Body ($signup|ConvertTo-Json)
    $session=Invoke-RestMethod -Method Post -Uri "$api/auth/login" -Headers $headers -ContentType application/json -Body ($body|ConvertTo-Json) -SessionVariable cookies
    $headers.Authorization="Bearer $($session.accessToken)"
    if (!$session.user.verificationRequired) { throw 'Sandbox verification policy missing' }
    try {
        $null=Invoke-WebRequest -UseBasicParsing "$api/planning" -Headers $headers
        throw 'Unverified planning request accepted'
    } catch {
        if([int]$_.Exception.Response.StatusCode -ne 403){throw 'Expected unverified planning denial'}
    }
    $null=Invoke-RestMethod -Method Post -Uri "$api/users/me/verification" -Headers $headers
    $code=docker exec $apiId cat /tmp/balancehub-inbox/verify-sandbox@example.test
    if ($LASTEXITCODE -or $code.Length -ne 43) { throw 'Sandbox verification delivery failed' }
    $null=Invoke-RestMethod -Method Post -Uri "$api/users/me/verification/confirm" -Headers $headers -ContentType application/json -Body (@{code=$code}|ConvertTo-Json)
    $code=$null
    'Sandbox verification gate OK'
    foreach($route in 'planning','dashboard','wallet/transactions','notifications/unread-count'){
        $null=Invoke-RestMethod -Uri "$api/$route" -Headers $headers
        "$route OK"
    }
    $headers.Remove('Authorization')
    $null=Invoke-RestMethod -Method Post -Uri "$api/auth/refresh" -Headers $headers -WebSession $cookies
    'Proxied refresh OK'
    $null=Invoke-RestMethod -Method Post -Uri "$api/auth/recovery/request" -Headers $headers -ContentType application/json -Body (@{email=$body.email}|ConvertTo-Json)
    docker exec $apiId test -s /tmp/balancehub-inbox/reset-sandbox@example.test
    if ($LASTEXITCODE) { throw 'Missing sandbox recovery delivery' }
    'Sandbox delivery OK'
    if($Interactive){Read-Host "Sandbox ready at $origin. Use synthetic data only. Press Enter to stop this disposable stack" | Out-Null}
} finally {
    if($started){& docker @base down --timeout 8; if($LASTEXITCODE){Write-Warning "Check sandbox $project cleanup"}}
    foreach($key in $names){[Environment]::SetEnvironmentVariable($key,$old[$key])}
    Pop-Location
}
