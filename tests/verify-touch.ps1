param([string]$Jdk="$env:USERPROFILE\.jdks\openjdk-26")
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$output=Join-Path $root 'build\touch-checks'
New-Item -ItemType Directory -Path $output -Force | Out-Null
$source=Join-Path $root 'app\src\main\java\cn\remoteminimal\mobile'
& "$Jdk\bin\javac.exe" --release 8 -encoding UTF-8 -d $output "$source\DesktopViewport.java" "$source\ScreenTouch.java" "$PSScriptRoot\ViewportChecks.java"
if($LASTEXITCODE){throw 'Touch checks compilation failed'}
& "$Jdk\bin\java.exe" -cp $output cn.remoteminimal.mobile.ViewportChecks
if($LASTEXITCODE){throw 'Touch checks failed'}
