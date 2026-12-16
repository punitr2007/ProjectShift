# Unpacks your own Need for Speed: SHIFT (Xbox 360) disc image into .\game
#   powershell -ExecutionPolicy Bypass -File tools\extract.ps1 -Iso "D:\dumps\shift.iso"
param(
  [Parameter(Mandatory)][string]$Iso,
  [string]$Rexglue
)
$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent
if (-not $Rexglue) { $Rexglue = Join-Path $root "rexglue-sdk\out\install\win-amd64\bin\rexglue.exe" }
if (-not (Test-Path -LiteralPath $Rexglue)) { throw "rexglue.exe not found at $Rexglue. Build the SDK first (see README) or pass -Rexglue." }
if (-not (Test-Path -LiteralPath $Iso)) { throw "Disc image not found: $Iso" }
$game = Join-Path $root "game"
if ((Test-Path $game) -and (Get-ChildItem $game -Force)) { throw "$game is not empty. Move it away first." }

& $Rexglue vfs dump $Iso $game
if ($LASTEXITCODE -ne 0) { throw "Extraction failed (exit $LASTEXITCODE)." }
if (-not (Test-Path (Join-Path $game "default.xex"))) { throw "No default.xex in the dump. Is this the right disc image?" }
"Done: $game"
