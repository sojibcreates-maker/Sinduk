; Sinduk Archiver — Inno Setup script. Built by CI: ISCC /DAppVer=1.0.0 /DSrcDir=..\publish /DOutDir=..\artifacts Sinduk.iss
#ifndef AppVer
  #define AppVer "1.0.1"
#endif
#ifndef SrcDir
  #define SrcDir "..\publish"
#endif
#ifndef OutDir
  #define OutDir "..\artifacts"
#endif

[Setup]
AppId={{6B1D2C9E-5A7F-4E3B-9C1D-51D0C5A1F00D}
AppName=Sinduk Archiver
AppVersion={#AppVer}
AppVerName=Sinduk Archiver {#AppVer}
AppPublisher=Md Sojib Hossain
AppPublisherURL=https://github.com/sojibcreates-maker/Sinduk
AppSupportURL=https://github.com/sojibcreates-maker/Sinduk/issues
AppUpdatesURL=https://github.com/sojibcreates-maker/Sinduk/releases
VersionInfoVersion={#AppVer}
VersionInfoProductName=Sinduk Archiver
VersionInfoCompany=Md Sojib Hossain
DefaultDirName={autopf}\Sinduk
DefaultGroupName=Sinduk Archiver
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
SetupIconFile=..\src\Sinduk\Assets\sinduk.ico
UninstallDisplayIcon={app}\Sinduk.exe
UninstallDisplayName=Sinduk Archiver
WizardStyle=modern
Compression=lzma2/ultra64
SolidCompression=yes
CloseApplications=yes
CloseApplicationsFilter=Sinduk.exe,7z.exe
RestartApplications=no
ChangesAssociations=yes
OutputDir={#OutDir}
OutputBaseFilename=Sinduk-{#AppVer}-setup
LicenseFile=..\LICENSE

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a &desktop shortcut"; GroupDescription: "Shortcuts:"
Name: "contextmenu"; Description: "Add Sinduk to the Explorer right-click menu (Windows 11: directly in the menu; asks for admin permission once)"; GroupDescription: "Windows integration:"
Name: "associate"; Description: "Open archives (.7z .zip .rar .tar .gz .iso …) with Sinduk"; GroupDescription: "Windows integration:"

[Files]
Source: "{#SrcDir}\*"; Excludes: "\shell\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
; Windows 11 menu handler: one folder per version (shell\<ver>\<arch>\SindukShell.dll). Explorer may keep an older DLL loaded,
; so a new version never overwrites it; an identical file already in place is kept.
Source: "{#SrcDir}\shell\*"; DestDir: "{app}\shell"; Flags: recursesubdirs createallsubdirs onlyifdoesntexist

[Icons]
Name: "{autoprograms}\Sinduk Archiver"; Filename: "{app}\Sinduk.exe"
Name: "{autodesktop}\Sinduk Archiver"; Filename: "{app}\Sinduk.exe"; Tasks: desktopicon

[Run]
; "Install for all users" runs elevated: trust the menu certificate here (no second prompt), then register as the signed-in user.
Filename: "{app}\Sinduk.exe"; Parameters: "--trust-cert"; Flags: runhidden waituntilterminated; Tasks: contextmenu; Check: IsAdminInstallMode
Filename: "{app}\Sinduk.exe"; Parameters: "--register"; StatusMsg: "Adding Sinduk to the Explorer menu..."; Flags: runhidden waituntilterminated runasoriginaluser; Tasks: contextmenu
Filename: "{app}\Sinduk.exe"; Parameters: "--assoc"; Flags: runhidden waituntilterminated runasoriginaluser; Tasks: associate
Filename: "{app}\Sinduk.exe"; Description: "Launch Sinduk Archiver"; Flags: nowait postinstall skipifsilent
Filename: "{app}\Sinduk.exe"; Flags: nowait runasoriginaluser; Check: ShouldRelaunch

[UninstallRun]
Filename: "{app}\Sinduk.exe"; Parameters: "--unregister"; Flags: runhidden waituntilterminated; RunOnceId: "SindukUnregister"

[UninstallDelete]
Type: filesandordirs; Name: "{localappdata}\Temp\Sinduk"
Type: filesandordirs; Name: "{app}\shell"

[Code]
{ The in-app updater runs this setup with /SILENT /relaunch=1 and exits; start Sinduk again afterwards. }
function ShouldRelaunch(): Boolean;
begin
  Result := WizardSilent() and (ExpandConstant('{param:relaunch|0}') = '1');
end;
