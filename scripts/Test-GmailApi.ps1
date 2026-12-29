# Backend-only OAuth check. Never starts the workers or sends mail.
[CmdletBinding()]
param([switch]$CheckToken)
. "$PSScriptRoot\BalanceHub-Local.ps1"
$keys='BH_EMAIL_PROVIDER','BH_GMAIL_CLIENT_ID','BH_GMAIL_CLIENT_SECRET','BH_GMAIL_REFRESH_TOKEN','BH_GMAIL_FROM'
$missing=@($keys|Where-Object {[string]::IsNullOrWhiteSpace($localSettings[$_])})
if($missing.Count){throw ('Missing in root .env: '+($missing -join ', '))}
if($localSettings.BH_EMAIL_PROVIDER -cne 'gmail-api'){throw 'Select BH_EMAIL_PROVIDER=gmail-api in root .env'}
if($localSettings.BH_GMAIL_FROM -notmatch '^[^@\s,;<>]+@[^@\s,;<>]+$'){throw 'Invalid BH_GMAIL_FROM'}
if($localSettings.BH_SMTP_USER -and $localSettings.BH_GMAIL_FROM -ine $localSettings.BH_SMTP_USER){
    throw 'BH_GMAIL_FROM differs from the existing local sender.'
}
Write-Host 'Gmail API settings present. No message requested.'
if(!$CheckToken){return}
$fields=@{
    grant_type='refresh_token'
    client_id=$localSettings.BH_GMAIL_CLIENT_ID
    client_secret=$localSettings.BH_GMAIL_CLIENT_SECRET
    refresh_token=$localSettings.BH_GMAIL_REFRESH_TOKEN
}
try {
    $result=Invoke-RestMethod -Method Post -Uri 'https://oauth2.googleapis.com/token' -MaximumRedirection 0 -TimeoutSec 15 -ContentType 'application/x-www-form-urlencoded' -Body $fields -ErrorAction Stop -Verbose:$false -Debug:$false
    if(!$result.access_token -or $result.expires_in -le 0){throw 'Invalid response'}
    if($result.scope -cne 'https://www.googleapis.com/auth/gmail.send'){throw 'Unexpected scope'}
    Write-Host "Google issued a gmail.send access token valid for $([int]$result.expires_in) seconds. No message sent."
    if($null -ne $result.refresh_token_expires_in){
        $expiry=[DateTimeOffset]::UtcNow.AddSeconds([long]$result.refresh_token_expires_in)
        Write-Host "Estimated refresh grant expiry: $($expiry.ToString('yyyy-MM-dd HH:mm')) UTC"
    }else{
        Write-Host 'Google did not report a refresh expiry. Check the OAuth audience and consent settings.'
    }
} catch {
    throw 'OAuth refresh or scope check failed. Check connectivity, consent and client settings.'
} finally {
    $result=$null
    $fields.Clear()
}
