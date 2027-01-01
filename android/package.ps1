[CmdletBinding()]
param([string]$Destination, [switch]$IncludeBundle)
$ErrorActionPreference = "Stop"
if (!$Destination) { $Destination = Join-Path (Split-Path -Parent $PSScriptRoot) "release" }
$Destination = [IO.Path]::GetFullPath($Destination)
$homeDir = Join-Path $env:LOCALAPPDATA "EncoBuild"
$jdk = Get-ChildItem -LiteralPath $homeDir -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
$keys = Join-Path $homeDir "signing"
New-Item -ItemType Directory -Force $keys,$Destination | Out-Null
$env:ENCO_KEYSTORE = Join-Path $keys "enco.p12"
$file = Join-Path $keys "credential.dpapi"
if (!(Test-Path -LiteralPath $file)) {
    if (Test-Path -LiteralPath $env:ENCO_KEYSTORE) { throw "Restore the matching signing credential." }
    $bytes = New-Object byte[] 32
    $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
    $generator.GetBytes($bytes)
    $generator.Dispose()
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -LiteralPath $file
}
$secret = Get-Content -LiteralPath $file | ConvertTo-SecureString
$env:ENCO_KEY = [System.Net.NetworkCredential]::new("", $secret).Password
Push-Location $PSScriptRoot
try {
    if (!(Test-Path -LiteralPath $env:ENCO_KEYSTORE)) {
        & keytool.exe -genkeypair -alias enco -keystore $env:ENCO_KEYSTORE -storetype PKCS12 -storepass:env ENCO_KEY -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Enco Pod Personal"
        if ($LASTEXITCODE) { throw "Signing key creation failed" }
    }
    $gradle = Join-Path $homeDir "gradle-8.11.1\bin\gradle.bat"
    if (!(Test-Path $gradle)) { $gradle = "$PSScriptRoot\gradlew.bat" }
    # Both outputs must use the same restricted-permission release manifest.
    $tasks = @("assembleRelease")
    if ($IncludeBundle) { $tasks += "bundleRelease" }
    & $gradle --console=plain @tasks
    if ($LASTEXITCODE) { throw "Android build failed" }
    $apk = "$PSScriptRoot\app\build\outputs\apk\release\app-release.apk"
    & "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --verbose --print-certs $apk
    if ($LASTEXITCODE) { throw "APK signature verification failed" }
    $manifest = & "$env:ANDROID_HOME\build-tools\35.0.0\aapt.exe" dump xmltree $apk AndroidManifest.xml
    if ($LASTEXITCODE -ne 0 -or !$manifest) { throw "Cannot inspect release manifest" }
    if ($manifest -match 'BIND_NOTIFICATION_LISTENER_SERVICE|NotificationListenerService|BIND_ACCESSIBILITY_SERVICE|android.permission.(READ_SMS|RECEIVE_SMS)') {
        throw "Direct APK must not request access to other notifications, accessibility services or SMS."
    }
    if ($IncludeBundle) {
        $bundle = "$PSScriptRoot\app\build\outputs\bundle\release\app-release.aab"
        $verification = & jarsigner.exe -verify $bundle
        if ($LASTEXITCODE -or !($verification -match 'jar verified\.')) { throw "App Bundle signature verification failed" }
        Copy-Item -LiteralPath $bundle -Destination (Join-Path $Destination "Enco-Pod.aab")
    }
    Copy-Item -LiteralPath $apk -Destination (Join-Path $Destination "Enco-Pod.apk")
} finally {
    Pop-Location
    Remove-Item Env:ENCO_KEY,Env:ENCO_KEYSTORE -ErrorAction SilentlyContinue
}
