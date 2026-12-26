# Test bench on an emulator. Only ever talks to the emulator it started itself.
. (Join-Path $PSScriptRoot 'common.ps1')
Set-Location $Root

$sdk = Find-Sdk
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'
$apk = Join-Path $Results 'ChaiApp.apk'
# Build (and test) only when the app code is newer than the last built file or the last build failed: it takes half an hour
$summary = Join-Path $Results 'summary.txt'
$passed = (Test-Path $summary) -and ((Get-Content $summary -First 1) -eq 'OK')
$code = 'app\src\main', 'app\src\debug', 'app\build.gradle.kts', 'gradle\libs.versions.toml' |
    ForEach-Object { Join-Path $Root $_ } | Where-Object { Test-Path $_ }
$changed = (Get-ChildItem $code -Recurse -File | Measure-Object LastWriteTime -Maximum).Maximum
if ($passed -and (Test-Path $apk) -and (Get-Item $apk).LastWriteTime -gt $changed) {
    Write-Host 'The app is already built from this code, starting the emulator.'
} else {
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'build.ps1')
    if ($LASTEXITCODE -ne 0) { Fail 'Build failed, emulator not started.' }
}
$out = Join-Path $Results 'emulator'
# The test build has its own id and its own data
$package = 'app.chaiapp.stand'
$screen = "$package/app.chaiapp.MainActivity"
$port = 5580
$serial = "emulator-$port"

if (-not (Test-Path $emulator)) { Fail 'No emulator in the SDK. Android Studio > Settings > Android SDK > SDK Tools > Android Emulator.' }
$ErrorActionPreference = 'Continue'
$avds = @(& $emulator -list-avds | Where-Object { $_ -and ($_ -notmatch '\s') })
if ($avds.Count -eq 0) { Fail 'No virtual device. Android Studio > Tools > Device Manager > + > Pixel 9, API 37.' }
$avd = @($avds | Where-Object { $_ -match '37' }) + $avds | Select-Object -First 1

if (@(& $adb devices) -match "^$serial\s") { Fail "Something already runs as $serial. Close it first." }
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force $out | Out-Null
$report = Join-Path $out 'report.txt'
function Note([string]$text) { Write-Host $text; Add-Content -Path $report -Value $text -Encoding UTF8 }

# Every command goes to our own serial and nowhere else
function A { & $adb -s $serial @args }

