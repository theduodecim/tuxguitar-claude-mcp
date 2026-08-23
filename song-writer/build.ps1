$ErrorActionPreference = "Stop"

$jdkBin = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin"
$tuxguitarLib = "C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar"
$tuxguitarGtp = "C:\Program Files\tuxguitar\share\plugins\tuxguitar-gtp.jar"

$root = $PSScriptRoot
$classesDir = Join-Path $root "classes"
$distDir = Join-Path $root "dist"

New-Item -ItemType Directory -Force -Path $classesDir | Out-Null
New-Item -ItemType Directory -Force -Path $distDir | Out-Null

$sources = Get-ChildItem -Path (Join-Path $root "src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp" -d $classesDir @sources
if ($LASTEXITCODE -ne 0) { throw "javac fehlgeschlagen" }

$jarPath = Join-Path $distDir "tuxguitar-song-writer.jar"
& "$jdkBin\jar.exe" cf $jarPath -C $classesDir .
if ($LASTEXITCODE -ne 0) { throw "jar-Erstellung fehlgeschlagen" }

Write-Output "OK: $jarPath"
