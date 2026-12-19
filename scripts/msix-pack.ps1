# Run on the Windows CI runner only. Partner Center signs the submitted MSIX.
param(
    [Parameter(Mandatory)][string]$Files,
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$Out
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if ($Version -notmatch '^[1-9][0-9]{0,4}\.(0|[1-9][0-9]{0,4})\.(0|[1-9][0-9]{0,4})\.0$') {
    throw 'Expected Store version major.minor.build.0 with nonzero major'
}
foreach ($part in $Version.Split('.')) {
    if ([int]$part -gt 65535) { throw 'MSIX version component exceeds 65535' }
}

$stage = New-Item -ItemType Directory -Path (Join-Path $env:TEMP ([guid]::NewGuid().ToString()))
foreach ($file in 'crate.exe','directlook.exe','crate-shellguard.exe','crate-elevated.exe','crate_dialog.dll','LICENSE') {
    if (!(Test-Path -LiteralPath (Join-Path $Files $file) -PathType Leaf)) { throw "Missing $file" }
}
Get-ChildItem $Files -File | Where-Object Name -ne 'crate-launcher.exe' | Copy-Item -Destination $stage.FullName
Copy-Item (Join-Path $root 'packaging/msix/Assets') -Destination (Join-Path $stage.FullName 'Assets') -Recurse
$template = Get-Content (Join-Path $root 'packaging/msix/AppxManifest.xml') -Raw
$template.Replace('{{VERSION}}', $Version) | Set-Content (Join-Path $stage.FullName 'AppxManifest.xml') -Encoding utf8

$makeappx = Get-ChildItem "${env:ProgramFiles(x86)}\Windows Kits\10\bin\*\x64\makeappx.exe" | Sort-Object FullName -Descending | Select-Object -First 1
if (-not $makeappx) { throw 'makeappx.exe not found (Windows SDK)' }
& $makeappx.FullName pack /d $stage.FullName /p $Out /o | Out-Host
if ($LASTEXITCODE -ne 0) { throw "makeappx failed ($LASTEXITCODE)" }
Write-Host "msix-pack: $Out ($Version x64)"
