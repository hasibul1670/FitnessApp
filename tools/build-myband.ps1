[CmdletBinding()]
param(
    [string]$AndroidSdk = $env:ANDROID_HOME,
    [string]$Jdk = $env:JAVA_HOME,
    [string]$SigningDir = (Join-Path $env:LOCALAPPDATA 'MyBandPersonal/signing'),
    [switch]$SkipBuild,
    [switch]$ReleaseOnly
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$toolchain = Join-Path $env:LOCALAPPDATA 'MyBandToolchain'
if (!$AndroidSdk) { $AndroidSdk = Join-Path $toolchain 'sdk' }
if (!$Jdk) {
    $Jdk = (Get-ChildItem (Join-Path $toolchain 'jdk-21*') -Directory | Select-Object -First 1).FullName
}
$env:ANDROID_HOME = (Resolve-Path -LiteralPath $AndroidSdk).Path
$env:JAVA_HOME = (Resolve-Path -LiteralPath $Jdk).Path
$buildTools = Join-Path $env:ANDROID_HOME 'build-tools/37.0.0'
$apksigner = Join-Path $buildTools 'apksigner.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
foreach ($tool in @($apksigner, $zipalign, $keytool)) {
    if (!(Test-Path -LiteralPath $tool)) { throw "Required tool missing at $tool" }
}

function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE) { throw "$([IO.Path]::GetFileName($Program)) exited with code $LASTEXITCODE" }
}

Push-Location -LiteralPath $repo
try {
    if (!$SkipBuild) {
        $assemble = @(':app:assembleMainlineRelease')
        if (!$ReleaseOnly) { $assemble += ':app:assembleMainlineDebug' }
        Invoke-Checked './gradlew.bat' ($assemble + @('--console=plain', '--max-workers=6'))
    }

    if (!$ReleaseOnly) {
        $debugApk = (Resolve-Path -LiteralPath 'app/build/outputs/apk/mainline/debug/app-mainline-debug.apk').Path
    }
    $unsignedApk = (Resolve-Path -LiteralPath 'app/build/outputs/apk/mainline/release/app-mainline-release-unsigned.apk').Path
    $null = New-Item -ItemType Directory -Force -Path $SigningDir
    $keystore = Join-Path $SigningDir 'myband-personal-release.p12'
    $protectedPassword = Join-Path $SigningDir 'password.dpapi'
    $passwordFromEnvironment = [bool]$env:MYBAND_SIGNING_PASSWORD
    if (!$passwordFromEnvironment) {
        if (Test-Path -LiteralPath $protectedPassword) {
            $securePassword = Get-Content -LiteralPath $protectedPassword -Raw | ConvertTo-SecureString
            $env:MYBAND_SIGNING_PASSWORD = [System.Net.NetworkCredential]::new('', $securePassword).Password
        } elseif (Test-Path -LiteralPath $keystore) {
            throw 'Set MYBAND_SIGNING_PASSWORD to unlock the existing release keystore.'
        } else {
            $random = New-Object byte[] 32
            $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
            try { $rng.GetBytes($random) } finally { $rng.Dispose() }
            $env:MYBAND_SIGNING_PASSWORD = [Convert]::ToBase64String($random)
            [Array]::Clear($random, 0, $random.Length)
            $env:MYBAND_SIGNING_PASSWORD | ConvertTo-SecureString -AsPlainText -Force |
                ConvertFrom-SecureString | Set-Content -LiteralPath $protectedPassword -NoNewline
        }
    }

    if (!(Test-Path -LiteralPath $keystore)) {
        Invoke-Checked $keytool @('-genkeypair', '-storetype', 'PKCS12', '-keystore', $keystore,
            '-storepass:env', 'MYBAND_SIGNING_PASSWORD', '-alias', 'myband-personal',
            '-keyalg', 'RSA', '-keysize', '3072', '-validity', '10000', '-dname', 'CN=MyBand Personal')
    }

    $result = Join-Path $repo 'result'
    $null = New-Item -ItemType Directory -Force -Path $result
    $signedApk = Join-Path $result 'MyBand-Personal-v1.1.0.apk'
    $debugResult = Join-Path $result 'MyBand-Personal-Debug.apk'
    $aligned = Join-Path ([System.IO.Path]::GetTempPath()) ("myband-" + [Guid]::NewGuid() + ".apk")
    $signedTemp = Join-Path $result (".myband-" + [Guid]::NewGuid() + ".apk")
    try {
        Invoke-Checked $zipalign @('-P', '16', '-f', '4', $unsignedApk, $aligned)
        Invoke-Checked $apksigner @('sign', '--ks', $keystore, '--ks-key-alias', 'myband-personal',
            '--ks-pass', 'env:MYBAND_SIGNING_PASSWORD', '--v4-signing-enabled', 'false', '--out', $signedTemp, $aligned)
        Invoke-Checked $apksigner @('verify', '--verbose', '--print-certs', $signedTemp)
        Invoke-Checked $zipalign @('-c', '-P', '16', '4', $signedTemp)
        if (!$ReleaseOnly) {
            Invoke-Checked $apksigner @('verify', '--verbose', '--print-certs', $debugApk)
        }
        Move-Item -LiteralPath $signedTemp -Destination $signedApk -Force
        $artifacts = @($signedApk)
        if (!$ReleaseOnly) {
            Copy-Item -LiteralPath $debugApk -Destination $debugResult -Force
            $artifacts += $debugResult
        }
        Get-FileHash -Algorithm SHA256 -LiteralPath $artifacts |
            ForEach-Object { "$($_.Hash.ToLowerInvariant())  $([IO.Path]::GetFileName($_.Path))" } |
            Set-Content -LiteralPath (Join-Path $result 'SHA256SUMS.txt') -Encoding ascii
        Get-Item -LiteralPath $artifacts | Select-Object Name, Length, FullName
    } finally {
        foreach ($temp in @($aligned, $signedTemp)) {
            if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Force }
        }
    }
} finally {
    if (Test-Path Variable:passwordFromEnvironment) {
        if (!$passwordFromEnvironment) { Remove-Item Env:MYBAND_SIGNING_PASSWORD -ErrorAction SilentlyContinue }
    }
    Pop-Location
}
