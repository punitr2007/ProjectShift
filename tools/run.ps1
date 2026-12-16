# Launches the Windows build. Extra arguments are passed to the game.
#   powershell -ExecutionPolicy Bypass -File tools\run.ps1
#   powershell -ExecutionPolicy Bypass -File tools\run.ps1 "--shift_input.script=20:a,62:start,74:a,108:a"
$root = Split-Path $PSScriptRoot -Parent
$dir = Join-Path $root "project\out\build\win-amd64\Release"
$exe = Join-Path $dir "nfs_shift.exe"
if (-not (Test-Path $exe)) { throw "Build the game first (see README): $exe" }
$argList = @("--game_data_root=`"$root\game`"") + $args
Start-Process -FilePath $exe -WorkingDirectory $dir -ArgumentList $argList
