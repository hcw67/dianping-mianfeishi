$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoToolsRoot = Join-Path (Split-Path -Parent $projectRoot) 'android-build-tools'
$defaultSdkRoot = Join-Path $repoToolsRoot 'android-sdk'
$defaultGradle = Join-Path $repoToolsRoot 'gradle-8.7\bin\gradle.bat'

$sdkRoot = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $defaultSdkRoot }
$gradle = if ($env:GRADLE_BIN) { $env:GRADLE_BIN } elseif (Test-Path $defaultGradle) { $defaultGradle } else { 'gradle' }

$env:ANDROID_SDK_ROOT = $sdkRoot
$env:ANDROID_HOME = $sdkRoot

& $gradle -p $projectRoot assembleDebug
