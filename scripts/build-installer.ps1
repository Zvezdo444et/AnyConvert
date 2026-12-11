# AnyConvert release build, established flow:
#   mvn package -Prelease (jar with windows natives only)
#   -> launch4j (AnyConvert.xml in release dir: single-file wrapped exe)
#   -> Inno Setup (AnyConvert.iss in release dir: setup with bundled jre-25, signed)
# Usage:  .\scripts\build-installer.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$releaseDir = "C:\Files\JavaProject\Zvezdo4et\AnyConvert"
$launch4jXml = "$releaseDir\AnyConvert.xml"
$issFile = "$releaseDir\AnyConvert.iss"
$launch4jc = "C:\Program Files (x86)\Launch4j\launch4jc.exe"
$iscc = "C:\Program Files (x86)\Inno Setup 6\ISCC.exe"

if (-not $env:JAVA_HOME) {
    $cand = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory -ErrorAction SilentlyContinue |
        Where-Object Name -like "*23*" | Select-Object -First 1
    if ($cand) { $env:JAVA_HOME = $cand.FullName }
}
if (-not $env:JAVA_HOME) { throw "JAVA_HOME is not set and no JDK 23 found in ~/.jdks" }
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
"JAVA_HOME = $env:JAVA_HOME"
foreach ($f in @($launch4jc, $iscc, $launch4jXml, $issFile)) {
    if (-not (Test-Path $f)) { throw "Not found: $f" }
}

Write-Host "==> mvn clean package -Prelease (windows-x86_64 natives only)"
& .\mvnw.cmd clean package -Prelease
if ($LASTEXITCODE -ne 0) { throw "mvn package failed: $LASTEXITCODE" }

Write-Host "==> launch4j: AnyConvert.exe (jar wrapped into a single file)"
& $launch4jc $launch4jXml
if ($LASTEXITCODE -ne 0) { throw "launch4jc failed: $LASTEXITCODE" }

Write-Host "==> Inno Setup: AnyConvert_Setup.exe (signed)"
& $iscc $issFile
if ($LASTEXITCODE -ne 0) { throw "ISCC failed: $LASTEXITCODE" }

Get-ChildItem $releaseDir -Filter "*.exe" |
    Select-Object FullName, @{n = "MB"; e = { [math]::Round($_.Length / 1MB, 1) }}
Write-Host "DONE"
