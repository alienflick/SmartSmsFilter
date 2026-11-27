$ErrorActionPreference = "Stop"
$GradleVersion = "8.13"
$ToolsDir = Join-Path $PSScriptRoot ".tools"
$GradleHome = Join-Path $ToolsDir "gradle-$GradleVersion"
$GradleZip = Join-Path $ToolsDir "gradle-$GradleVersion-bin.zip"
$GradleExe = Join-Path $GradleHome "bin\gradle.bat"
$LocalEnvScript = "D:\Projects\AndroidAPPS\android-env.ps1"

if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT -and (Test-Path $LocalEnvScript)) {
    . $LocalEnvScript
}
if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
    throw "Set ANDROID_HOME to your Android SDK directory before building."
}
$GradleCmd = Get-Command gradle -ErrorAction SilentlyContinue
if ($GradleCmd) {
    & $GradleCmd.Source --no-daemon assembleDebug
} else {
    if (-not (Test-Path $GradleExe)) {
        New-Item -ItemType Directory -Force -Path $ToolsDir | Out-Null
        $Url = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"
        Write-Host "Downloading Gradle $GradleVersion..."
        Invoke-WebRequest -Uri $Url -OutFile $GradleZip
        Expand-Archive -Path $GradleZip -DestinationPath $ToolsDir -Force
    }
    & $GradleExe --no-daemon assembleDebug
}
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host ""
Write-Host "Build successful:"
Write-Host (Join-Path $PSScriptRoot "app\build\outputs\apk\debug\app-debug.apk")
