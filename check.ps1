# JDK-only deterministic checks. Run in PowerShell on Windows.
$ErrorActionPreference='Stop'
$src=Join-Path $PSScriptRoot 'app/src/main/java/app/yingbing/pad'
$out=Join-Path $PSScriptRoot 'build/check'
New-Item -ItemType Directory -Path $out -Force | Out-Null
& javac.exe -encoding UTF-8 -d $out "$src/Layout.java" "$src/Dock.java" "$src/PadState.java" "$src/Router.java" "$PSScriptRoot/checks/CoreCheck.java"
if ($LASTEXITCODE -ne 0){throw 'Check compilation failed'}
& java.exe -cp $out app.yingbing.pad.CoreCheck
if ($LASTEXITCODE -ne 0){throw 'Check failed'}
