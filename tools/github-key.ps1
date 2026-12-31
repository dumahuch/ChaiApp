# Puts the release key, encoded as Base64, into the clipboard for the GitHub secret. ASCII only: Windows PowerShell 5.
# Run by the owner only. Nothing is written to disk or sent anywhere.
. (Join-Path $PSScriptRoot 'common.ps1')

$text = @{}
foreach ($line in Get-Content -Encoding UTF8 (Join-Path $PSScriptRoot 'release-text.txt')) {
    $at = $line.IndexOf('=')
    if ($at -gt 0) { $text[$line.Substring(0, $at)] = $line.Substring($at + 1) }
}

$key = Join-Path (Join-Path (Split-Path -Parent $Root) 'ChaiApp-keys') 'release.keystore'
Write-Host ''
if (-not (Test-Path $key)) {
    Write-Host $text['github_no_key'] -ForegroundColor Red
    exit 1
}
Set-Clipboard -Value ([Convert]::ToBase64String([IO.File]::ReadAllBytes($key)))
Write-Host $text['github_copied'] -ForegroundColor Green
