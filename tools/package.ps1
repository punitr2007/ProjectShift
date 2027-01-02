# Makes the Windows download from a finished Release build: the program, recomplauncher.json and the licenses. No game files.
#   powershell -ExecutionPolicy Bypass -File tools\package.ps1
param([string]$Sdk = "rexglue-sdk\out\install\win-amd64", [string]$Output = "project\out")
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
$build = "project\out\build\win-amd64"
if (-not (Test-Path "$build\Release\nfs_shift.exe")) { throw "Build the game first (see README)" }
if ((Get-Content project\CMakeLists.txt -Raw) -notmatch 'project\(nfs_shift VERSION ([\d.]+)') { throw "No version in project\CMakeLists.txt" }
$name = "ProjectShift-v$($Matches[1])-Windows-x64"
$folder = Join-Path $Output $name
if (Test-Path $folder) { Remove-Item -Recurse -Force $folder }
New-Item -ItemType Directory "$folder\licenses" | Out-Null

Copy-Item "$build\Release\nfs_shift.exe", "$build\Release\*.dll", recomplauncher.json, LICENSE $folder
# Microsoft's C++ runtime, so that nobody has to install it.
foreach ($dll in "msvcp140", "msvcp140_atomic_wait", "vcruntime140", "vcruntime140_1") {
    Copy-Item "$env:SystemRoot\System32\$dll.dll" $folder
}
Set-Content -Encoding utf8 "$folder\README.txt" @"
ProjectShift $($Matches[1]): Need for Speed: SHIFT for the Xbox 360 as a Windows program.

There are no game files here. You need your own disc, the European (PAL) version, as an .iso file or as a folder with default.xex.

With RecompLauncher (https://recomplauncher.com): press Play and pick your disc.
Without it: nfs_shift.exe --game_data_root="D:\path\to\shift.iso"

Keys, settings and help: https://github.com/punitr2007/ProjectShift
"@

$achievements = "$build\_deps\rl_achievements-src"
Copy-Item -Recurse "$Sdk\licenses\*" "$folder\licenses"
Copy-Item "$achievements\LICENSE" "$folder\licenses\Recomp Achievements.txt"
Copy-Item "$achievements\sdk\third_party\rcheevos\LICENSE" "$folder\licenses\rcheevos.txt"
Copy-Item "$achievements\sdk\third_party\cjson\LICENSE" "$folder\licenses\cJSON.txt"

$zip = Join-Path $Output "$name.zip"
if (Test-Path $zip) { Remove-Item $zip }
Compress-Archive "$folder\*" $zip
Get-Item $zip | Select-Object Name, Length
