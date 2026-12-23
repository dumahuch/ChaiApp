# Shared helpers. ASCII only: Windows PowerShell 5.
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
$Results = Join-Path $Root 'results'

function Fail([string]$message) {
    Write-Host ''
    Write-Host "STOP: $message" -ForegroundColor Red
    exit 1
}

function Find-Java {
    $candidates = @(
        "$env:ProgramFiles\Android\Android Studio\jbr",
        "$env:LOCALAPPDATA\Programs\Android Studio\jbr",
        $env:JAVA_HOME
    )
    foreach ($c in $candidates) {
        if ($c -and (Test-Path (Join-Path $c 'bin\java.exe'))) { return $c }
    }
    Fail 'Java from Android Studio not found. Tell Claude where Android Studio is installed.'
}

function Find-Sdk {
    $local = Join-Path $Root 'local.properties'
    if (Test-Path $local) {
        $line = Get-Content $local | Where-Object { $_ -like 'sdk.dir=*' } | Select-Object -First 1
        if ($line) {
            $path = $line.Substring(8).Replace('\\', '\').Replace('\:', ':').Replace('/', '\')
            if (Test-Path $path) { return $path }
        }
    }
    foreach ($c in @($env:ANDROID_HOME, "$env:LOCALAPPDATA\Android\Sdk")) {
        if ($c -and (Test-Path $c)) {
            # UTF-8 without BOM, forward slashes: Gradle reads it as is
            $text = 'sdk.dir=' + $c.Replace('\', '/') + "`n"
            [IO.File]::WriteAllText($local, $text, (New-Object Text.UTF8Encoding $false))
            return $c
        }
    }
    Fail 'Android SDK not found. Open Android Studio once, or tell Claude where the SDK is.'
}
