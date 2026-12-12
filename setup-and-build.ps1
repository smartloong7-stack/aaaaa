$ErrorActionPreference = 'Stop'
$toolsDir = "$env:LOCALAPPDATA\Android\Tools"
$sdkRoot = "$env:LOCALAPPDATA\Android\Sdk"
New-Item -ItemType Directory -Force -Path $toolsDir, "$sdkRoot\cmdline-tools" | Out-Null

# 1. JDK 17 (Amazon Corretto portable)
$existingJdk = Get-ChildItem "$toolsDir\jdk*17*", "C:\Program Files\Microsoft\jdk-17*" -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
if ($existingJdk) {
    $jdkHome = $existingJdk.FullName
} else {
    Write-Output "[1/4] Downloading Amazon Corretto JDK 17..."
    $jdkZip = "$env:TEMP\corretto17.zip"
    curl.exe -fSL --retry 3 -o $jdkZip "https://corretto.aws/downloads/latest/amazon-corretto-17-x64-windows-jdk.zip"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download JDK 17" }
    tar.exe -xf $jdkZip -C $toolsDir
    Remove-Item -Force $jdkZip -ErrorAction SilentlyContinue
    $jdkHome = (Get-ChildItem "$toolsDir\jdk*17*" -Directory | Select-Object -First 1).FullName
}

# 2. Android Command-line Tools
if (-not (Test-Path "$sdkRoot\cmdline-tools\latest\bin\sdkmanager.bat")) {
    Write-Output "[2/4] Downloading Android Command-line Tools..."
    $cmdZip = "$env:TEMP\cmdline-tools.zip"
    curl.exe -fSL --retry 3 -o $cmdZip "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download Android cmdline-tools" }
    $tmpDir = "$env:TEMP\cmdline-extract"
    if (Test-Path $tmpDir) { Remove-Item -Recurse -Force $tmpDir }
    New-Item -ItemType Directory -Force -Path $tmpDir | Out-Null
    tar.exe -xf $cmdZip -C $tmpDir
    Move-Item -Path "$tmpDir\cmdline-tools" -Destination "$sdkRoot\cmdline-tools\latest"
    Remove-Item -Force $cmdZip -ErrorAction SilentlyContinue
}

# 3. Gradle 8.9
$gradleBin = "$toolsDir\gradle-8.9\bin\gradle.bat"
if (-not (Test-Path $gradleBin)) {
    Write-Output "[3/4] Downloading Gradle 8.9..."
    $gradleZip = "$env:TEMP\gradle-8.9-bin.zip"
    curl.exe -fSL --retry 3 -o $gradleZip "https://mirrors.cloud.tencent.com/gradle/gradle-8.9-bin.zip"
    if ($LASTEXITCODE -ne 0) { throw "Failed to download Gradle 8.9" }
    tar.exe -xf $gradleZip -C $toolsDir
    Remove-Item -Force $gradleZip -ErrorAction SilentlyContinue
}

# 4. Android SDK 35 + Build APK
$env:JAVA_HOME = $jdkHome
$env:ANDROID_HOME = $sdkRoot
$env:PATH = "$jdkHome\bin;$sdkRoot\cmdline-tools\latest\bin;$env:PATH"

if (-not (Test-Path "$sdkRoot\platforms\android-35")) {
    Write-Output "[4/4] Installing Android SDK 35 & build-tools 35.0.0..."
    ("y`n" * 20) | & "$sdkRoot\cmdline-tools\latest\bin\sdkmanager.bat" --licenses | Out-Null
    & "$sdkRoot\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-35" "build-tools;35.0.0" "platform-tools"
    if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed" }
}

Push-Location $PSScriptRoot
try {
    & $gradleBin testDebugUnitTest assembleDebug
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Write-Output ""
    Write-Output "Build succeeded! APK path:"
    Write-Output "$PSScriptRoot\app\build\outputs\apk\debug\app-debug.apk"
} finally {
    Pop-Location
}
