param(
    [string]$Arch = "64",
    [string]$OutDir = "$PSScriptRoot\..\V2Camel.Windows\CoreBinaries"
)

$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

$assetName = if ($Arch -eq "arm64") { "Xray-windows-arm64-v8a.zip" } else { "Xray-windows-64.zip" }
$releaseUrl = "https://api.github.com/repos/XTLS/Xray-core/releases/latest"

Write-Host "Fetching latest XTLS/Xray-core release metadata..." -ForegroundColor Cyan
$release = Invoke-RestMethod -Uri $releaseUrl -Headers @{ "User-Agent" = "V2Camel-Windows" }
$asset = $release.assets | Where-Object { $_.name -eq $assetName } | Select-Object -First 1

if (-not $asset) {
    throw "Could not find $assetName in XTLS/Xray-core latest release."
}

$zipPath = Join-Path $env:TEMP $assetName
Write-Host "Downloading $($release.tag_name) ($assetName)..." -ForegroundColor Cyan
Invoke-WebRequest -Uri $asset.browser_download_url -OutFile $zipPath -UseBasicParsing

Write-Host "Extracting xray.exe, geoip.dat, geosite.dat to $OutDir..." -ForegroundColor Cyan
Expand-Archive -Path $zipPath -DestinationPath $OutDir -Force
Remove-Item -Path $zipPath -Force -ErrorAction SilentlyContinue

Write-Host "Done! Core binaries ready in: $OutDir" -ForegroundColor Green
Get-ChildItem $OutDir | Select-Object Name, Length | Format-Table -AutoSize
