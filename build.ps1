param([switch]$Tests,[switch]$OnlyTests,[string]$OtaFixture,[string]$Sdk=$env:ANDROID_HOME)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if (!$Sdk) { $Sdk="$HOME/Android" }
if (!$env:JAVA_HOME) { $env:JAVA_HOME="$Sdk/jdk17" }
$env:Path="$env:JAVA_HOME/bin;$Sdk/build-tools/36.0.0;$env:Path"
$android="$Sdk/platforms/android-36/android.jar"
function Invoke-BuildStep($exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) {throw "$exe gaf foutcode $LASTEXITCODE"}
}
# Refuse changed or additional executable dependencies before compiling or signing.
$locked = @{}
foreach ($line in Get-Content -LiteralPath 'dependencies.sha256') {
    if ($line -cnotmatch '^([0-9a-f]{64})  ((libs|jniLibs|install)/[0-9A-Za-z._/-]+)$' -or $locked.ContainsKey($Matches[2])) {
        throw 'Ongeldige lijst met afhankelijkheden'
    }
    $locked[$Matches[2]] = $Matches[1]
}
foreach ($file in Get-ChildItem -LiteralPath libs,jniLibs,install -Recurse -File) {
    if ($file.Extension -notin '.jar','.so','.whl') { continue }
    $relative = $file.FullName.Substring($PSScriptRoot.Length + 1).Replace('\','/')
    if (!$locked.ContainsKey($relative) -or $locked[$relative] -ne (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash) {
        throw "Onbekende of gewijzigde afhankelijkheid: $relative"
    }
    $locked.Remove($relative)
}
if ($locked.Count) { throw 'Ontbrekende afhankelijkheid' }
$keys="$env:LOCALAPPDATA/DuoDeckSigning"
New-Item -ItemType Directory -Force $keys,build,dist | Out-Null
if (!(Test-Path "$keys/release.jks")) {
    $bytes = New-Object byte[] 36
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $password=[Convert]::ToBase64String($bytes)
    ConvertTo-SecureString $password -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$keys/local.dpapi"
    $env:DECK_PASS=$password
    try {
        Invoke-BuildStep keytool -genkeypair -keystore "$keys/release.jks" -alias duodeck "-storepass:env" DECK_PASS "-keypass:env" DECK_PASS -keyalg RSA -keysize 3072 -dname "CN=DuoDeck Personal" -validity 12000 -storetype PKCS12
    } finally { Remove-Item Env:DECK_PASS -ErrorAction SilentlyContinue }
}
$secret=Get-Content "$keys/local.dpapi" | ConvertTo-SecureString
try {
    foreach ($id in $(if ($OnlyTests) {'Tests'} elseif ($Tests) {'DuoShop','Tests'} else {'DuoShop'})) {
        $b="build/$id"
        if(Test-Path $b){
            $path=(Resolve-Path $b).Path
            if ($path -ne (Join-Path $PSScriptRoot "build\$id")) {throw "Ongeldig bouwpad"}
            Remove-Item -LiteralPath $path -Recurse -Force
        }
        New-Item -ItemType Directory "$b/classes","$b/dex" -Force | Out-Null
        $cp=$android
        $libJars=@()
        if (Test-Path "libs") {
            $libJars = @(Get-ChildItem "libs" -Filter *.jar | ForEach-Object { $_.FullName })
            if ($libJars.Count -gt 0) { $cp += ";" + ($libJars -join ";") }
        }
        if($id -eq 'DuoShop'){
            Invoke-BuildStep aapt2 compile --dir res -o "$b/res.zip"
            New-Item -ItemType Directory -Force "$b/generated" | Out-Null
            Invoke-BuildStep aapt2 link -I $android --manifest AndroidManifest.xml --java "$b/generated" -A assets -0 .ogg -0 .wav -o "$b/base.apk" "$b/res.zip"
            $java=Get-ChildItem -LiteralPath src,"$b/generated" -Recurse -Filter *.java
        }else{
            if($OtaFixture){
                New-Item -ItemType Directory "$b/fixtures" -Force|Out-Null
                Copy-Item -LiteralPath $OtaFixture -Destination "$b/fixtures/upgrade.apk"
                Invoke-BuildStep aapt2 link -I $android --manifest tests/AndroidManifest.xml -A "$b/fixtures" -o "$b/base.apk"
            }else{
                Invoke-BuildStep aapt2 link -I $android --manifest tests/AndroidManifest.xml -o "$b/base.apk"
            }
            $java=Get-ChildItem tests -Filter *.java
            $cp+=";build/DuoShop/classes"
        }
        Invoke-BuildStep javac -encoding UTF-8 --release 11 -classpath "$cp" -d "$b/classes" $java.FullName
        Invoke-BuildStep jar cf "$b/code.jar" -C "$b/classes" .
        $d8Inputs = @("$b/code.jar")
        if ($id -eq 'DuoShop' -and $libJars.Count -gt 0) { $d8Inputs += $libJars }
        Invoke-BuildStep d8 --release --min-api 30 --lib $android --output "$b/dex" @d8Inputs
        Invoke-BuildStep jar uf "$b/base.apk" -C "$b/dex" .
        # Normalize Windows aapt2 subdirectory backslashes AND bundle 16 KiB-aligned native .so libraries (ZIP_STORED)
        if ($id -eq 'DuoShop' -and (Test-Path "jniLibs")) {
            Invoke-BuildStep python -I -B -c "import os, pathlib, zipfile; src=r'$b/base.apk'; tmp=src+'.norm'; zout=zipfile.ZipFile(tmp,'w'); zin=zipfile.ZipFile(src,'r'); [zout.writestr(zipfile.ZipInfo(i.filename.replace(chr(92),'/'), i.date_time), zin.read(i.filename), compress_type=i.compress_type) for i in zin.infolist()]; zin.close(); [zout.writestr(zipfile.ZipInfo('lib/' + p.relative_to('jniLibs').as_posix()), p.read_bytes(), compress_type=zipfile.ZIP_STORED) for p in sorted(pathlib.Path('jniLibs').rglob('*.so'))]; zout.close(); os.replace(tmp, src)"
        } else {
            Invoke-BuildStep python -I -B -c "import os, zipfile; src=r'$b/base.apk'; tmp=src+'.norm'; zout=zipfile.ZipFile(tmp,'w'); zin=zipfile.ZipFile(src,'r'); [zout.writestr(zipfile.ZipInfo(i.filename.replace(chr(92),'/'), i.date_time), zin.read(i.filename), compress_type=i.compress_type) for i in zin.infolist()]; zin.close(); zout.close(); os.replace(tmp, src)"
        }
        Invoke-BuildStep zipalign -f -P 16 4 "$b/base.apk" "$b/unsigned.apk"
        # Only the signing child process should inherit the short-lived secret.
        try {
            $env:DECK_PASS=[Net.NetworkCredential]::new('', $secret).Password
            Invoke-BuildStep apksigner sign --ks "$keys/release.jks" --ks-pass env:DECK_PASS --v4-signing-enabled false --out "dist/$id.apk" "$b/unsigned.apk"
        } finally { Remove-Item Env:DECK_PASS -ErrorAction SilentlyContinue }
        Invoke-BuildStep apksigner verify --verbose --print-certs "dist/$id.apk"
        $digest = Get-FileHash -Algorithm SHA256 "dist/$id.apk"
        if ($id -eq 'DuoShop') {
            $line = $digest.Hash.ToLowerInvariant() + "  DuoShop.apk" + [char]10
            [IO.File]::WriteAllText((Join-Path $PSScriptRoot 'dist/DuoShop.apk.sha256'), $line, [Text.Encoding]::ASCII)
        }
        $digest
    }
} finally { $secret.Dispose() }

