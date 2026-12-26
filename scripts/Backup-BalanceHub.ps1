# Windows PowerShell 5.1 and later. Default to a schema-only rehearsal.
[CmdletBinding()]
param([switch]$IncludeData)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    $id = docker compose ps -q postgres
    if ($LASTEXITCODE -ne 0 -or !$id) { throw 'BalanceHub PostgreSQL is not running.' }
    $details = docker inspect --format '{{.Name}} {{.State.Health.Status}} {{.Config.Image}}' $id
    if ($LASTEXITCODE -ne 0 -or $details -ne '/balancehub-db healthy postgres:17') {
        throw 'Unexpected database identity or health.'
    }
    $binding = docker compose port postgres 5432
    if ($LASTEXITCODE -ne 0 -or $binding -ne '127.0.0.1:5435') { throw 'Unexpected database binding.' }
    $folder = Join-Path $root 'backups'
    if (!(Test-Path -LiteralPath $folder)) {
        New-Item -ItemType Directory -Path $folder | Out-Null
    }
    if ((Get-Item -LiteralPath $folder).Attributes -band [IO.FileAttributes]::ReparsePoint) {
        throw 'Use a local backups directory inside BalanceHub.'
    }
    $mode = if ($IncludeData) { 'full' } else { 'schema' }
    $stamp = [DateTime]::UtcNow.ToString('yyyyMMddTHHmmssfffZ')
    $file = Join-Path $folder "balancehub-$mode-$stamp.dump"
    git check-ignore -q -- $file
    if ($LASTEXITCODE -ne 0) { throw 'Backup destination is not ignored by Git.' }
    $partial = "$file.partial"
    $docker = (Get-Command docker.exe -CommandType Application).Source

    # Preserve binary output on Windows. Never put credentials on the command line.
    $dump = New-Object System.Diagnostics.Process
    $dump.StartInfo.FileName = $docker
    $dump.StartInfo.Arguments = "exec $id pg_dump -w -U balancehub_admin -d balancehub -Fc"
    if (!$IncludeData) { $dump.StartInfo.Arguments += ' --schema-only' }
    $dump.StartInfo.UseShellExecute = $false
    $dump.StartInfo.CreateNoWindow = $true
    $dump.StartInfo.RedirectStandardOutput = $true
    $output = [IO.File]::Open($partial, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write)
    try {
        if (!$dump.Start()) { throw 'Could not start pg_dump.' }
        $dump.StandardOutput.BaseStream.CopyTo($output)
        $dump.WaitForExit()
        if ($dump.ExitCode -ne 0 -or $output.Length -eq 0) { throw 'pg_dump failed.' }
    } finally {
        $output.Dispose()
        $dump.Dispose()
    }

    # Decode the entire archive without connecting pg_restore to a database.
    $verify = New-Object System.Diagnostics.Process
    $verify.StartInfo.FileName = $docker
    $verify.StartInfo.Arguments = "exec -i $id pg_restore --exit-on-error --file=/dev/null"
    $verify.StartInfo.UseShellExecute = $false
    $verify.StartInfo.CreateNoWindow = $true
    $verify.StartInfo.RedirectStandardInput = $true
    $inputStream = [IO.File]::OpenRead($partial)
    try {
        if (!$verify.Start()) { throw 'Could not start pg_restore.' }
        $inputStream.CopyTo($verify.StandardInput.BaseStream)
        $verify.StandardInput.Close()
        $verify.WaitForExit()
        if ($verify.ExitCode -ne 0) { throw 'Archive verification failed.' }
    } finally {
        $inputStream.Dispose()
        $verify.Dispose()
    }
    [IO.File]::Move($partial, $file)
    "Verified $mode archive format at $file"
} finally {
    Pop-Location
}
