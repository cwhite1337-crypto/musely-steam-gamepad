$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$Version = (Get-Content (Join-Path $Root "VERSION")).Trim()
$Output = Join-Path $Root "build"
function Stamp($m) { Write-Host ("[{0}] {1}" -f (Get-Date -Format "HH:mm:ss"), $m) }

Stamp "installing build tools"
python -m pip install --progress-bar off --upgrade pyinstaller
Stamp "installing bridge requirements"
# vgamepad otherwise opens an interactive ViGEmBus installer and waits forever on CI.
$env:VGAMEPAD_SKIP_VIGEMBUS_INSTALL = "true"
python -m pip install --progress-bar off -r (Join-Path $Root "bridge/requirements.txt") vgamepad
Stamp "building the exe"
python -m PyInstaller `
  --log-level INFO `
  --clean `
  --noconfirm `
  --onefile `
  --name "MuselyBridge" `
  --paths (Join-Path $Root "bridge") `
  --hidden-import windows_input `
  --collect-all vgamepad `
  (Join-Path $Root "bridge/server.py")

Stamp "exe built"
New-Item -ItemType Directory -Force -Path $Output | Out-Null
Copy-Item (Join-Path $Root "dist/MuselyBridge.exe") `
  (Join-Path $Output "MuselyBridge-Windows-x86_64-v$Version.exe") -Force

# The installer wraps the exe, sets up startup and firewall rules, and installs
# the ViGEmBus driver when ViGEmBus_Setup.exe sits next to the .iss file.
$Iscc = Get-Command iscc -ErrorAction SilentlyContinue
if ($Iscc) {
  Stamp "building the installer"
  & $Iscc.Source "/DAppVersion=$Version" `
    "/DSourceExe=$(Join-Path $Root 'dist/MuselyBridge.exe')" `
    (Join-Path $Root "packaging/windows/MuselyBridge.iss")
} else {
  Write-Warning "Inno Setup (iscc) not found; built only the portable exe."
}
