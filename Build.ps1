# Use the official game, loader and Fabric API from a local Prism install.
param(
 [Parameter(Mandatory=$true)][string]$FabricApi,
 [string]$Prism="$env:APPDATA\PrismLauncher",
 [string]$LoaderVersion="0.20.1",
 [string]$Jdk="",
 [switch]$Benchmark
)
$ErrorActionPreference='Stop'
$FabricApi=(Resolve-Path -LiteralPath $FabricApi).Path
Set-Location -LiteralPath $PSScriptRoot
if(!$Jdk){$Jdk="$Prism\java\java-runtime-epsilon"}
$bin="$Jdk\bin"
$game="$Prism\libraries\com\mojang\minecraft\26.4.1\minecraft-26.4.1-client.jar"
$loader="$Prism\libraries\net\fabricmc\fabric-loader\$LoaderVersion\fabric-loader-$LoaderVersion.jar"
foreach($file in @($game,$loader,"$bin\javac.exe")){if(!(Test-Path -LiteralPath $file)){throw "Required file missing $file"}}
$build=Join-Path $PSScriptRoot ("build-"+[guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $build,"$build\deps","$build\classes","$build\tests"|Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem
$api=[System.IO.Compression.ZipFile]::OpenRead($FabricApi)
try{
 foreach($entry in $api.Entries){
  if($entry.FullName -match '^META-INF/jars/[a-zA-Z0-9_.+-]+\.jar$'){
   if($entry.Length -gt 64MB){throw 'Unexpectedly large Fabric module'}
   [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry,(Join-Path "$build\deps" $entry.Name))
  }
 }
}finally{$api.Dispose()}
$mixin=(Get-ChildItem "$Prism/libraries/net/fabricmc/sponge-mixin" -Recurse -Filter '*.jar'|Sort-Object LastWriteTime -Descending|Select-Object -First 1).FullName
$cp="$mixin;$game;$loader;$FabricApi;$build\deps\*;"
$ver=Get-Content -Raw "$Prism\meta\net.minecraft\26.4.1.json"|ConvertFrom-Json
foreach($lib in $ver.libraries){
  $v=$lib.name.Split(':')
  $file=$v[1]+'-'+$v[2]+'.jar'
  $j="$Prism\libraries\"+$v[0].Replace('.','\')+'\'+$v[1]+'\'+$v[2]+'\'+$file
  if(Test-Path $j){$cp+=$j+';'}
}
& "$bin\javac.exe" -proc:none -encoding UTF-8 --release 25 -classpath $cp -d "$build\classes" (Get-ChildItem src/wayfinder/*.java|ForEach-Object FullName)
if($LASTEXITCODE){throw 'Compile failed'}
$jar="$build\Wayfinder-1.10.0.jar"
& "$bin\jar.exe" --create --file $jar -C "$build\classes" . -C res . -C . LICENSE
if($LASTEXITCODE){throw 'JAR assembly failed'}
& "$bin\javac.exe" -proc:none -encoding UTF-8 --release 25 -classpath "$jar;$cp" -d "$build\tests" (Get-ChildItem tests/*.java|ForEach-Object FullName)
if($LASTEXITCODE){throw 'Test compile failed'}
& "$bin\java.exe" -Xmx256m -cp "$jar;$build\tests;$cp" wayfinder.Verify
if($LASTEXITCODE){throw 'Tests failed'}
if($Benchmark){
 & "$bin\java.exe" -Xmx128m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC -cp "$jar;$build\tests;$cp" wayfinder.Performance
 if($LASTEXITCODE){throw 'Offline benchmark failed'}
}
Copy-Item -LiteralPath $jar -Destination "$PSScriptRoot\Wayfinder-1.10.0.jar"
Write-Output "Verified $jar"
