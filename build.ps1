$ErrorActionPreference = "Stop"

$ProjectName = "MiPad5ColorSet"
$AndroidPlatform = "android-35"
$BuildToolsVersion = "35.0.0"
$BuildToolsPackageName = "build-tools_r35_windows.zip"
$PlatformPackageName = "platform-35_r02.zip"
$JdkPackageName = "microsoft-jdk-17.0.15-windows-x64.zip"
$JdkDownloadUrl = "https://aka.ms/download-jdk/microsoft-jdk-17.0.15-windows-x64.zip"
$PlatformDownloadUrl = "https://redirector.gvt1.com/edgedl/android/repository/platform-35_r02.zip"
$BuildToolsDownloadUrl = "https://redirector.gvt1.com/edgedl/android/repository/build-tools_r35_windows.zip"

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$LocalDevRoot = Join-Path $Root "dev"
$LocalJavaRoot = Join-Path $LocalDevRoot "jdk17"
$LocalSdkRoot = Join-Path $LocalDevRoot "android-sdk"
$DownloadsRoot = Join-Path $LocalDevRoot "downloads"
$AppRoot = Join-Path $Root "app\src\main"
$Out = Join-Path $Root "build"
$ResZip = Join-Path $Out "compiled-res.zip"
$Generated = Join-Path $Out "generated"
$Classes = Join-Path $Out "classes"
$Dex = Join-Path $Out "dex"
$UnsignedApk = Join-Path $Out "$ProjectName-unsigned.apk"
$AlignedApk = Join-Path $Out "$ProjectName-aligned.apk"
$SignedApk = Join-Path $Out "$ProjectName-debug.apk"
$Keystore = Join-Path $LocalDevRoot "debug.keystore"
$ClassesJar = Join-Path $Out "classes.jar"

function Invoke-Checked {
    $Command = $args[0]
    $CommandArgs = @()
    if ($args.Count -gt 1) {
        $CommandArgs = $args[1..($args.Count - 1)]
    }
    & $Command @CommandArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed: $($args -join ' ')"
    }
}

function Ensure-Directory {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path
    )

    if (-not (Test-Path -LiteralPath $Path)) {
        New-Item -ItemType Directory -Force -Path $Path | Out-Null
    }
}

function Download-File {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Url,
        [Parameter(Mandatory = $true)]
        [string]$Destination
    )

    if (Test-Path -LiteralPath $Destination) {
        return
    }

    Ensure-Directory -Path (Split-Path -Parent $Destination)
    Write-Host "Downloading $Url"
    Invoke-WebRequest -Uri $Url -OutFile $Destination
}

function Find-JavaHome {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SearchRoot
    )

    if (-not (Test-Path -LiteralPath $SearchRoot)) {
        return $null
    }

    if (Test-Path -LiteralPath (Join-Path $SearchRoot "bin\javac.exe")) {
        return $SearchRoot
    }

    $candidate = Get-ChildItem -Path $SearchRoot -Directory -Recurse -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "bin\javac.exe") } |
        Select-Object -First 1

    if ($null -ne $candidate) {
        return $candidate.FullName
    }

    return $null
}

function Ensure-JavaHome {
    $envJavaHome = $env:JAVA_HOME
    if ($envJavaHome -and (Test-Path -LiteralPath (Join-Path $envJavaHome "bin\javac.exe"))) {
        return $envJavaHome
    }

    $localJavaHome = Find-JavaHome -SearchRoot $LocalJavaRoot
    if ($localJavaHome) {
        return $localJavaHome
    }

    $zipPath = Join-Path $DownloadsRoot $JdkPackageName
    Download-File -Url $JdkDownloadUrl -Destination $zipPath
    Ensure-Directory -Path $LocalJavaRoot
    Expand-Archive -Path $zipPath -DestinationPath $LocalJavaRoot -Force

    $localJavaHome = Find-JavaHome -SearchRoot $LocalJavaRoot
    if ($localJavaHome) {
        return $localJavaHome
    }

    throw "Unable to resolve JAVA_HOME after downloading JDK."
}

function Find-BuildToolsDir {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SdkRoot
    )

    $primary = Join-Path $SdkRoot "build-tools\$BuildToolsVersion"
    if (Test-Path -LiteralPath (Join-Path $primary "aapt2.exe")) {
        return $primary
    }

    $candidate = Get-ChildItem -Path (Join-Path $SdkRoot "build-tools") -Directory -Recurse -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName "aapt2.exe") } |
        Select-Object -First 1

    if ($null -ne $candidate) {
        return $candidate.FullName
    }

    return $null
}

function Find-PlatformJar {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SdkRoot
    )

    $primary = Join-Path $SdkRoot "platforms\$AndroidPlatform\android.jar"
    if (Test-Path -LiteralPath $primary) {
        return $primary
    }

    $candidate = Get-ChildItem -Path (Join-Path $SdkRoot "platforms") -File -Recurse -Filter android.jar -ErrorAction SilentlyContinue |
        Select-Object -First 1

    if ($null -ne $candidate) {
        return $candidate.FullName
    }

    return $null
}

