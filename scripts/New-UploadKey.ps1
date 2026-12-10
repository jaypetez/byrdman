<#
.SYNOPSIS
    Creates the Byrdman upload key for Google Play (see PUBLISHING.md, "Signing").

.DESCRIPTION
    Finds keytool (PATH, JAVA_HOME or Android Studio's bundled JDK) and creates a
    keystore with one RSA 2048 key. keytool asks for the password itself, so the
    password is never in this script, in the shell history or in any log.

    Run it in your own PowerShell window, not through an AI chat:
        powershell -ExecutionPolicy Bypass -File .\scripts\New-UploadKey.ps1

.PARAMETER KeystorePath
    Where to write the keystore. Keep it outside the repo. Default: ~\byrdman-upload.jks

.PARAMETER Alias
    Key alias. Default: upload

.PARAMETER DistinguishedName
    The certificate's owner details. Players never see them.
#>
[CmdletBinding()]
param(
    [string]$KeystorePath = (Join-Path $HOME 'byrdman-upload.jks'),
    [string]$Alias = 'upload',
    [string]$DistinguishedName = 'CN=Byrdman Games, O=Byrdman Games'
)

$ErrorActionPreference = 'Stop'

function Find-Keytool {
    $cmd = Get-Command keytool -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }

    $candidates = @()
    if ($env:JAVA_HOME) { $candidates += Join-Path $env:JAVA_HOME 'bin\keytool.exe' }
    $candidates += 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
    $candidates += Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr\bin\keytool.exe'
    $candidates += 'C:\Program Files\Android\Android Studio\jre\bin\keytool.exe'

    foreach ($c in $candidates) {
        if (Test-Path $c) { return $c }
    }
    return $null
}

# Never overwrite an existing key: losing it means asking Google for an upload key reset.
if (Test-Path $KeystorePath) {
    Write-Host "A keystore already exists at $KeystorePath. Nothing was changed." -ForegroundColor Yellow
    Write-Host 'Delete or move it yourself first if you really want a new one.'
    exit 1
}

# Refuse to write the key inside a git repository.
$parent = Split-Path -Parent ([System.IO.Path]::GetFullPath($KeystorePath))
$dir = $parent
while ($dir) {
    if (Test-Path (Join-Path $dir '.git')) {
        Write-Host "Refusing to create the keystore inside the git repo at $dir." -ForegroundColor Red
        Write-Host 'Choose a location outside the repo with -KeystorePath.'
        exit 1
    }
    $dir = Split-Path -Parent $dir
}

$keytool = Find-Keytool
if (-not $keytool) {
    Write-Host 'Could not find keytool. Install Android Studio or a JDK, or set JAVA_HOME.' -ForegroundColor Red
    exit 1
}
Write-Host "Using keytool: $keytool"
Write-Host "Creating:      $KeystorePath (alias '$Alias')"
Write-Host ''
Write-Host 'keytool will now ask for a password. Pick a strong one and save it in your'
Write-Host 'password manager right away. If you lose it, you need an upload key reset from Google.'
Write-Host ''

& $keytool -genkeypair -v `
    -keystore $KeystorePath `
    -storetype PKCS12 `
    -alias $Alias `
    -keyalg RSA -keysize 2048 `
    -validity 10000 `
    -dname $DistinguishedName

if ($LASTEXITCODE -ne 0 -or -not (Test-Path $KeystorePath)) {
    Write-Host "keytool failed (exit code $LASTEXITCODE). No key was created." -ForegroundColor Red
    exit 1
}

Write-Host ''
Write-Host "Done: $KeystorePath" -ForegroundColor Green
Write-Host ''
Write-Host 'Next:'
Write-Host '  1. Back up this file (a password manager attachment or a USB drive).'
Write-Host '  2. Make sure the password is saved in your password manager.'
Write-Host '  3. Never commit the file or the password to git.'
