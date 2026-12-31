# Release build signed with the owner's own key. ASCII only: Windows PowerShell 5.
# The key lives in the ChaiApp-keys folder next to the project folder, outside git. Never commit it.
# Messages in Russian are in release-text.txt (UTF-8), one "name=text" per line.
. (Join-Path $PSScriptRoot 'common.ps1')
Set-Location $Root

$text = @{}
foreach ($line in Get-Content -Encoding UTF8 (Join-Path $PSScriptRoot 'release-text.txt')) {
    $at = $line.IndexOf('=')
    if ($at -gt 0) { $text[$line.Substring(0, $at)] = $line.Substring($at + 1) }
}
function Say([string]$name, [string]$color = 'White') { Write-Host $text[$name] -ForegroundColor $color }
function Halt([string]$name) {
    Write-Host ''
    Say $name 'Red'
    exit 1
}

$env:JAVA_HOME = Find-Java
$sdk = Find-Sdk
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$tools = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory |
    Where-Object { Test-Path (Join-Path $_.FullName 'apksigner.bat') } |
    Sort-Object Name | Select-Object -Last 1
if (-not $tools) { Halt 'no_tools' }
$apksigner = Join-Path $tools.FullName 'apksigner.bat'

$keys = Join-Path (Split-Path -Parent $Root) 'ChaiApp-keys'
$key = Join-Path $keys 'release.keystore'
# The fingerprint of the first release is public and stays in the project
$known = Join-Path $PSScriptRoot 'release-cert.txt'

$version = (Select-String -Path 'app\build.gradle.kts' -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
New-Item -ItemType Directory -Force $Results | Out-Null
$apk = Join-Path $Results "ChaiApp-$version.apk"
if (Test-Path $apk) { Remove-Item -Force $apk }

if (-not (Test-Path $key)) {
    # A new key would not install over the old app: stop and ask for the backup
    if (Test-Path $known) { Halt 'key_lost' }
    New-Item -ItemType Directory -Force $keys | Out-Null
    Say 'new_key' 'Yellow'
    & $keytool '-J-Duser.language=en' -genkeypair -keystore $key -storetype PKCS12 -alias chaiapp `
        -keyalg RSA -keysize 4096 -validity 20000 -dname 'CN=ChaiApp'
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $key)) {
        if (Test-Path $key) { Remove-Item -Force $key }
        Halt 'key_failed'
    }
}

Write-Host ''
Say 'building'
$log = New-Object IO.StreamWriter((Join-Path $Results 'release.log'), $false, (New-Object Text.UTF8Encoding $false))
cmd /c 'gradlew.bat assembleRelease --console=plain 2>&1' | ForEach-Object {
    Write-Host $_
    $log.WriteLine($_)
}
$code = $LASTEXITCODE
$log.Close()
$unsigned = Join-Path $Root 'app\build\outputs\apk\release\app-release-unsigned.apk'
if ($code -ne 0 -or -not (Test-Path $unsigned)) { Halt 'build_failed' }

Write-Host ''
Say 'password' 'Yellow'
& $apksigner sign --ks $key --ks-key-alias chaiapp --v4-signing-enabled false --out $apk $unsigned
if ($LASTEXITCODE -ne 0 -or -not (Test-Path $apk)) { Halt 'sign_failed' }

$printed = & $apksigner verify --print-certs $apk
if ($LASTEXITCODE -ne 0) { Remove-Item -Force $apk; Halt 'sign_failed' }
$line = $printed | Where-Object { $_ -match 'certificate SHA-256 digest' } | Select-Object -First 1
if (-not $line) { Remove-Item -Force $apk; Halt 'sign_failed' }
$digest = ($line -split ':')[-1].Trim()
if (Test-Path $known) {
    if ((Get-Content $known | Select-Object -First 1).Trim() -ne $digest) { Remove-Item -Force $apk; Halt 'wrong_key' }
} else {
    Set-Content -Path $known -Value $digest -Encoding Ascii
}

Write-Host ''
Say 'done' 'Green'
Write-Host "  $apk"
Write-Host ''
Say 'backup' 'Yellow'
Write-Host "  $keys"
