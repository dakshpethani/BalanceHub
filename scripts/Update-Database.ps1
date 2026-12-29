# Local Windows V14 to V15 upgrade. Default mode is backup + rehearsal only.
[CmdletBinding()]
param([switch]$Apply)

. "$PSScriptRoot\BalanceHub-Local.ps1"
Add-Type -AssemblyName System.Security

function Get-BalanceSnapshot($Target){
    $rows=@(Invoke-BalanceQuery $Target @'
BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;
SET LOCAL timezone='UTC';
SELECT format(
  'SELECT %L,count(*),md5(coalesce(string_agg(h, %L ORDER BY h),%L)) FROM (SELECT md5((to_jsonb(t)-%L::text[])::text) h FROM public.%I t) q;',
  tablename,'','',CASE tablename WHEN 'account_delivery' THEN '{delivery_status,failure_reason,accepted_at}'
   WHEN 'notifications' THEN '{email_status,email_failure}' ELSE '{}' END,tablename)
FROM pg_tables WHERE schemaname='public' AND tablename<>'flyway_schema_history' ORDER BY tablename
\gexec
SELECT 'expenses',count(*),coalesce(sum(total_paise),0) FROM expenses;
SELECT 'shares',status,count(*),sum(amount_paise) FROM expense_shares GROUP BY status ORDER BY status;
SELECT 'settlements',status,count(*),sum(amount_paise) FROM settlements GROUP BY status ORDER BY status;
SELECT 'ledger',entry_type,count(*),sum(amount_paise) FROM ledger_entries GROUP BY entry_type ORDER BY entry_type;
SELECT 'wallet',kind,count(*),sum(amount_paise) FROM wallet_transactions GROUP BY kind ORDER BY kind;
COMMIT;
'@)
    if($rows.Count -lt 23){throw 'Incomplete V14 snapshot.'}
    return $rows
}

function Confirm-BalanceSnapshot($Target){
    $current=@(Get-BalanceSnapshot $Target)
    if(($current -join ';') -cne ($baseline -join ';')){throw 'Record counts, contents or financial totals changed. Stop and investigate.'}
    Write-Host 'All 22 original application tables match, including users, wallets, ledger, expenses, shares and settlement totals.'
}

function Confirm-BalanceSecurity($Target){
    $bad=Invoke-BalanceQuery $Target @'
SELECT 'wrong relation owner' FROM pg_class WHERE relnamespace='public'::regnamespace
 AND relkind IN ('r','p','S','i') AND relowner<>'balancehub_migration'::regrole
UNION ALL SELECT 'wrong function owner' FROM pg_proc WHERE pronamespace='public'::regnamespace
 AND proowner<>'balancehub_migration'::regrole
UNION ALL SELECT 'unsafe role' FROM pg_roles WHERE rolname IN ('balancehub_app','balancehub_migration')
 AND (NOT rolcanlogin OR rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls
      OR EXISTS (SELECT FROM pg_auth_members WHERE member=pg_roles.oid))
UNION ALL SELECT 'unsafe function' FROM pg_proc WHERE pronamespace='public'::regnamespace
 AND proname IN ('prune_account_limits','prune_account_records')
 AND (NOT prosecdef OR NOT coalesce('search_path=pg_catalog'=ANY(proconfig),false)
      OR EXISTS (SELECT FROM aclexplode(coalesce(proacl,acldefault('f',proowner))) WHERE grantee=0 AND privilege_type='EXECUTE'))
UNION ALL SELECT 'unsafe triggers' WHERE (SELECT count(*) FROM pg_trigger
 WHERE NOT tgisinternal AND tgenabled IN ('O','A') AND tgrelid IN
 (SELECT oid FROM pg_class WHERE relnamespace='public'::regnamespace))<>6;
'@
    if($bad){throw ($bad -join ', ')}
    Write-Host 'Public object owners, restricted roles, function ACLs and six enabled triggers verified.'
}

function Invoke-BalanceUpgrade($Target,$Url,$MigrationKey,$ApplicationKey){
    Confirm-BalanceSecurity $Target
    $expected=@(Get-BalancePending $Target)
    if(($expected -join ',') -ne ($pending -join ',')){throw 'Unexpected migration set.'}
    Invoke-BalanceJava '--migrate' @{SPRING_DATASOURCE_URL=$Url;SPRING_FLYWAY_PASSWORD=$MigrationKey}
    if(@(Get-BalancePending $Target).Count -or @(Get-BalanceMissing $Target).Count){throw 'Incomplete migration.'}
    $applied=@(Invoke-BalanceQuery $Target "SELECT version FROM flyway_schema_history WHERE installed_by='balancehub_migration' AND success AND version::int>13 ORDER BY installed_rank;")
    if(($applied -join ',') -ne '14,15'){throw 'Unexpected migration principal or versions.'}
    Confirm-BalanceSecurity $Target
    Invoke-BalanceJava '--check-runtime' @{SPRING_DATASOURCE_URL=$Url;SPRING_DATASOURCE_PASSWORD=$ApplicationKey}
    Confirm-BalanceSnapshot $Target
}

function New-BalanceArchive($Target){
    $folder=Join-Path $root 'backups'
    [void][IO.Directory]::CreateDirectory($folder)
    if((Get-Item $folder).Attributes -band [IO.FileAttributes]::ReparsePoint){throw 'Unsafe backup path.'}
    $file=Join-Path $folder ('balancehub-v14-'+[DateTime]::UtcNow.ToString('yyyyMMddTHHmmssfffZ')+'.dump.dpapi')
    git -C $root check-ignore -q -- $file
    if($LASTEXITCODE){throw 'Backup path is not ignored.'}
    $proc=[Diagnostics.Process]::new()
    $proc.StartInfo.FileName=(Get-Command docker.exe).Source
    $proc.StartInfo.Arguments="exec $Target pg_dump -w -U balancehub_admin -d balancehub -Fc"
    $proc.StartInfo.UseShellExecute=$false
    $proc.StartInfo.RedirectStandardOutput=$true
    $buffer=[IO.MemoryStream]::new()
    try{
        if(!$proc.Start()){throw 'Cannot start pg_dump.'}
        $proc.StandardOutput.BaseStream.CopyTo($buffer)
        $proc.WaitForExit()
        if($proc.ExitCode -or !$buffer.Length){throw 'Full dump failed.'}
        $scope=[Security.Cryptography.DataProtectionScope]::CurrentUser
        $encrypted=[Security.Cryptography.ProtectedData]::Protect($buffer.ToArray(),$null,$scope)
        $out=[IO.File]::Open($file,'CreateNew','Write')
        try{$out.Write($encrypted,0,$encrypted.Length)}finally{$out.Dispose()}
        Write-Host "Fresh encrypted backup: $file"
        return $file
    }finally{$buffer.Dispose();$proc.Dispose()}
}

function Restore-BalanceArchive($Target,$File){
    $archive=[Security.Cryptography.ProtectedData]::Unprotect([IO.File]::ReadAllBytes($File),$null,'CurrentUser')
    $proc=[Diagnostics.Process]::new()
    $proc.StartInfo.FileName=(Get-Command docker.exe).Source
    $proc.StartInfo.Arguments="exec -i $Target pg_restore --exit-on-error --single-transaction -w -U balancehub_admin -d balancehub"
    $proc.StartInfo.UseShellExecute=$false
    $proc.StartInfo.RedirectStandardInput=$true
    $proc.StartInfo.RedirectStandardError=$true
    try{
        if(!$proc.Start()){throw 'Cannot start pg_restore.'}
        $errors=$proc.StandardError.ReadToEndAsync()
        $proc.StandardInput.BaseStream.Write($archive,0,$archive.Length)
        $proc.StandardInput.Close()
        $proc.WaitForExit()
        if($proc.ExitCode){throw 'Restore failed. Live database untouched.'}
    }finally{[Array]::Clear($archive,0,$archive.Length);$proc.Dispose()}
}

$live=Confirm-BalanceTarget
$pending=@(Get-BalancePending $live)
if(!$pending){Write-Host 'No pending migrations.';return}
if(($pending -join ',') -ne 'V15__mail_delivery_status.sql'){
    throw 'This controlled upgrade requires the exact V14 to V15 migration set.'
}
if(Invoke-BalanceQuery $live "SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND pid<>pg_backend_pid() AND backend_type='client backend';"){
    throw 'Close existing BalanceHub database clients before the maintenance window.'
}
Confirm-BalanceSecurity $live
$artifactHash=(Get-FileHash $jar).Hash
$baseline=@(Get-BalanceSnapshot $live)
$file=New-BalanceArchive $live
$name='balancehub-restore-'+[Guid]::NewGuid().ToString('N')
$testKey=[Guid]::NewGuid().ToString('N')
$testApp=[Guid]::NewGuid().ToString('N')
$oldPassword=$env:POSTGRES_PASSWORD
$started=$false
try{
    $env:POSTGRES_PASSWORD=[Guid]::NewGuid().ToString('N')
    $tempId=docker run --rm -d --name $name --tmpfs /var/lib/postgresql/data:rw,noexec,nosuid,size=512m -p 127.0.0.1::5432 -e POSTGRES_DB=balancehub -e POSTGRES_USER=balancehub_admin -e POSTGRES_PASSWORD postgres:17
    if($LASTEXITCODE -or $tempId -notmatch '^[a-f0-9]{64}$'){throw 'Isolated restore server failed.'}
    $started=$true
    $env:POSTGRES_PASSWORD=$oldPassword
    for($i=0;$i -lt 60;$i++){
        docker exec $tempId pg_isready -q -h 127.0.0.1 -U balancehub_admin -d balancehub
        if(!$LASTEXITCODE){break}
        Start-Sleep 1
    }
    if($LASTEXITCODE){throw 'Disposable database unavailable.'}
    $binding=docker port $tempId 5432
    if($binding -notmatch '^127\.0\.0\.1:(\d+)$' -or $Matches[1] -eq '5435'){throw 'Unsafe rehearsal binding.'}
    $testUrl='jdbc:postgresql://'+$binding+'/balancehub'
    $roles="CREATE ROLE balancehub_migration LOGIN PASSWORD '$testKey'; CREATE ROLE balancehub_app LOGIN PASSWORD '$testApp';"
    $null=Invoke-BalanceQuery $tempId $roles
    $null=Invoke-BalanceQuery $tempId ([IO.File]::ReadAllText((Join-Path $root 'database\prepare-local-roles.sql')))
    Restore-BalanceArchive $tempId $file
    Confirm-BalanceSnapshot $tempId
    Invoke-BalanceUpgrade $tempId $testUrl $testKey $testApp
    Write-Host 'Encrypted restore and isolated upgrade verified.'
}finally{
    $env:POSTGRES_PASSWORD=$oldPassword
    if($started){docker stop --timeout 15 $tempId | Out-Null}
}
if(!$Apply){Write-Host 'Rehearsal complete. No live changes.';return}
$migrationKey=$localSettings.SPRING_FLYWAY_PASSWORD
$appKey=$localSettings.SPRING_DATASOURCE_PASSWORD
if(!$migrationKey -or !$appKey){throw 'Check SPRING_FLYWAY_PASSWORD and SPRING_DATASOURCE_PASSWORD in root .env'}
if((Confirm-BalanceTarget) -ne $live -or (Get-FileHash $jar).Hash -ne $artifactHash){throw 'Target or artifact changed.'}
Confirm-BalanceSnapshot $live
if(Invoke-BalanceQuery $live "SELECT 1 FROM pg_stat_activity WHERE datname=current_database() AND pid<>pg_backend_pid() AND backend_type='client backend';"){
    throw 'Unexpected live clients. Retry in a maintenance window.'
}
Invoke-BalanceUpgrade $live $jdbc $migrationKey $appKey
Write-Host 'V15 applied and validated on the existing BalanceHub database.'
