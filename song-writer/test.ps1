$ErrorActionPreference = "Stop"

$jdkBin = "C:\Program Files\Eclipse Adoptium\jdk-21.0.12.101-hotspot\bin"
$tuxguitarLib = "C:\Program Files\tuxguitar\lib\tuxguitar-lib.jar"
$tuxguitarGtp = "C:\Program Files\tuxguitar\share\plugins\tuxguitar-gtp.jar"
$tuxguitarGmUtils = "C:\Program Files\tuxguitar\lib\tuxguitar-gm-utils.jar"

$root = $PSScriptRoot
$classesDir = Join-Path $root "classes"
$testClassesDir = Join-Path $root "test-classes"

New-Item -ItemType Directory -Force -Path $classesDir | Out-Null
New-Item -ItemType Directory -Force -Path $testClassesDir | Out-Null

$mainSources = @(Get-ChildItem -Path (Join-Path $root "src") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
$testSources = @(Get-ChildItem -Path (Join-Path $root "test") -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$tuxguitarGmUtils" -d $classesDir @mainSources
if ($LASTEXITCODE -ne 0) { throw "javac (src) fehlgeschlagen" }

& "$jdkBin\javac.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$tuxguitarGmUtils;$classesDir" -d $testClassesDir @testSources
if ($LASTEXITCODE -ne 0) { throw "javac (test) fehlgeschlagen" }

& "$jdkBin\java.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$tuxguitarGmUtils;$classesDir;$testClassesDir" app.tuxguitarmcp.writer.JsonTest
if ($LASTEXITCODE -ne 0) { throw "JsonTest fehlgeschlagen" }

& "$jdkBin\java.exe" -cp "$tuxguitarLib;$tuxguitarGtp;$tuxguitarGmUtils;$classesDir;$testClassesDir" app.tuxguitarmcp.writer.RoundTripTest
if ($LASTEXITCODE -ne 0) { throw "RoundTripTest fehlgeschlagen" }

Write-Output "Alle Java-Tests erfolgreich."
