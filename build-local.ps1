param([switch]$Verify)
$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$tempRoot = Join-Path $project 'Temp'
$toolRoot = Join-Path $tempRoot 'Toolchain'
$signing = Join-Path $tempRoot 'signing'
$null = New-Item -ItemType Directory -Force -Path $tempRoot,$signing
$env:TEMP = $tempRoot
$env:TMP = $tempRoot
$env:GRADLE_USER_HOME = Join-Path $tempRoot 'gradle-home'
$env:ANDROID_USER_HOME = Join-Path $tempRoot 'android-home'
$env:ANDROID_AVD_HOME = Join-Path $tempRoot 'android-avd'

$localJdk = Get-ChildItem -LiteralPath $toolRoot -Directory -Filter '*jdk17*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($localJdk) { $env:JAVA_HOME = $localJdk.FullName }
if (!$env:JAVA_HOME -or !(Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\keytool.exe'))) {
    throw 'Set JAVA_HOME to a JDK 17 installation.'
}
$localSdk = Join-Path $toolRoot 'sdk'
if (Test-Path -LiteralPath (Join-Path $localSdk 'platforms\android-36\android.jar')) { $env:ANDROID_HOME = $localSdk }
if (!$env:ANDROID_HOME -or !(Test-Path -LiteralPath (Join-Path $env:ANDROID_HOME 'platforms\android-36\android.jar'))) {
    throw 'Set ANDROID_HOME to an SDK with Android 36 and Build Tools 35.0.0.'
}
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:JAVA_TOOL_OPTIONS = "-XX:-UsePerfData -Djava.io.tmpdir=""$tempRoot"" -Duser.home=""$tempRoot"""

$engine = Join-Path $project 'app\src\main\res\raw\ytdlp'
$engineHash = '64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf'
if (!(Test-Path -LiteralPath $engine) -or (Get-FileHash -LiteralPath $engine).Hash -ne $engineHash) {
    $download = Join-Path $tempRoot 'yt-dlp-2026.12.12'
    & curl.exe -fL --retry 2 -o $download 'https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp'
    if ($LASTEXITCODE -or (Get-FileHash -LiteralPath $download).Hash -ne $engineHash) {
        throw 'Could not verify the official yt-dlp asset.'
    }
    $null = New-Item -ItemType Directory -Force -Path (Split-Path -Parent $engine)
    Copy-Item -LiteralPath $download -Destination $engine
}

$keyFile = Join-Path $signing 'debug.keystore'
if (!(Test-Path -LiteralPath $keyFile)) {
    & (Join-Path $env:JAVA_HOME 'bin\keytool.exe') -genkeypair -keystore $keyFile -storepass android -keypass android -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -keysize 2048 -validity 10000
    if ($LASTEXITCODE) { throw "Unable to create debug key: $LASTEXITCODE" }
}

$proxyArgs = @()
if ($env:HTTPS_PROXY) {
    $proxy = [uri]$env:HTTPS_PROXY
    $proxyArgs += "-Dhttps.proxyHost=$($proxy.Host)", "-Dhttps.proxyPort=$($proxy.Port)"
}
if ($env:HTTP_PROXY) {
    $proxy = [uri]$env:HTTP_PROXY
    $proxyArgs += "-Dhttp.proxyHost=$($proxy.Host)", "-Dhttp.proxyPort=$($proxy.Port)"
}

$gradleTasks = @(':app:assembleDebug')
if ($Verify) { $gradleTasks += ':app:testDebugUnitTest', ':app:lintDebug' }
$gradle = Join-Path $toolRoot 'gradle-8.13\bin\gradle.bat'
if (!(Test-Path -LiteralPath $gradle)) { $gradle = Join-Path $project 'gradlew.bat' }
Push-Location -LiteralPath $project
try {
    & $gradle --no-daemon --console=plain --project-cache-dir (Join-Path $tempRoot 'project-cache') @proxyArgs @gradleTasks
    if ($LASTEXITCODE) { throw "Gradle failed: $LASTEXITCODE" }
    $artifact = Join-Path $project 'Temp\build\app\outputs\apk\debug\app-debug.apk'
    $distribution = Join-Path $project 'dist'
    $null = New-Item -ItemType Directory -Path $distribution -Force
    Copy-Item -LiteralPath $artifact -Destination (Join-Path $distribution 'LinkVideo-debug.apk')
    Write-Output (Join-Path $distribution 'LinkVideo-debug.apk')
} finally {
    Pop-Location
}
