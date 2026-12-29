# Shared Windows local-only helpers. Never evaluate the contents of .env.
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$jdbc='jdbc:postgresql://127.0.0.1:5435/balancehub'
$jar=Join-Path $root 'backend\target\balancehub-0.0.1-SNAPSHOT.jar'
$localSettings=@{}
$settingsPath=Join-Path $root '.env'
if(Test-Path -LiteralPath $settingsPath){
    foreach($line in [IO.File]::ReadAllLines($settingsPath)){
        if($line -match '^\s*([A-Z][A-Z0-9_]*)\s*=(.*)$'){
            $key=$Matches[1]
            $value=$Matches[2].Trim()
            if($localSettings.ContainsKey($key)){throw "Duplicate $key in root .env"}
            if(($value.StartsWith('"') -or $value.StartsWith("'")) -and ($value.Length -lt 2 -or $value[-1] -ne $value[0])){
                throw "Invalid quoting for $key in root .env"
            }
            if($value -match '^"(.*)"$' -or $value -match "^'(.*)'$"){ $value=$Matches[1] }
            $localSettings[$key]=$value
        }
    }
}

function Get-BalanceSetting([string]$Name,[switch]$Secret,[string]$Default=''){
    $value=[Environment]::GetEnvironmentVariable($Name)
    if([string]::IsNullOrWhiteSpace($value)){ $value=$localSettings[$Name] }
    if([string]::IsNullOrWhiteSpace($value)){ $value=$Default }
    if([string]::IsNullOrWhiteSpace($value) -and $Secret){
        $secure=Read-Host "Enter $Name (this process only)" -AsSecureString
        $value=[Net.NetworkCredential]::new('',$secure).Password
    }
    if([string]::IsNullOrWhiteSpace($value)){ throw "Missing $Name. Set it in ignored .env." }
    return $value
}

function Invoke-BalanceQuery([string]$Container,[string]$Sql){
    $result=$Sql | docker exec -i $Container psql -X -qAtw -v ON_ERROR_STOP=1 -U balancehub_admin -d balancehub
    if($LASTEXITCODE){ throw "BalanceHub PostgreSQL query failed on $Container" }
    return $result
}

function Confirm-BalanceTarget {
    $id=docker inspect --format '{{.Id}}' balancehub-db
    if($LASTEXITCODE -or !$id){throw 'Start the existing BalanceHub PostgreSQL container first.'}
    $identity=docker inspect --format '{{.Name}} {{.State.Health.Status}} {{.Config.Image}} {{range .Mounts}}{{.Name}}:{{.Destination}}{{end}}' $id
    $binding=docker port $id 5432
    if($identity -ne '/balancehub-db healthy postgres:17 balancehub_data:/var/lib/postgresql/data' -or
       ($binding -join ',') -ne '127.0.0.1:5435'){throw 'Unexpected container, mount, health, image or binding.'}
    $check=Invoke-BalanceQuery $id "SELECT current_database(),current_user,current_setting('server_version_num')::int/10000,pg_is_in_recovery();"
    if($check -ne 'balancehub|balancehub_admin|17|f'){throw 'Wrong database identity or not writable.'}
    Write-Host 'Target verified: balancehub-db / balancehub / PostgreSQL 17 / balancehub_data / 127.0.0.1:5435'
    return $id
}

