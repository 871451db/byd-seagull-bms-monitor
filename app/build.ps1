# Build com.bms.monitor APK without Gradle.
# Requirements: JDK 17, Android build-tools (aapt2 / d8 / zipalign / apksigner), android.jar (API 28+).
# Toolchain lookup: .\toolchain (jdk* , bt\android-14 , plat\android-13\android.jar) or env vars
#   JAVA_HOME / ANDROID_BUILD_TOOLS / ANDROID_PLATFORM_JAR.
param(
    [string]$Toolchain = (Join-Path $PSScriptRoot 'toolchain'),
    [string]$OutName = 'bms-monitor-v1.6.apk'
)
$ErrorActionPreference = 'Continue'
$root = $PSScriptRoot
Set-Location $root

$JAVA = $null
$cand = Get-ChildItem -Path $Toolchain -Directory -Filter 'jdk*' -ErrorAction SilentlyContinue | Select-Object -First 1
if ($cand) { $JAVA = $cand.FullName } elseif ($env:JAVA_HOME) { $JAVA = $env:JAVA_HOME }
$BT = $null
if (Test-Path (Join-Path $Toolchain 'bt\android-14\d8.bat')) { $BT = Join-Path $Toolchain 'bt\android-14' } elseif ($env:ANDROID_BUILD_TOOLS) { $BT = $env:ANDROID_BUILD_TOOLS }
$PLAT = $null
if (Test-Path (Join-Path $Toolchain 'plat\android-13\android.jar')) { $PLAT = Join-Path $Toolchain 'plat\android-13\android.jar' } elseif ($env:ANDROID_PLATFORM_JAR) { $PLAT = $env:ANDROID_PLATFORM_JAR }

if (-not $JAVA -or -not (Test-Path "$JAVA\bin\javac.exe")) { Write-Output 'JAVA not found: put a JDK 17 under .\toolchain\jdk* or set JAVA_HOME.'; exit 1 }
if (-not $BT -or -not (Test-Path "$BT\d8.bat")) { Write-Output 'build-tools not found: put build-tools 34 under .\toolchain\bt\android-14 or set ANDROID_BUILD_TOOLS.'; exit 1 }
if (-not $PLAT -or -not (Test-Path $PLAT)) { Write-Output 'android.jar not found: put the android-13 platform under .\toolchain\plat\android-13 or set ANDROID_PLATFORM_JAR.'; exit 1 }

$env:JAVA_HOME = $JAVA
$env:PATH = "$JAVA\bin;$env:PATH"

Remove-Item -Recurse -Force build\classes, build\dex, build\gen, build\res -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path build\classes, build\dex, build\gen, build\res, apk | Out-Null

$srcs = Get-ChildItem src\com\bms\monitor\*.java | ForEach-Object { $_.FullName }
& "$JAVA\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $PLAT -d build\classes @srcs 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Output 'JAVAC FAILED'; & "$JAVA\bin\javac.exe" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $PLAT -d build\classes @srcs 2>&1 | Select-Object -First 12; exit 1 }

$cls = Get-ChildItem build\classes\com\bms\monitor\*.class | ForEach-Object { $_.FullName }
& "$BT\d8.bat" --release --lib $PLAT --min-api 26 --output build\dex @cls 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Output 'D8 FAILED'; exit 1 }

& "$BT\aapt2.exe" compile --dir res -o build\res\compiled.zip 2>&1 | Out-Null
& "$BT\aapt2.exe" link -o build\base.apk -I $PLAT --manifest AndroidManifest.xml build\res\compiled.zip --java build\gen 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Output 'AAPT2 FAILED'; exit 1 }

python -c "import zipfile,shutil; shutil.copyfile('build/base.apk','build/unsigned.apk'); z=zipfile.ZipFile('build/unsigned.apk','a',zipfile.ZIP_DEFLATED); z.write('build/dex/classes.dex','classes.dex'); z.close()"
& "$BT\zipalign.exe" -f 4 build\unsigned.apk build\aligned.apk 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Output 'ZIPALIGN FAILED'; exit 1 }
& "$BT\apksigner.bat" sign --ks bms.keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias bms --out "apk\$OutName" build\aligned.apk 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { Write-Output 'APKSIGNER FAILED'; exit 1 }
Write-Output ("BUILD OK: {0} bytes -> apk\{1}" -f (Get-Item "apk\$OutName").Length, $OutName)