Note "Virtual device: $avd"
if (Test-Path $summary) { Note ('Tests at the last build: ' + (Get-Content $summary -First 1)) }
$process = Start-Process -FilePath $emulator -ArgumentList @('-avd', $avd, '-port', "$port", '-read-only', '-no-snapshot', '-no-boot-anim') -PassThru
try {
    $deadline = (Get-Date).AddMinutes(6)
    do {
        Start-Sleep -Seconds 3
        if ($process.HasExited) { throw 'The emulator closed by itself. Is this virtual device already running?' }
        if ((Get-Date) -gt $deadline) { throw 'The emulator did not start in 6 minutes.' }
        $booted = "$(A shell getprop sys.boot_completed 2>$null)".Trim()
    } while ($booted -ne '1')
    $api = "$(A shell getprop ro.build.version.sdk)".Trim()
    Note "Android API: $api"

    A shell settings put global hide_error_dialogs 1 | Out-Null
    Note "Install: $(A install -r $apk | Select-Object -Last 1)"
    A shell pm grant $package android.permission.POST_NOTIFICATIONS | Out-Null

    function Shot([string]$name) {
        A shell screencap -p /sdcard/shot.png | Out-Null
        A pull /sdcard/shot.png (Join-Path $out "$name.png") | Out-Null
    }
    function Screen-Xml {
        A shell uiautomator dump /sdcard/ui.xml | Out-Null
        $file = Join-Path $out 'ui.xml'
        A pull /sdcard/ui.xml $file | Out-Null
        [xml](Get-Content -Raw -Encoding UTF8 $file)
    }
    function Tap-Text([string]$text) {
        foreach ($try in 1..5) {
            $node = (Screen-Xml).SelectNodes('//node') | Where-Object { $_.text -eq $text -or $_.'content-desc' -eq $text } | Select-Object -First 1
            if ($node -and $node.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
                $x = [int](([int]$matches[1] + [int]$matches[3]) / 2)
                $y = [int](([int]$matches[2] + [int]$matches[4]) / 2)
                A shell input tap $x $y | Out-Null
                Start-Sleep -Seconds 1
                return
            }
            A shell input swipe 500 1500 500 700 300 | Out-Null
            Start-Sleep -Seconds 1
        }
        throw "Button '$text' not found on the screen."
    }
    function Open-App([string]$language) {
        A shell am force-stop $package | Out-Null
        A shell cmd locale set-app-locales $package --locales $language | Out-Null
        A shell am start -W -n $screen | Out-Null
        Start-Sleep -Seconds 3
    }

    # A fresh install asks about the tour first: take a picture and say no
    Open-App 'en-US'
    $no = (Screen-Xml).SelectNodes('//node') | Where-Object { $_.text -like 'No thanks*' } | Select-Object -First 1
    if ($no) { Shot 'hello'; Tap-Text $no.text }

    # 1. Home screen: two languages, big font, narrow window
    Open-App 'ru-RU'; Shot 'home-ru'
    A shell settings put system font_scale 2.0 | Out-Null
    Open-App 'ru-RU'; Shot 'home-ru-font2'
    A shell settings put system font_scale 1.0 | Out-Null
    A shell wm size 840x1680 | Out-Null
    A shell wm density 420 | Out-Null
    Open-App 'ru-RU'; Shot 'home-ru-narrow'
    A shell wm size reset | Out-Null
    A shell wm density reset | Out-Null

    # Shelf with sample teas and a tea card
    Open-App 'en-US'
    Tap-Text 'Diary'; Tap-Text 'Settings'; Tap-Text 'Test stand'; Tap-Text 'Eight sample teas'
    Open-App 'ru-RU'; Shot 'shelf-ru'
    A shell input tap 300 900 | Out-Null
    Start-Sleep -Seconds 2; Shot 'card-ru'

    # 2. Timer in background with strict audio rules (Android 17 and newer)
    if ([int]$api -ge 37) { A shell cmd audio set-enable-hardening enable | Out-Null; Note 'Strict background audio: on' }
    else { Note 'Strict background audio: not available below API 37' }

    function Run-Timer([string]$name, [bool]$screenOff) {
        Open-App 'en-US'
        Tap-Text 'Diary'; Tap-Text 'Settings'; Tap-Text 'Test stand'; Tap-Text 'Test screen'
        A logcat -c | Out-Null
        Tap-Text '10 s'
        A shell input keyevent 3 | Out-Null
        if ($screenOff) { A shell input keyevent 223 | Out-Null }
        Start-Sleep -Seconds 16
        if ($screenOff) {
            A shell input keyevent 224 | Out-Null
            A shell wm dismiss-keyguard | Out-Null
            Start-Sleep -Seconds 1
        }
        A shell cmd statusbar expand-notifications | Out-Null
        Start-Sleep -Seconds 1
        Shot "timer-$name-shade"
        A shell cmd statusbar collapse | Out-Null
        A shell am start -W -n $screen | Out-Null
        Start-Sleep -Seconds 1
        $line = (Screen-Xml).SelectNodes('//node') | Where-Object { $_.text -like 'Rang *' } | Select-Object -First 1
        if ($line) { Note "Timer ($name): $($line.text)" } else { Note "Timer ($name): DID NOT RING" }
        $muted = @(A logcat -d | Select-String -Pattern 'AudioHardening.*app\.chaiapp')
        if ($muted.Count -gt 0) { Note "Sound was blocked: $($muted[0])" } else { Note 'Sound block messages: none' }
    }
    Run-Timer 'screen-on' $false
    Run-Timer 'screen-off' $true

    # 3. Settings, then a copy through the system file picker and a restore of that same file
    try {
        Open-App 'en-US'
        Tap-Text 'Diary'; Tap-Text 'Settings'; Shot 'settings'
        Tap-Text 'Backup'; Shot 'backup'
        Tap-Text 'Save a copy'; Start-Sleep -Seconds 2
        Tap-Text 'Save'; Start-Sleep -Seconds 4
        Shot 'backup-saved'
        $name = @(A shell ls -t /sdcard/Download) | ForEach-Object { "$_".Trim() } |
            Where-Object { $_ -like 'ChaiApp-*.zip' } | Select-Object -First 1
        if (-not $name) { throw 'No copy file in Downloads.' }
        Note "Backup saved: $name, $("$(A shell stat -c %s /sdcard/Download/$name)".Trim()) bytes"
        Tap-Text 'Restore'; Start-Sleep -Seconds 2
        Tap-Text $name; Start-Sleep -Seconds 4
        Shot 'restore-ask'
        Tap-Text 'Restore'; Start-Sleep -Seconds 6
        Shot 'restored'
        $back = (Screen-Xml).SelectNodes('//node') | Where-Object { $_.text -eq 'Bring back previous data' } | Select-Object -First 1
        if ($back) { Note 'Restore: done' } else { Note 'Restore: NOT CONFIRMED' }
    }
    catch {
        Note "Backup check: ERROR: $($_.Exception.Message)"
        Shot 'backup-error'
    }

    # 4. Another app icon: the home screen must get exactly one, the chosen one
    function Launchers {
        @(A shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $package) |
            ForEach-Object { "$_".Trim() } | Where-Object { $_ -like "$package/*" }
    }
    try {
        Open-App 'en-US'
        Tap-Text 'Diary'; Tap-Text 'Settings'; Tap-Text 'App icon'; Shot 'icon-sheet'
        Tap-Text 'Lele'; Tap-Text 'Use this one'; Start-Sleep -Seconds 4
        $now = @(Launchers) -join ', '
        if ($now -eq "$package/app.chaiapp.IconMonkey") { Note 'Icon: changed to the monkey' } else { Note "Icon: WRONG, launchers: $now" }
        $focus = "$(A shell dumpsys window | Select-String -Pattern 'mCurrentFocus' | Select-Object -First 1)"
        if ($focus -like "*$package*") { Note 'App after the change: stayed open' } else { Note 'App after the change: closed by Android' }
        Shot 'icon-after'
        A shell input keyevent 3 | Out-Null
        Start-Sleep -Seconds 1
        A shell input swipe 500 1800 500 300 300 | Out-Null
        Start-Sleep -Seconds 2
        Shot 'icon-drawer'
    }
    catch {
        Note "Icon check: ERROR: $($_.Exception.Message)"
        Shot 'icon-error'
    }

    # 5. Moving to a new phone: Android's own test of device-to-device transfer
    # (developer.android.com/identity/data/testingbackup). The diary and photos must come back, secrets must not.
    # Google's transport goes first; if nothing comes back through it, Android's local one checks the same rules
    function Files([string]$folder) { @(A shell run-as $package ls $folder 2>$null) | ForEach-Object { "$_".Trim() } }
    function Came-Back { @(Files 'databases') -contains 'chai.db' }
    $google = 'com.google.android.gms/.backup.migrate.service.D2dTransport'
    $cloud = 'com.google.android.gms/.backup.BackupTransportService'
    $local = 'com.android.localtransport/.LocalTransport'
    $moveLog = Join-Path $out 'transfer-log.txt'
    function Keep($lines) { Add-Content -Path $moveLog -Value (@($lines) -join "`n") -Encoding UTF8 }

    # Copy the app, remove it, install it again. Returns how the diary came back: 'by itself', 'by command',
    # 'no' when it did not, 'no copy' when the emulator made none
    function Move-Phone([string]$transport) {
        Keep "===== $transport"
        # A diary with something in it: the try before this one leaves a fresh install
        Open-App 'en-US'
        $no = (Screen-Xml).SelectNodes('//node') | Where-Object { $_.text -like 'No thanks*' } | Select-Object -First 1
        if ($no) { Tap-Text $no.text }
        Tap-Text 'Diary'; Tap-Text 'Settings'; Tap-Text 'Test stand'; Tap-Text 'Eight sample teas'
        Start-Sleep -Seconds 2
        A shell input keyevent 3 | Out-Null
        A shell run-as $package mkdir -p files/photos no_backup | Out-Null
        A shell run-as $package touch files/photos/move-mark.jpg files/move-other.txt no_backup/move-secret | Out-Null
        Keep (A shell bmgr transport $transport)
        Keep (A shell bmgr init $transport)
        $sent = @(A shell bmgr backupnow $package) -join "`n"
        Keep $sent
        if ($sent -notmatch "Package $([regex]::Escape($package)) with result: Success") { return 'no copy' }
        A shell pm uninstall --user 0 $package | Out-Null
        if ($transport -eq $google) { Keep (A shell bmgr transport $cloud) }
        Keep (A install -t $apk)
        foreach ($wait in 1..6) {
            Start-Sleep -Seconds 5
            if (Came-Back) { return 'by itself' }
        }
        # Android did not restore at install: ask for it, as the phone setup would
        Keep (A shell bmgr transport $transport)
        $sets = @(A shell bmgr list sets)
        Keep $sets
        $token = $sets | ForEach-Object { if ("$_" -match '^\s*([0-9a-fA-F]+)\s*:') { $matches[1] } } | Select-Object -First 1
        if ($token) {
            Keep (A shell bmgr restore $token $package)
            Start-Sleep -Seconds 10
            if (Came-Back) { return 'by command' }
        }
        return 'no'
    }

    try {
        A shell bmgr enable true | Out-Null
        A shell settings put secure backup_enable_d2d_test_mode 1 | Out-Null
        A logcat -G 8M | Out-Null
        $transports = @(A shell bmgr list transports)
        Keep $transports
        $ways = @()
        if ($transports -match [regex]::Escape($google)) { $ways += $google }
        if ($transports -match [regex]::Escape($local)) {
            A shell settings put secure backup_local_transport_parameters 'is_device_transfer=true' | Out-Null
            $ways += $local
        }
        if ($ways.Count -eq 0) { Note 'Transfer: NOT TESTED, the emulator has no transport for it' }
        foreach ($transport in $ways) {
            $name = if ($transport -eq $google) { 'Google' } else { 'Android local' }
            $how = Move-Phone $transport
            Keep (A logcat -d | Select-String -Pattern 'Backup|Restore|restore|LocalTransport|D2d|chaiapp')
            if ($how -eq 'no copy') { Note "Transfer ($name): NOT TESTED, no copy was made"; continue }
            if ($how -eq 'no') { Note "Transfer ($name): NOTHING CAME BACK"; continue }
            Note "Transfer ($name), diary: came back $how"
            Keep (A shell run-as $package ls -l files/photos)
            if (@(Files 'files/photos') -contains 'move-mark.jpg') { Note 'Transfer, photos: came back' } else { Note 'Transfer, photos: LOST' }
            if (@(Files 'no_backup') -contains 'move-secret') { Note 'Transfer, AI key folder: COPIED, MUST NOT BE' } else { Note 'Transfer, AI key folder: stayed behind' }
            if (@(Files 'files') -contains 'move-other.txt') { Note 'Transfer, other files: COPIED, MUST NOT BE' } else { Note 'Transfer, other files: stayed behind' }
            # Only now open the app: at start it removes photos that no tea uses, the mark among them.
            # The first sample tea (its name in Russian) must be on the shelf
            Open-App 'ru-RU'
            if ((Screen-Xml).OuterXml -match '\u041C\u044D\u043D\u0445\u0430\u0439') { Note 'Transfer, teas: on the shelf' }
            else { Note 'Transfer, teas: NOT SHOWN' }
            break
        }
        A shell pm grant $package android.permission.POST_NOTIFICATIONS | Out-Null
        Open-App 'ru-RU'; Shot 'transfer-shelf'
        $now = @(Launchers) -join ', '
        Note "Icon on the new phone: $now"
    }
    catch {
        Note "Transfer check: ERROR: $($_.Exception.Message)"
    }

    $crash = @(A logcat -d -b crash | Select-String -Pattern 'app\.chaiapp')
    Note "Crashes: $($crash.Count)"
    if ($crash.Count -gt 0) { A logcat -d -b crash | Set-Content -Path (Join-Path $out 'crash.txt') -Encoding UTF8 }
    Note 'FINISHED'
}
catch {
    Note "ERROR: $($_.Exception.Message)"
}
finally {
    A emu kill 2>$null | Out-Null
    Start-Sleep -Seconds 5
    if (-not $process.HasExited) { Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue }
}
Write-Host ''
Write-Host 'DONE. Tell Claude.' -ForegroundColor Green
