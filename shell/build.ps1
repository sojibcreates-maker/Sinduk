# Builds the Windows 11 context-menu handler and its sparse MSIX package into <Out>\shell\<Version>\ :
#   x64\SindukShell.dll, arm64\SindukShell.dll, icons\*.ico,
#   Sinduk-ShellMenu-x64.msix, Sinduk-ShellMenu-arm64.msix (signed), sinduk-shell.cer (public certificate)
# and the CI test tool <TestOut>\ShellTest.exe.
# Signing certificate: base64 PFX in $env:SINDUK_SIGN_PFX + password in $env:SINDUK_SIGN_PASSWORD (GitHub secrets).
# Without them (pull requests, forks) a throwaway self-signed certificate with the same subject is made.
param(
    [Parameter(Mandatory)] [string] $Version,   # 1.0.1
    [Parameter(Mandatory)] [string] $Out,       # publish folder
    [string] $TestOut = "$PSScriptRoot\..\shelltest"
)
$ErrorActionPreference = 'Stop'
$src = $PSScriptRoot
$dest = Join-Path $Out "shell\$Version"
New-Item -ItemType Directory -Force $dest, "$dest\icons", $TestOut | Out-Null

# ---- compilers
$vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
$vs = & $vswhere -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath
if (-not $vs) { throw 'Visual Studio C++ tools not found' }
$vcvars = Join-Path $vs 'VC\Auxiliary\Build\vcvarsall.bat'
Write-Host "Visual Studio: $vs"

function Invoke-Cl([string]$arch, [string]$args_) {
    $cmd = "call `"$vcvars`" $arch >nul && cl $args_"
    Write-Host "[$arch] cl $args_"
    cmd /c $cmd
    if ($LASTEXITCODE -ne 0) { throw "cl failed for $arch" }
}

$common = '/nologo /O2 /MT /EHsc /utf-8 /W4 /permissive- /DUNICODE /D_UNICODE /DNDEBUG'
$libs = 'ole32.lib shlwapi.lib shell32.lib uuid.lib advapi32.lib user32.lib'
$obj = Join-Path $env:TEMP 'sinduk-shell-obj'
foreach ($a in @(@{ arch = 'x64'; vc = 'x64' }, @{ arch = 'arm64'; vc = 'x64_arm64' })) {
    $od = Join-Path $dest $a.arch
    New-Item -ItemType Directory -Force $od, "$obj\$($a.arch)" | Out-Null
    Invoke-Cl $a.vc "$common /LD `"$src\SindukShell.cpp`" /Fo`"$obj\$($a.arch)\\`" /link /DLL /DEF:`"$src\SindukShell.def`" $libs /OUT:`"$od\SindukShell.dll`""
    Remove-Item "$od\SindukShell.exp", "$od\SindukShell.lib" -ErrorAction SilentlyContinue
    if (-not (Test-Path "$od\SindukShell.dll")) { throw "SindukShell.dll ($($a.arch)) missing" }
}
New-Item -ItemType Directory -Force "$obj\test" | Out-Null
Invoke-Cl 'x64' "$common `"$src\test\ShellTest.cpp`" /Fo`"$obj\test\\`" /link $libs /SUBSYSTEM:CONSOLE /OUT:`"$TestOut\ShellTest.exe`""

Copy-Item "$src\icons\*.ico" "$dest\icons\"

# ---- certificate
$sdkBin = Get-ChildItem "${env:ProgramFiles(x86)}\Windows Kits\10\bin\10.*" -Directory | Sort-Object { [version]$_.Name } -Descending |
    Where-Object { Test-Path "$($_.FullName)\x64\makeappx.exe" } | Select-Object -First 1
if (-not $sdkBin) { throw 'Windows SDK makeappx.exe not found' }
$makeappx = "$($sdkBin.FullName)\x64\makeappx.exe"; $signtool = "$($sdkBin.FullName)\x64\signtool.exe"
Write-Host "Windows SDK tools: $($sdkBin.FullName)"

$pfx = Join-Path $env:TEMP 'sinduk-sign.pfx'
if ($env:SINDUK_SIGN_PFX) {
    [IO.File]::WriteAllBytes($pfx, [Convert]::FromBase64String($env:SINDUK_SIGN_PFX))
    $pfxPass = $env:SINDUK_SIGN_PASSWORD
    Write-Host 'Signing with the Sinduk certificate from repository secrets'
} else {
    Write-Warning 'SINDUK_SIGN_PFX not set: using a throwaway self-signed certificate (test build only)'
    $tmp = New-SelfSignedCertificate -Type Custom -Subject 'CN=Sinduk Archiver - Md Sojib Hossain' -KeyUsage DigitalSignature `
        -TextExtension @('2.5.29.37={text}1.3.6.1.5.5.7.3.3', '2.5.29.19={text}') -CertStoreLocation Cert:\CurrentUser\My -NotAfter (Get-Date).AddYears(2)
    $pfxPass = 'test'
    Export-PfxCertificate -Cert $tmp -FilePath $pfx -Password (ConvertTo-SecureString $pfxPass -AsPlainText -Force) | Out-Null
}
$cert = New-Object System.Security.Cryptography.X509Certificates.X509Certificate2($pfx, $pfxPass)
$publisher = $cert.Subject
Write-Host "Publisher: $publisher  Thumbprint: $($cert.Thumbprint)  Expires: $($cert.NotAfter)"
[IO.File]::WriteAllBytes("$dest\sinduk-shell.cer", $cert.Export([System.Security.Cryptography.X509Certificates.X509ContentType]::Cert))

# ---- sparse packages (one per architecture: the COM class path names the DLL folder)
$v4 = "$Version.0"
foreach ($arch in 'x64', 'arm64') {
    $stage = Join-Path $env:TEMP "sinduk-msix-$arch"
    Remove-Item $stage -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force "$stage\Assets" | Out-Null
    Copy-Item "$src\package\Assets\*.png" "$stage\Assets\"
    $m = Get-Content "$src\package\AppxManifest.xml" -Raw -Encoding UTF8
    $m = $m.Replace('@PUBLISHER@', [Security.SecurityElement]::Escape($publisher)).Replace('@VERSION3@', $Version).Replace('@VERSION@', $v4).Replace('@ARCH@', $arch)
    [IO.File]::WriteAllText("$stage\AppxManifest.xml", $m, (New-Object Text.UTF8Encoding $false))
    $msix = "$dest\Sinduk-ShellMenu-$arch.msix"
    & $makeappx pack /d $stage /p $msix /nv /o
    if ($LASTEXITCODE -ne 0) { throw "makeappx failed ($arch)" }
    & $signtool sign /fd SHA256 /f $pfx /p $pfxPass $msix
    if ($LASTEXITCODE -ne 0) { throw "signtool failed ($arch)" }
}
Remove-Item $pfx -Force
Get-ChildItem $dest -Recurse -File | ForEach-Object { '{0,-60} {1,10:N0}' -f $_.FullName.Substring($Out.Length), $_.Length }
