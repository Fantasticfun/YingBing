# Standalone, offline Android build. Uses JDK 17+ and the official Android SDK.
[CmdletBinding()]
param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$KeyDir = (Join-Path $PSScriptRoot '.signing'),
    [string]$OutDir = (Join-Path $PSScriptRoot 'build')
)
$ErrorActionPreference = 'Stop'
function Invoke-CheckedTool {
    param([string]$Program, [string[]]$Options)
    & $Program @Options
    if ($LASTEXITCODE -ne 0) { throw "$Program failed with exit code $LASTEXITCODE" }
}
if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
if (-not $Sdk) { throw 'Use -Sdk to specify Android SDK location.' }
$Sdk=(Resolve-Path -LiteralPath $Sdk).Path
$bt=Join-Path $Sdk 'build-tools/36.0.0'
$android=Join-Path $Sdk 'platforms/android-36/android.jar'
if (!(Test-Path -LiteralPath $android) -or !(Test-Path -LiteralPath "$bt/aapt2.exe")) {
    throw 'Install Android SDK Platform 36 and Build Tools 36.0.0 first.'
}
$main=Join-Path $PSScriptRoot 'app/src/main'
$job=Join-Path $OutDir ("run-"+[Guid]::NewGuid().ToString('N').Substring(0,10))
foreach($path in @($OutDir,$job,"$job/gen","$job/classes","$job/dex",$KeyDir)) {
    New-Item -ItemType Directory -Path $path -Force | Out-Null
}
$job=(Resolve-Path -LiteralPath $job).Path
$manifest=[IO.File]::ReadAllText("$main/AndroidManifest.xml")
$manifest=$manifest.Replace('<manifest xmlns:android=','<manifest package="app.yingbing.pad" xmlns:android=')
[IO.File]::WriteAllText("$job/AndroidManifest.xml",$manifest,[Text.UTF8Encoding]::new($false))
Invoke-CheckedTool "$bt/aapt2.exe" @('compile','--dir',"$main/res",'-o',"$job/res.zip")
Invoke-CheckedTool "$bt/aapt2.exe" @('link','-I',$android,'--manifest',"$job/AndroidManifest.xml",
    '--min-sdk-version','34','--target-sdk-version','36','--version-code','4','--version-name','1.0.3',
    '-A',"$main/assets",'--java',"$job/gen",'-o',"$job/base.apk","$job/res.zip")
$sourceFiles=@(Get-ChildItem -Path "$main/java","$job/gen" -Filter '*.java' -File -Recurse | Sort-Object FullName | ForEach-Object {$_.FullName})
Invoke-CheckedTool 'javac.exe' (@('-g:source,lines','-encoding','UTF-8','-Xlint:-options','-source','8','-target','8',
    '-bootclasspath',"$android;$bt/core-lambda-stubs.jar",'-d',"$job/classes")+$sourceFiles)
Invoke-CheckedTool 'jar.exe' @('--create','--file',"$job/classes.jar",'-C',"$job/classes",'.')
Invoke-CheckedTool 'java.exe' @('-cp',"$bt/lib/d8.jar",'com.android.tools.r8.D8','--release','--min-api','34',
    '--lib',$android,'--output',"$job/dex","$job/classes.jar")
Copy-Item -LiteralPath "$job/base.apk" -Destination "$job/unsigned.apk"
Invoke-CheckedTool 'jar.exe' @('--update','--file',"$job/unsigned.apk",'-C',"$job/dex",'classes.dex')
Invoke-CheckedTool "$bt/zipalign.exe" @('-f','4',"$job/unsigned.apk","$job/aligned.apk")
$key=Join-Path $KeyDir 'local.p12'
$secret=Join-Path $KeyDir 'local.pass'
if(!(Test-Path -LiteralPath $key) -and !(Test-Path -LiteralPath $secret)){
    $bytes=New-Object byte[] 32
    $rng=[System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {$rng.GetBytes($bytes)} finally {$rng.Dispose()}
    [IO.File]::WriteAllText([IO.Path]::GetFullPath($secret),[Convert]::ToBase64String($bytes),[Text.Encoding]::ASCII)
}
if(!(Test-Path -LiteralPath $secret)){throw 'Missing local signing secret. Use a new directory with -KeyDir.'}
if(!(Test-Path -LiteralPath $key)){
    Invoke-CheckedTool 'keytool.exe' @('-genkeypair','-keyalg','RSA','-keysize','3072','-sigalg','SHA256withRSA',
      '-validity','10000','-alias','pad','-keystore',$key,'-storetype','PKCS12','-storepass:file',$secret,
      '-dname','CN=YingBing Local Build, O=PadTouch')
}
$apk=Join-Path $OutDir 'YingBing-1.0.3.apk'
Invoke-CheckedTool 'java.exe' @('-jar',"$bt/lib/apksigner.jar",'sign','--ks',$key,'--ks-key-alias','pad',
    '--ks-pass',"file:$secret",'--v1-signing-enabled','false','--v2-signing-enabled','true',
    '--v3-signing-enabled','true','--v4-signing-enabled','false','--out',$apk,"$job/aligned.apk")
Invoke-CheckedTool 'java.exe' @('-jar',"$bt/lib/apksigner.jar",'verify','--verbose','--print-certs',$apk)
Invoke-CheckedTool "$bt/zipalign.exe" @('-c','4',$apk)
[IO.File]::WriteAllText([IO.Path]::GetFullPath((Join-Path $OutDir 'last-build.txt')),$job,[Text.UTF8Encoding]::new($false))
(Get-FileHash -LiteralPath $apk -Algorithm SHA256) | Format-List
Write-Host "APK  $apk"
