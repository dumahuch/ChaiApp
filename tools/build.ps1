# Build, unit tests, screenshots and lint. Everything lands in the "results" folder.
. (Join-Path $PSScriptRoot 'common.ps1')
Set-Location $Root

$env:JAVA_HOME = Find-Java
$null = Find-Sdk
New-Item -ItemType Directory -Force $Results | Out-Null
foreach ($old in @('screenshots', 'ChaiApp.apk', 'build.log', 'lint.txt', 'tests', 'summary.txt')) {
    $p = Join-Path $Results $old
    if (Test-Path $p) { Remove-Item -Recurse -Force $p }
}

# Dropped from the project. Claude can write into this folder but not delete from it.
foreach ($gone in @('app\src\debug\AndroidManifest.xml', 'app\src\main\java\app\chaiapp\feature\probe\ProbeViewModel.kt', 'app\src\main\res\drawable\vessel_gaiwan.xml', 'app\src\main\res\drawable\vessel_yixing.xml', 'app\src\main\res\drawable\vessel_western.xml', 'app\src\main\java\app\chaiapp\AiRoutes.kt', 'app\src\main\res\drawable-nodpi\paper.webp', 'app\src\main\res\drawable\ic_calendar.xml', 'app\src\main\res\font\manrope_regular.ttf', 'app\src\main\res\font\manrope_semibold.ttf', 'app\src\main\res\font\source_serif_semibold.ttf')) {
    if (Test-Path $gone) { Remove-Item -Force $gone }
}

Write-Host 'Building. The first run downloads a lot and can take 10-20 minutes.'
$log = New-Object IO.StreamWriter((Join-Path $Results 'build.log'), $false, (New-Object Text.UTF8Encoding $false))
cmd /c 'gradlew.bat testDebugUnitTest assembleDebug lintDebug --continue --console=plain 2>&1' | ForEach-Object {
    Write-Host $_
    $log.WriteLine($_)
}
$code = $LASTEXITCODE
$log.Close()

function Copy-IfThere([string]$from, [string]$to) {
    if (Test-Path $from) { Copy-Item -Recurse -Force $from (Join-Path $Results $to) }
}
Copy-IfThere 'app\build\screenshots' 'screenshots'
Copy-IfThere 'app\build\reports\lint.txt' 'lint.txt'
Copy-IfThere 'app\build\test-results\testDebugUnitTest' 'tests'
Copy-IfThere 'app\build\outputs\apk\debug\app-debug.apk' 'ChaiApp.apk'

$state = if ($code -eq 0) { 'OK' } else { "FAILED ($code)" }
Set-Content -Path (Join-Path $Results 'summary.txt') -Value $state -Encoding Ascii

# Keep history: commit after every successful build, if git is installed
if ($code -eq 0 -and (Get-Command git -ErrorAction SilentlyContinue)) {
    $ErrorActionPreference = 'Continue'
    if (-not (Test-Path '.git')) { git init -q }
    git add -A
    git diff --cached --quiet
    if ($LASTEXITCODE -ne 0) {
        git -c user.name=ChaiApp -c user.email=chaiapp@localhost commit -q -m ("build " + (Get-Date -Format 'yyyy-MM-dd HH:mm'))
    }
}

Write-Host ''
if ($code -eq 0) { Write-Host 'DONE. Tell Claude.' -ForegroundColor Green }
else { Write-Host 'BUILD FAILED. Just tell Claude: the log is saved.' -ForegroundColor Red }
exit $code
