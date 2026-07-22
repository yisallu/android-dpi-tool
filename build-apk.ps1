$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$sdk = Join-Path $root 'android-sdk'
$buildTools = Join-Path $sdk 'build-tools\35.0.0'
$androidJar = Join-Path $sdk 'platforms\android-35\android.jar'
$javaHome = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.18.8-hotspot'
$env:JAVA_HOME = $javaHome
$env:Path = "$javaHome\bin;$buildTools;$env:Path"

$out = Join-Path $root 'out'
$gen = Join-Path $out 'gen'
$classes = Join-Path $out 'classes'
$dex = Join-Path $out 'dex'
$unsigned = Join-Path $out 'dpi-tool-unsigned.apk'
$aligned = Join-Path $out 'dpi-tool-aligned.apk'
$finalApk = Join-Path $root 'dpi-tool.apk'
$friendlyApk = Join-Path $root 'DPI一键切换.apk'
$keystore = Join-Path $root 'debug.keystore'
$classesJar = Join-Path $out 'classes.jar'
$apiJar = Join-Path $root 'libs\api\classes.jar'
$providerJar = Join-Path $root 'libs\provider\classes.jar'
$aidlJar = Join-Path $root 'libs\aidl\classes.jar'
$sharedJar = Join-Path $root 'libs\shared\classes.jar'
$compileClasspath = "$androidJar;$apiJar;$providerJar;$aidlJar;$sharedJar"

Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $gen, $classes, $dex | Out-Null

& (Join-Path $buildTools 'aapt2.exe') compile --dir (Join-Path $root 'res') -o (Join-Path $out 'compiled.zip')
& (Join-Path $buildTools 'aapt2.exe') link `
  -I $androidJar `
  --manifest (Join-Path $root 'AndroidManifest.xml') `
  --java $gen `
  --min-sdk-version 23 `
  --target-sdk-version 28 `
  -o $unsigned `
  (Join-Path $out 'compiled.zip')

$sources = @()
$sources += Get-ChildItem -Recurse -Filter *.java (Join-Path $root 'src') | ForEach-Object FullName
$sources += Get-ChildItem -Recurse -Filter *.java $gen | ForEach-Object FullName
& (Join-Path $javaHome 'bin\javac.exe') -encoding UTF-8 -source 8 -target 8 -bootclasspath $androidJar -classpath $compileClasspath -d $classes @sources
& (Join-Path $javaHome 'bin\jar.exe') cf $classesJar -C $classes .
& (Join-Path $buildTools 'd8.bat') --lib $androidJar --min-api 23 --output $dex $classesJar $apiJar $providerJar $aidlJar $sharedJar
& (Join-Path $javaHome 'bin\jar.exe') uf $unsigned -C $dex classes.dex
& (Join-Path $buildTools 'zipalign.exe') -f 4 $unsigned $aligned

if (!(Test-Path $keystore)) {
  & (Join-Path $javaHome 'bin\keytool.exe') -genkeypair -v `
    -keystore $keystore `
    -storepass android `
    -keypass android `
    -alias androiddebugkey `
    -keyalg RSA `
    -keysize 2048 `
    -validity 10000 `
    -dname 'CN=Android Debug,O=Android,C=US'
}

& (Join-Path $buildTools 'apksigner.bat') sign `
  --ks $keystore `
  --ks-pass pass:android `
  --key-pass pass:android `
  --out $finalApk `
  $aligned
& (Join-Path $buildTools 'apksigner.bat') verify $finalApk
try {
  Copy-Item -Force $finalApk $friendlyApk
} catch {
  Write-Warning "Friendly Chinese APK copy skipped: $($_.Exception.Message)"
}

Write-Host "Built: $finalApk"
if (Test-Path $friendlyApk) {
  Write-Host "Copy:  $friendlyApk"
}
