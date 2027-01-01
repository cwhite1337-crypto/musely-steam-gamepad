; Inno Setup script for the Musely bridge on Windows.
; Build: iscc /DAppVersion=0.2.0 /DSourceExe=path\to\MuselyBridge.exe MuselyBridge.iss
#ifndef AppVersion
  #define AppVersion "1.0.0"
#endif
#ifndef SourceExe
  #define SourceExe "..\..\dist\MuselyBridge.exe"
#endif

[Setup]
AppId={{6E0B5A52-7B0A-4D2C-9C57-5F5B1A8E2C11}
AppName=Musely Bridge
AppVersion={#AppVersion}
AppPublisher=Musely
DefaultDirName={autopf}\Musely Bridge
DefaultGroupName=Musely
PrivilegesRequired=admin
OutputDir=..\..\build
OutputBaseFilename=MuselyBridge-Windows-Setup-v{#AppVersion}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
ArchitecturesInstallIn64BitMode=x64compatible
UninstallDisplayIcon={app}\MuselyBridge.exe

[Tasks]
Name: "startup"; Description: "Start the bridge when I sign in to Windows"; Flags: checkedonce
Name: "firewall"; Description: "Allow the bridge through Windows Firewall (home and work networks)"; Flags: checkedonce

[Files]
Source: "{#SourceExe}"; DestDir: "{app}"; DestName: "MuselyBridge.exe"; Flags: ignoreversion
Source: "..\..\docs\quickstart.md"; DestDir: "{app}"; DestName: "QUICKSTART.md"; Flags: ignoreversion
Source: "ViGEmBus_Setup.exe"; DestDir: "{tmp}"; Flags: deleteafterinstall skipifsourcedoesntexist

[Icons]
Name: "{group}\Musely Bridge"; Filename: "{app}\MuselyBridge.exe"
Name: "{group}\Quick start guide"; Filename: "{app}\QUICKSTART.md"
Name: "{userstartup}\Musely Bridge"; Filename: "{app}\MuselyBridge.exe"; Tasks: startup

[Run]
Filename: "{tmp}\ViGEmBus_Setup.exe"; Parameters: "/passive /norestart"; StatusMsg: "Installing the virtual gamepad driver (ViGEmBus)..."; Flags: skipifdoesntexist waituntilterminated
Filename: "netsh"; Parameters: "advfirewall firewall add rule name=""Musely Bridge UDP"" dir=in action=allow protocol=UDP localport=38127,38130 profile=private program=""{app}\MuselyBridge.exe"""; Flags: runhidden; Tasks: firewall
Filename: "netsh"; Parameters: "advfirewall firewall add rule name=""Musely Bridge TCP"" dir=in action=allow protocol=TCP localport=38128,38129,38131 profile=private program=""{app}\MuselyBridge.exe"""; Flags: runhidden; Tasks: firewall
Filename: "{app}\MuselyBridge.exe"; Description: "Start Musely Bridge now"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""Musely Bridge UDP"""; Flags: runhidden
Filename: "netsh"; Parameters: "advfirewall firewall delete rule name=""Musely Bridge TCP"""; Flags: runhidden
