param(
    [string]$Version = '1.0.0',
    [int]$VersionCode = 1
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$jdk = Join-Path $root 'tools\jdk'
$sdk = Join-Path $root 'tools\sdk'
$buildTools = Join-Path $sdk 'build-tools\34.0.0'
$androidJar = Join-Path $sdk 'platforms\android-34\android.jar'
$aapt2 = Join-Path $buildTools 'aapt2.exe'
$d8 = Join-Path $buildTools 'd8.bat'
$zipalign = Join-Path $buildTools 'zipalign.exe'
$apksigner = Join-Path $buildTools 'apksigner.bat'
$javac = Join-Path $jdk 'bin\javac.exe'
$keytool = Join-Path $jdk 'bin\keytool.exe'
$env:JAVA_HOME = $jdk
$env:Path = "$jdk\bin;$env:Path"

foreach ($tool in @($aapt2, $d8, $zipalign, $apksigner, $javac, $keytool, $androidJar)) {
    if (-not (Test-Path $tool)) {
        throw "Missing build tool: $tool"
    }
}

$build = Join-Path $root 'build'
$gen = Join-Path $build 'gen'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
$dist = Join-Path $root 'dist'
$keystoreDir = Join-Path $root 'keystore'
$keystore = Join-Path $keystoreDir 'qingbo-release.jks'
$resZip = Join-Path $build 'res.zip'
$unsignedApk = Join-Path $build 'base-unsigned.apk'
$withDexApk = Join-Path $build 'base-with-dex.apk'
$alignedApk = Join-Path $build 'base-aligned.apk'
$outApk = Join-Path $dist "Qingbo-$Version.apk"

if (Test-Path $build) {
    Remove-Item -Recurse -Force $build
}
New-Item -ItemType Directory -Path $build, $gen, $classes, $dex, $dist -Force | Out-Null

Write-Host '[1/7] Compiling resources with aapt2...'
& $aapt2 compile --dir 'app/res' -o 'build/res.zip'
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed ($LASTEXITCODE)" }

Write-Host '[2/7] Linking resources...'
& $aapt2 link -o 'build/base-unsigned.apk' -I 'tools/sdk/platforms/android-34/android.jar' `
    --manifest 'app/AndroidManifest.xml' --java 'build/gen' --auto-add-overlay 'build/res.zip'
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed ($LASTEXITCODE)" }

Write-Host '[3/7] Compiling Java...'
$sourceFiles = @()
$sourceFiles += Get-ChildItem -Path 'app\src' -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName.Substring($root.Length + 1) }
$sourceFiles += Get-ChildItem -Path 'build\gen' -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName.Substring($root.Length + 1) }
$sourceList = Join-Path $build 'sources.txt'
Set-Content -Path $sourceList -Value $sourceFiles -Encoding ascii
& $javac -encoding UTF-8 -source 8 -target 8 -Xlint:none `
    -bootclasspath 'tools/sdk/platforms/android-34/android.jar' `
    -d 'build/classes' '@build/sources.txt'
if ($LASTEXITCODE -ne 0) { throw "javac failed ($LASTEXITCODE)" }

Write-Host '[4/7] Converting to dex...'
$classFiles = Get-ChildItem -Path 'build\classes' -Recurse -Filter '*.class' |
    ForEach-Object { $_.FullName.Substring($root.Length + 1) }
& $d8 --release --min-api 23 --lib 'tools/sdk/platforms/android-34/android.jar' `
    --output 'build/dex' @classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed ($LASTEXITCODE)" }

Write-Host '[5/7] Adding dex to APK...'
Copy-Item $unsignedApk $withDexApk -Force
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($withDexApk,
    [System.IO.Compression.ZipArchiveMode]::Update)
try {
    Get-ChildItem -Path 'build\dex' -Filter '*.dex' | ForEach-Object {
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $_.FullName, $_.Name,
            [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {
    $zip.Dispose()
}

& $zipalign -f 4 $withDexApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw "zipalign failed ($LASTEXITCODE)" }

if (-not (Test-Path $keystore)) {
    Write-Host '[6/7] Generating signing key...'
    New-Item -ItemType Directory -Path $keystoreDir -Force | Out-Null
    & $keytool -genkeypair -keystore $keystore -alias qingbo -keyalg RSA `
        -keysize 2048 -validity 10000 -storepass qingbo123 -keypass qingbo123 `
        -dname 'CN=Qingbo, OU=Qingbo, O=Qingbo, L=Local, ST=Local, C=CN'
    if ($LASTEXITCODE -ne 0) { throw "keytool failed ($LASTEXITCODE)" }
} else {
    Write-Host '[6/7] Using existing signing key...'
}

Write-Host '[7/7] Signing APK...'
& $apksigner sign --ks $keystore --ks-key-alias qingbo `
    --ks-pass pass:qingbo123 --key-pass pass:qingbo123 `
    --out $outApk $alignedApk
if ($LASTEXITCODE -ne 0) { throw "apksigner failed ($LASTEXITCODE)" }

Write-Host ''
Write-Host 'Build OK:'
Write-Host "  APK: $outApk"
Write-Host ('  Size: {0:N0} bytes' -f (Get-Item $outApk).Length)
Write-Host ('  SHA256: {0}' -f (Get-FileHash $outApk -Algorithm SHA256).Hash)
