$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Version = (Get-Content (Join-Path $Root "VERSION")).Trim()
$Output = Join-Path $Root "build"

python -m pip install --upgrade pyinstaller
python -m PyInstaller `
  --clean `
  --noconfirm `
  --onefile `
  --name "MuselyBridge-Windows-x86_64-v$Version" `
  --paths (Join-Path $Root "bridge") `
  (Join-Path $Root "bridge/server.py")

New-Item -ItemType Directory -Force -Path $Output | Out-Null
Copy-Item `
  (Join-Path $Root "dist/MuselyBridge-Windows-x86_64-v$Version.exe") `
  (Join-Path $Output "MuselyBridge-Windows-x86_64-v$Version.exe") `
  -Force