function Test-AndroidSdkLayout {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SdkRoot
    )

    $platformJar = Find-PlatformJar -SdkRoot $SdkRoot
    $buildToolsDir = Find-BuildToolsDir -SdkRoot $SdkRoot
    return (Test-Path -LiteralPath $platformJar) -and $buildToolsDir
}

function Ensure-AndroidSdk {
    $sdkCandidates = @($env:ANDROID_SDK_ROOT, $env:ANDROID_HOME, $LocalSdkRoot) | Where-Object { $_ }
    foreach ($candidate in $sdkCandidates) {
        if (Test-AndroidSdkLayout -SdkRoot $candidate) {
            return $candidate
        }
    }

    Ensure-Directory -Path $LocalSdkRoot

    $platformZip = Join-Path $DownloadsRoot $PlatformPackageName
    $buildToolsZip = Join-Path $DownloadsRoot $BuildToolsPackageName
    Download-File -Url $PlatformDownloadUrl -Destination $platformZip
    Download-File -Url $BuildToolsDownloadUrl -Destination $buildToolsZip

    $platformDestination = Join-Path $LocalSdkRoot "platforms\$AndroidPlatform"
    $buildToolsDestination = Join-Path $LocalSdkRoot "build-tools\$BuildToolsVersion"

    Ensure-Directory -Path $platformDestination
    Ensure-Directory -Path $buildToolsDestination
    Expand-Archive -Path $platformZip -DestinationPath $platformDestination -Force
    Expand-Archive -Path $buildToolsZip -DestinationPath $buildToolsDestination -Force

    if (Test-AndroidSdkLayout -SdkRoot $LocalSdkRoot) {
        return $LocalSdkRoot
    }

    throw "Unable to resolve ANDROID_SDK_ROOT after downloading SDK packages."
}

$JavaHome = Ensure-JavaHome
$SdkRoot = Ensure-AndroidSdk
$BuildTools = Find-BuildToolsDir -SdkRoot $SdkRoot
$PlatformJar = Find-PlatformJar -SdkRoot $SdkRoot

if (-not $BuildTools) {
    throw "Unable to locate Android build-tools."
}

if (-not (Test-Path -LiteralPath $PlatformJar)) {
    throw "Unable to locate Android platform jar: $PlatformJar"
}

$env:JAVA_HOME = $JavaHome
$env:ANDROID_SDK_ROOT = $SdkRoot
$env:Path = "$JavaHome\bin;$BuildTools;$env:Path"

Ensure-Directory -Path $Out
Ensure-Directory -Path $Generated
Ensure-Directory -Path $Classes
Ensure-Directory -Path $Dex

Invoke-Checked "$BuildTools\aapt2.exe" compile --dir (Join-Path $AppRoot "res") -o $ResZip
Invoke-Checked "$BuildTools\aapt2.exe" link `
    -o $UnsignedApk `
    -I $PlatformJar `
    --manifest (Join-Path $AppRoot "AndroidManifest.xml") `
    --java $Generated `
    --min-sdk-version 23 `
    --target-sdk-version 35 `
    --auto-add-overlay `
    $ResZip

$JavaFiles = @()
$JavaFiles += Get-ChildItem -Recurse -Filter *.java (Join-Path $AppRoot "java") | ForEach-Object { $_.FullName }
$JavaFiles += Get-ChildItem -Recurse -Filter *.java $Generated | ForEach-Object { $_.FullName }
Invoke-Checked "$JavaHome\bin\javac.exe" -source 8 -target 8 -encoding UTF-8 -classpath $PlatformJar -d $Classes $JavaFiles

if (Test-Path -LiteralPath $ClassesJar) {
    Remove-Item -LiteralPath $ClassesJar -Force
}
Invoke-Checked "$JavaHome\bin\jar.exe" cf $ClassesJar -C $Classes .
Invoke-Checked "$BuildTools\d8.bat" --min-api 23 --lib $PlatformJar --output $Dex $ClassesJar
Invoke-Checked "$JavaHome\bin\jar.exe" uf $UnsignedApk -C $Dex classes.dex
Invoke-Checked "$BuildTools\zipalign.exe" -f 4 $UnsignedApk $AlignedApk

if (-not (Test-Path -LiteralPath $Keystore)) {
    Ensure-Directory -Path (Split-Path -Parent $Keystore)
    Invoke-Checked "$JavaHome\bin\keytool.exe" -genkeypair `
        -keystore $Keystore `
        -storepass android `
        -keypass android `
        -alias androiddebugkey `
        -keyalg RSA `
        -keysize 2048 `
        -validity 10000 `
        -dname "CN=Android Debug,O=MiPadColorSet,C=CN"
}

Invoke-Checked "$BuildTools\apksigner.bat" sign `
    --ks $Keystore `
    --ks-pass pass:android `
    --key-pass pass:android `
    --out $SignedApk `
    $AlignedApk
Invoke-Checked "$BuildTools\apksigner.bat" verify --verbose $SignedApk

Write-Host "JAVA_HOME: $JavaHome"
Write-Host "ANDROID_SDK_ROOT: $SdkRoot"
Write-Host "APK: $SignedApk"
