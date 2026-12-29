# Windows / PowerShell, JDK 17, Android SDK 35 and Python 3.8+. First build fetches pinned dependencies.
param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$BuildTools,
    [string]$PlatformJar
)
$ErrorActionPreference = 'Stop'
if (!$Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (!$BuildTools) { $BuildTools = Join-Path $Sdk 'build-tools\35.0.0' }
if (!$PlatformJar) { $PlatformJar = Join-Path $Sdk 'platforms\android-35\android.jar' }
if ($env:JAVA_HOME) { $env:Path = "$env:JAVA_HOME\bin;$env:Path" }
function Assert-Success {
    if ($LASTEXITCODE -ne 0) { throw "Command failed with exit code $LASTEXITCODE" }
}
foreach ($tool in 'java','javac','jar','keytool') { Get-Command $tool -ErrorAction Stop | Out-Null }
foreach ($file in "$BuildTools\aapt2.exe","$BuildTools\zipalign.exe","$BuildTools\lib\d8.jar","$BuildTools\lib\apksigner.jar",$PlatformJar) {
    if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing $file" }
}
Push-Location $PSScriptRoot
$oldPass = $env:GLIDE_PASS
try {
    $work = "build\run-$([guid]::NewGuid().ToString('N'))"
    New-Item -ItemType Directory -Force "$work\classes","$work\dex","$work\tests" | Out-Null
    if (Get-Command py -ErrorAction SilentlyContinue) {
        py -3 tools\prepare_deps.py $work
    } else {
        python tools\prepare_deps.py $work
    }
    Assert-Success
    $deps = (Get-ChildItem "$work\deps" -Filter '*.jar' -File | Sort-Object FullName).FullName
    $sources = (Get-ChildItem src -Recurse -Filter '*.java' -File | Sort-Object FullName).FullName
    & "$BuildTools\aapt2.exe" compile --dir res -o "$work\res.zip"
    Assert-Success
    & "$BuildTools\aapt2.exe" link -I $PlatformJar --manifest AndroidManifest.xml -o "$work\base.apk" "$work\res.zip"
    Assert-Success
    javac -encoding UTF-8 --release 8 -classpath "$PlatformJar;$work\deps\*" -d "$work\classes" $sources
    Assert-Success
    $tests = Get-ChildItem tests -Filter '*Test.java' -File | Sort-Object Name
    $testSources = (Get-ChildItem tests -Filter '*.java' -File | Sort-Object Name).FullName
    javac -encoding UTF-8 --release 8 -classpath "$work\classes;$work\deps\*" -d "$work\tests" $testSources
    Assert-Success
    foreach ($test in $tests) {
        java -cp "$work\classes;$work\tests;$work\deps\*" "studio.glide.touch.$($test.BaseName)"
        Assert-Success
    }
    jar cf "$work\app.jar" -C "$work\classes" .
    Assert-Success
    java -cp "$BuildTools\lib\d8.jar" com.android.tools.r8.D8 --lib $PlatformJar --min-api 28 --output "$work\dex" "$work\app.jar" $deps
    Assert-Success
    jar uf "$work\base.apk" -C "$work\dex" . -C "$work\package" .
    Assert-Success
    & "$BuildTools\zipalign.exe" -f 4 "$work\base.apk" "$work\aligned.apk"
    Assert-Success

    # Use a private local signing identity. Neither file belongs in source control.
    $keyDir = Join-Path $PSScriptRoot '.build'
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $store = Join-Path $keyDir 'glide.p12'
    $passFile = Join-Path $keyDir 'key.pass'
    if (!(Test-Path $store)) {
        $env:GLIDE_PASS = [guid]::NewGuid().ToString('N')
        Set-Content -LiteralPath $passFile -Value $env:GLIDE_PASS -Encoding ascii
        keytool -genkeypair -keystore $store -alias glide -storepass:env GLIDE_PASS -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Glide local build"
        Assert-Success
    } else {
        $env:GLIDE_PASS = Get-Content -LiteralPath $passFile -ErrorAction Stop
    }
    java -jar "$BuildTools\lib\apksigner.jar" sign --ks $store --ks-pass env:GLIDE_PASS --out build\Glide.apk "$work\aligned.apk"
    Assert-Success
    java -jar "$BuildTools\lib\apksigner.jar" verify --verbose build\Glide.apk
    Assert-Success
    & "$BuildTools\zipalign.exe" -c 4 build\Glide.apk
    Assert-Success
    Get-FileHash build\Glide.apk
} finally {
    $env:GLIDE_PASS = $oldPass
    Pop-Location
}
