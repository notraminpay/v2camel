param(
    [string]$LibXrayTag = "v26.12.11"
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$libsDir = Join-Path $root "app\libs"
$assetsDir = Join-Path $root "app\src\main\assets"

New-Item -ItemType Directory -Force -Path $libsDir, $assetsDir | Out-Null

$aarUrl = "https://github.com/2dust/AndroidLibXrayLite/releases/download/$LibXrayTag/libv2ray.aar"
$aarPath = Join-Path $libsDir "libv2ray.aar"
Write-Host "Downloading libv2ray.aar ($LibXrayTag)..."
Invoke-WebRequest -Uri $aarUrl -OutFile $aarPath

$geoBase = "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download"
foreach ($file in @("geoip.dat", "geosite.dat")) {
    Write-Host "Downloading $file..."
    Invoke-WebRequest -Uri "$geoBase/$file" -OutFile (Join-Path $assetsDir $file)
}
Write-Host "Done."
