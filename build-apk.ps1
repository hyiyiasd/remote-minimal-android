param(
    [string]$Jdk = "$env:USERPROFILE\.jdks\openjdk-26",
    [string]$Output = "$PSScriptRoot\dist\RemoteMinimal-Android.apk"
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$sdk = Join-Path $root '.tools'
$tools = Join-Path $sdk 'android-15'
$platform = Join-Path $sdk 'android-35\android.jar'
if (!(Test-Path -LiteralPath $platform) -or !(Test-Path -LiteralPath "$tools\aapt2.exe")) {
    New-Item -ItemType Directory -Path $sdk -Force | Out-Null
    foreach ($file in @('build-tools_r35_windows.zip','platform-35_r02.zip')) {
        Invoke-WebRequest -Uri "https://dl.google.com/android/repository/$file" -OutFile (Join-Path $sdk $file)
        Expand-Archive -LiteralPath (Join-Path $sdk $file) -DestinationPath $sdk -Force
    }
}
if (!(Test-Path -LiteralPath "$Jdk\bin\javac.exe")) { throw 'Pass -Jdk with a JDK 17 or later directory.' }
$build = Join-Path $root 'build'
$classes = Join-Path $build 'classes'
$dex = Join-Path $build 'dex'
New-Item -ItemType Directory -Path $build,$classes,$dex -Force | Out-Null
$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$env:Path"
function Run-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed with $LASTEXITCODE" }
}
$main = Join-Path $root 'app\src\main'
Run-Checked "$tools\aapt2.exe" @('compile','--dir',"$main\res",'-o',"$build\resources.zip")
Run-Checked "$tools\aapt2.exe" @('link','-o',"$build\unsigned.apk",'-I',$platform,'--manifest',"$main\AndroidManifest.xml",'--java',$build,"$build\resources.zip")
$sources = @(Get-ChildItem "$main\java" -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem "$build\cn" -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
Run-Checked "$Jdk\bin\javac.exe" (@('--release','8','-encoding','UTF-8','-classpath',$platform,'-d',$classes) + $sources)
$classFiles = @(Get-ChildItem $classes -Recurse -Filter '*.class' | ForEach-Object { $_.FullName })
Run-Checked "$Jdk\bin\java.exe" (@('-cp',"$tools\lib\d8.jar",'com.android.tools.r8.D8','--lib',$platform,'--min-api','26','--output',$dex) + $classFiles)
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::Open("$build\unsigned.apk",[IO.Compression.ZipArchiveMode]::Update)
try { [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,"$dex\classes.dex",'classes.dex') | Out-Null } finally { $archive.Dispose() }
Run-Checked "$tools\zipalign.exe" @('-f','4',"$build\unsigned.apk","$build\aligned.apk")
$key = Join-Path $sdk 'development.keystore'
if (!(Test-Path -LiteralPath $key)) {
    Run-Checked "$Jdk\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storepass','android','-keypass','android','-alias','remote-minimal','-keyalg','RSA','-keysize','3072','-validity','10000','-dname','CN=Remote Minimal Development')
}
$apkPath = [IO.Path]::GetFullPath($Output)
New-Item -ItemType Directory -Path ([IO.Path]::GetDirectoryName($apkPath)) -Force | Out-Null
Run-Checked "$Jdk\bin\java.exe" @('-jar',"$tools\lib\apksigner.jar",'sign','--ks',$key,'--ks-key-alias','remote-minimal','--ks-pass','pass:android','--key-pass','pass:android','--out',$apkPath,"$build\aligned.apk")
Run-Checked "$Jdk\bin\java.exe" @('-jar',"$tools\lib\apksigner.jar",'verify','--verbose',$apkPath)
Write-Host "APK ready: $apkPath"
