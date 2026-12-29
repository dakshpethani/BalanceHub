[CmdletBinding()]
param([switch]$SmtpInbox,[switch]$CheckOnly,[switch]$Background)

. "$PSScriptRoot\BalanceHub-Local.ps1"
# -SmtpInbox remains accepted for older commands. All local starts use Gmail.
if(!(Test-Path -LiteralPath $settingsPath -PathType Leaf)){throw 'Missing BalanceHub root .env'}
$provider='smtp'
if($localSettings.ContainsKey('BH_MAIL_PROVIDER')){$provider=$localSettings.BH_MAIL_PROVIDER}
if($localSettings.ContainsKey('BH_EMAIL_PROVIDER')){$provider=$localSettings.BH_EMAIL_PROVIDER}
if($provider -ceq 'gmail-api'){
    $mailKeys=@('BH_GMAIL_CLIENT_ID','BH_GMAIL_CLIENT_SECRET','BH_GMAIL_REFRESH_TOKEN','BH_GMAIL_FROM')
}elseif($provider -ceq 'smtp'){
    $mailKeys=@('BH_SMTP_HOST','BH_SMTP_USER','BH_SMTP_PASSWORD','BH_SMTP_FROM')
}else{throw 'Invalid BH_EMAIL_PROVIDER'}
foreach($key in (@('SPRING_DATASOURCE_PASSWORD','BALANCE_HUB_JWT_SECRET')+$mailKeys)){
    if([string]::IsNullOrWhiteSpace($localSettings[$key])){throw "Missing $key in root .env"}
}
if($provider -ceq 'gmail-api'){
    if($localSettings.BH_GMAIL_FROM -notmatch '^[^@\s,;<>]+@[^@\s,;<>]+$'){throw 'Invalid BH_GMAIL_FROM'}
}elseif($localSettings.BH_SMTP_HOST -cne 'smtp.gmail.com'){throw 'Invalid BH_SMTP_HOST'}
elseif($localSettings.BH_SMTP_USER -cne $localSettings.BH_SMTP_FROM -or $localSettings.BH_SMTP_FROM -notmatch '^[^@\s,;<>]+@[^@\s,;<>]+$'){
    throw 'Invalid BH_SMTP_USER or BH_SMTP_FROM'
}
if(!$CheckOnly -and [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains 8080){
    throw 'Port 8080 is already in use. No process stopped. Check the running API before starting another.'
}
$id=Confirm-BalanceTarget
$pending=@(Get-BalancePending $id)
$missing=@(Get-BalanceMissing $id)
if($missing){Write-Host ('Missing schema objects: '+($missing -join ', '))}
if($pending){
    Write-Host ('Pending Flyway migrations: '+($pending -join ', '))
    throw 'Start blocked. Run scripts\Update-Database.ps1 for rehearsal. Only after owner authorization use -Apply. Never repair history manually.'
}
if($missing){throw 'Schema drift despite completed history. Stop and investigate before starting.'}
$settings=@{
    SPRING_DATASOURCE_URL=$jdbc
    SPRING_DATASOURCE_USERNAME='balancehub_app'
    SPRING_DATASOURCE_PASSWORD=$localSettings.SPRING_DATASOURCE_PASSWORD
}
try{Invoke-BalanceJava '--check-runtime' $settings}
catch{throw 'Runtime check failed. Check SPRING_DATASOURCE_PASSWORD, connectivity and application grants.'}
$settings.BALANCE_HUB_JWT_SECRET=$localSettings.BALANCE_HUB_JWT_SECRET
try{ $size=[Convert]::FromBase64String($settings.BALANCE_HUB_JWT_SECRET).Length }
catch{ throw 'BALANCE_HUB_JWT_SECRET must be valid Base64.' }
if($size -lt 32){throw 'JWT secret must decode to at least 32 bytes.'}
$settings.SPRING_PROFILES_ACTIVE='dev,smtp-inbox'
$settings.BH_EMAIL_PROVIDER=$provider
foreach($key in $mailKeys){$settings[$key]=$localSettings[$key]}
if($CheckOnly){Write-Host 'Preflight passed. No server started.';return}
$probe=[Net.Sockets.TcpClient]::new()
try{
    try{ $probe.Connect('127.0.0.1',8080) }
    catch [Net.Sockets.SocketException]{
        if($_.Exception.SocketErrorCode -ne [Net.Sockets.SocketError]::ConnectionRefused){throw}
    }
    $occupied=$probe.Connected
}finally{$probe.Dispose()}
if($occupied -or [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains 8080){
    throw 'Port 8080 is already in use. No process stopped.'
}
$stamp=[DateTime]::UtcNow.ToString('yyyyMMddHHmmssfff')
$runJar=Join-Path $root "backend\target\balancehub-dev-$stamp.jar"
[IO.File]::Copy($jar,$runJar)
$log=Join-Path $root "backend\target\api-$stamp.log"
$settings.LOGGING_FILE_NAME=$log
$settings.PORT='8080'
$server=Invoke-BalanceJava '' $settings $runJar -Background
Write-Host "BalanceHub PID $($server.Id), profiles $($settings.SPRING_PROFILES_ACTIVE), log $log"
$health=$null
for($i=0;$i -lt 90;$i++){
    if($server.HasExited){throw 'Backend exited. Inspect the local API log.'}
    try{
        $health=Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 2
        if($health.status -eq 'UP'){break}
    }catch{}
    Start-Sleep -Seconds 1
}
if($health.status -ne 'UP'){throw 'Health check timed out. Check the reported PID and log.'}
$mode=Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8080/api/v1/auth/recovery/mode' -Headers @{Origin='http://127.0.0.1:5173';'X-BalanceHub'='1'} -TimeoutSec 5
if($mode.mode -ne 'email'){throw 'Unexpected delivery mode. Check the API profile and port.'}
Write-Host "BalanceHub UP at http://127.0.0.1:8080. Provider $provider configured, mode email."
if(!$Background){
    try{$server.WaitForExit()}finally{if(!$server.HasExited){$server.Kill()}}
}