function Get-BalanceMigrations {
    if(!(Test-Path -LiteralPath $jar)){ throw 'Build first: in backend run .\mvnw.cmd verify' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    if(!('BalanceHubChecksum' -as [type])){
        Add-Type -TypeDefinition @'
using System;
public static class BalanceHubChecksum {
    // Flyway SQL checksum: UTF-8 lines without newline bytes.
    public static int Compute(string text) {
        uint crc=0xffffffff;
        foreach(byte b in System.Text.Encoding.UTF8.GetBytes(text.TrimStart('\uFEFF').Replace("\r","").Replace("\n",""))){
            crc ^= b;
            for(int i=0;i<8;i++) crc=(crc>>1)^((crc&1)==1 ? 0xedb88320u : 0u);
        }
        return unchecked((int)~crc);
    }
}
'@
    }
    $zip=[IO.Compression.ZipFile]::OpenRead($jar)
    try{
        $sql=Get-ChildItem (Join-Path $root 'backend\src\main\resources\db\migration') -Filter 'V*.sql' |
            Sort-Object {[int]($_.Name.Split('_')[0].Substring(1))}
        $entries=@($zip.Entries|Where-Object {$_.FullName -like 'BOOT-INF/classes/db/migration/V*.sql'})
        if(!$sql -or $entries.Count -ne $sql.Count){ throw 'Rebuild backend: migration count differs.' }
        $n=0
        foreach($file in $sql){
            $n++
            $entry=$zip.GetEntry("BOOT-INF/classes/db/migration/$($file.Name)")
            if(!$entry -or !$file.Name.StartsWith("V"+$n+"__")){ throw "Missing or unexpected migration V$n. Rebuild backend." }
            $reader=[IO.StreamReader]::new($entry.Open())
            try{ $content=$reader.ReadToEnd() }finally{ $reader.Dispose() }
            if($content -cne [IO.File]::ReadAllText($file.FullName)){throw "Rebuild backend: packaged $($file.Name) differs."}
            "$n|$($file.Name)|$([BalanceHubChecksum]::Compute($content))|t"
        }
    }finally{ $zip.Dispose() }
}

function Get-BalancePending($Container){
    $source=@(Get-BalanceMigrations)
    $history=@(Invoke-BalanceQuery $Container 'SELECT version,script,checksum,success FROM public.flyway_schema_history ORDER BY installed_rank;')
    for($i=0;$i -lt $history.Count;$i++){
        if($history[$i] -cne $source[$i]){throw "Flyway history mismatch at rank $($i+1). Stop and inspect checksums."}
    }
    Write-Host "Verified $($history.Count) applied checksums against $($source.Count) packaged and source SQL files."
    $source|Select-Object -Skip $history.Count|ForEach-Object { $_.Split('|')[1] }
}

function Get-BalanceMissing($Container){
    Invoke-BalanceQuery $Container @'
SELECT 'public.'||n FROM (VALUES ('account_challenges'),('account_rate_limits'),('account_delivery'),
    ('monthly_limits'),('plan_receipts'),('audit_logs'),('wallets'),('users'),('notifications'),('refresh_sessions')) x(n)
 WHERE to_regclass('public.'||n) IS NULL
UNION ALL SELECT 'public.'||n FROM (VALUES ('prune_account_limits()'),('prune_account_records()')) x(n)
 WHERE to_regprocedure('public.'||n) IS NULL
UNION ALL SELECT 'public.'||t||'.'||c FROM (VALUES
 ('users','email_verified_at'),('users','activity_email_since'),('notifications','email_due_at'),
 ('notifications','email_attempts'),('notifications','emailed_at'),('account_delivery','next_attempt'),
    ('account_rate_limits','attempts'),('account_delivery','delivery_status'),('account_delivery','accepted_at'),
    ('account_delivery','failure_reason'),('notifications','email_status'),('notifications','email_failure')) x(t,c)
 WHERE to_regclass('public.'||t) IS NOT NULL AND NOT EXISTS
 (SELECT FROM information_schema.columns WHERE table_schema='public' AND table_name=t AND column_name=c);
'@
}

function Invoke-BalanceJava([string]$Mode,[hashtable]$Settings,[string]$Artifact=$jar,[switch]$Background){
    $info=[Diagnostics.ProcessStartInfo]::new()
    $java=Get-Command java.exe -CommandType Application | Where-Object {
        $_.FileVersionInfo.ProductMajorPart -eq 21
    } | Select-Object -First 1
    if(!$java){throw 'A Java 21 executable is required on PATH.'}
    $info.FileName=$java.Source
    $info.WorkingDirectory=Join-Path $root 'backend'
    $info.Arguments='-jar "'+$Artifact+'" '+$Mode
    $info.UseShellExecute=$false
    $info.CreateNoWindow=$true
    $info.EnvironmentVariables.Clear()
    foreach($name in 'SystemRoot','SystemDrive','TEMP','TMP','PATH','USERPROFILE','LOCALAPPDATA','APPDATA','JAVA_HOME'){
        $v=[Environment]::GetEnvironmentVariable($name)
        if($v){ $info.EnvironmentVariables[$name]=$v }
    }
    foreach($name in $Settings.Keys){ $info.EnvironmentVariables[$name]=$Settings[$name] }
    if(!$Background){
        $info.RedirectStandardOutput=$true
        $info.RedirectStandardError=$true
    }
    $proc=[Diagnostics.Process]::Start($info)
    if($Background){return $proc}
    $stdout=$proc.StandardOutput.ReadToEndAsync()
    $stderr=$proc.StandardError.ReadToEndAsync()
    $proc.WaitForExit()
    if($proc.ExitCode){
        $states=[regex]::Matches(($stdout.Result+$stderr.Result),'SQL State\s*:\s*[A-Z0-9]{5}|org\.postgresql\.util\.PSQLException|FlywayValidateException|Expected restricted balancehub_app')
        throw "BalanceHub Java $Mode failed. Check role credentials, history and grants. $($states.Value | Select-Object -Unique)"
    }
    Write-Host "BalanceHub Java $Mode exited 0."
}
