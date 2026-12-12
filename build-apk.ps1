$ErrorActionPreference = 'Stop'
$toolsDir = "$env:LOCALAPPDATA\Android\Tools"
$sdkRoot = "$env:LOCALAPPDATA\Android\Sdk"
$jdkHome = (Get-ChildItem "$toolsDir\jdk*17*", "C:\Program Files\Microsoft\jdk-17*" -Directory -ErrorAction SilentlyContinue | Select-Object -First 1).FullName
if (-not $jdkHome) { throw "JDK 17 not found in $toolsDir" }
$gradleBat = "$toolsDir\gradle-8.9\bin\gradle.bat"
if (-not (Test-Path $gradleBat)) { throw "Gradle 8.9 not found at $gradleBat" }

$env:JAVA_HOME = $jdkHome
$env:ANDROID_HOME = $sdkRoot
$env:PATH = "$jdkHome\bin;$sdkRoot\platform-tools;$env:PATH"

Push-Location $PSScriptRoot
try {
    & $gradleBat testDebugUnitTest assembleDebug
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Write-Output ""
    Write-Output "APK built successfully:"
    Write-Output "$PSScriptRoot\app\build\outputs\apk\debug\app-debug.apk"
} finally {
    Pop-Location
}
