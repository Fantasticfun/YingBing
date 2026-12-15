# PowerShell 7 / JDK 21. Test code and framework libraries stay outside the APK.
[CmdletBinding()]
param(
    [string]$Lib = '',
    [string]$BuildDir = '',
    [switch]$Fetch
)
$ErrorActionPreference='Stop'
$root=Split-Path (Split-Path $PSScriptRoot)
if (!$BuildDir){$BuildDir=Join-Path $root 'build'}
$last=Join-Path $BuildDir 'last-build.txt'
if (!(Test-Path -LiteralPath $last)) {throw 'Run build.ps1 before the Android tests.'}
$build=[IO.File]::ReadAllText($last).Trim()
$test=Join-Path $BuildDir 'android-tests'
if (!$Lib){$Lib=Join-Path $test 'lib'}
foreach($path in @($test,"$test/shots","$test/compiled/com/android/tools","$test/tmp",$Lib)){
    New-Item -ItemType Directory -Path $path -Force | Out-Null
}
$Lib=(Resolve-Path -LiteralPath $Lib).Path
if ($Fetch){
    # Fetch only the tools used by this optional test suite.
    $maven=(Get-Command mvn.cmd).Source
    $common=@('-B','-ntp','-f',"$PSScriptRoot/pom.xml","-DoutputDirectory=$Lib")
    & $maven @common 'org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies'
    if($LASTEXITCODE -ne 0){throw 'Maven dependency step failed'}
    foreach($v in @('14-robolectric-10818077','15-robolectric-13954326')){
        & $maven @common 'org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy' "-Dartifact=org.robolectric:android-all:$($v):jar"
        if($LASTEXITCODE -ne 0){throw 'Failed to fetch framework'}
    }
    $aars=@{
        'monitor'='androidx/test/monitor/1.8.0/monitor-1.8.0.aar'
        'espresso'='androidx/test/espresso/espresso-idling-resource/3.7.0/espresso-idling-resource-3.7.0.aar'
    }
    foreach ($name in $aars.Keys){
        $url='https://dl.google.com/dl/android/maven2/'+$aars[$name]
        Invoke-WebRequest -Uri $url -OutFile "$test/$name.aar"
        $zip=[IO.Compression.ZipFile]::OpenRead("$test/$name.aar")
        try{
            [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'),"$Lib/androidx-test-$name.jar",$true)
        } finally {$zip.Dispose()}
    }
}
$libs=@()
foreach($line in Get-Content -LiteralPath "$PSScriptRoot/libraries.sha256"){
    $digest,$name=$line -split '\s+',2
    $path=Join-Path $Lib $name
    if(!(Test-Path -LiteralPath $path)){throw "Missing $name. Use -Fetch to download the test libraries."}
    if((Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash -ne $digest){throw "Hash mismatch for $name"}
    $libs+=$path
}
$dest=Join-Path $test 'compiled'
$slash=$build.Replace('\','/')
@(
    "android_merged_manifest=$slash/AndroidManifest.xml"
    "android_resource_apk=$slash/base.apk"
    'android_custom_package=app.yingbing.pad'
) | Set-Content -LiteralPath "$dest/com/android/tools/test_config.properties" -Encoding utf8NoBOM
$cp=(@($dest,"$build/classes")+$libs) -join ';'
$tests=@(Get-ChildItem $PSScriptRoot -File -Filter '*Test.java' | ForEach-Object {$_.FullName})
& javac.exe '-J-Duser.language=en' -proc:none -encoding UTF-8 -classpath $cp -d $dest @tests
if ($LASTEXITCODE -ne 0){throw 'Test compile failed'}
$opts=@('-Duser.language=en','-Duser.country=US',"-Djava.io.tmpdir=$test/tmp",'-Drobolectric.usePreinstrumentedJars=false',
    '-Drobolectric.offline=true',"-Drobolectric.dependency.dir=$Lib","-Dshots=$test/shots",'-Djava.awt.headless=true',
    '-Xmx2304m','-cp',$cp,'org.junit.runner.JUnitCore',
    'app.yingbing.pad.SmokeTest','app.yingbing.pad.UiTest','app.yingbing.pad.GestureTest')
& java.exe @opts
if ($LASTEXITCODE -ne 0){throw 'One or more Android tests failed'}
