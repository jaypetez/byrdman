<#
.SYNOPSIS
    Tells Gradle where the Byrdman upload key is (see PUBLISHING.md, "Release signing in Gradle").

.DESCRIPTION
    Asks for the keystore password (hidden input), checks it against the keystore with
    keytool, then writes the BYRDMAN_UPLOAD_* settings to ~/.gradle/gradle.properties.
    Other lines in that file are kept, and older BYRDMAN_UPLOAD_* lines are replaced.
    The file is then made readable by your Windows account only.

    Run it in your own PowerShell window, not through an AI chat:
        powershell -ExecutionPolicy Bypass -File .\scripts\Set-UploadKeyProperties.ps1

.PARAMETER KeystorePath
    The upload keystore. Default: ~\byrdman-upload.jks

.PARAMETER Alias
    Key alias. Default: upload

.PARAMETER PropertiesPath
    The Gradle properties file to update. Default: ~\.gradle\gradle.properties

.PARAMETER Password
    For testing only. Normally leave it out and type the password when asked.
#>
[CmdletBinding()]
param(
    [string]$KeystorePath = (Join-Path $HOME 'byrdman-upload.jks'),
    [string]$Alias = 'upload',
    [string]$PropertiesPath = (Join-Path $HOME '.gradle\gradle.properties'),
    [System.Security.SecureString]$Password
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
    foreach ($c in $candidates) { if (Test-Path $c) { return $c } }
    return $null
}

# Escapes a value for a Java .properties file: backslashes, a leading space and
# anything outside printable ASCII (Gradle reads the file as ISO-8859-1).
function ConvertTo-PropertiesValue([string]$value) {
    $sb = New-Object System.Text.StringBuilder
    for ($i = 0; $i -lt $value.Length; $i++) {
        $ch = $value[$i]
        $code = [int]$ch
        if ($ch -eq '\') { [void]$sb.Append('\\') }
        elseif ($i -eq 0 -and $ch -eq ' ') { [void]$sb.Append('\ ') }
        elseif ($code -lt 0x20 -or $code -gt 0x7E) { [void]$sb.Append(('\u{0:x4}' -f $code)) }
        else { [void]$sb.Append($ch) }
    }
    return $sb.ToString()
}

$KeystorePath = [System.IO.Path]::GetFullPath($KeystorePath)
if (-not (Test-Path $KeystorePath)) {
    Write-Host "No keystore at $KeystorePath. Run New-UploadKey.ps1 first." -ForegroundColor Red
    exit 1
}

$keytool = Find-Keytool
if (-not $keytool) {
    Write-Host 'Could not find keytool. Install Android Studio or a JDK, or set JAVA_HOME.' -ForegroundColor Red
    exit 1
}

if (-not $Password) {
    $Password = Read-Host -AsSecureString "Keystore password for $KeystorePath"
}
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Password)
try {
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}
if (-not $plain) {
    Write-Host 'No password entered. Nothing was changed.' -ForegroundColor Red
    exit 1
}

# Check the password and alias before writing anything. The password goes to keytool
# through an environment variable of this process only, never on a command line.
$env:BYRDMAN_KEYTOOL_CHECK = $plain
try {
    $out = & $keytool -list -keystore $KeystorePath -alias $Alias -storepass:env BYRDMAN_KEYTOOL_CHECK 2>&1
    $ok = ($LASTEXITCODE -eq 0)
} finally {
    Remove-Item Env:\BYRDMAN_KEYTOOL_CHECK -ErrorAction SilentlyContinue
}
if (-not $ok) {
    Write-Host 'keytool could not open the key with that password and alias. Nothing was changed.' -ForegroundColor Red
    Write-Host (($out | Select-Object -Last 2) -join "`n")
    exit 1
}
Write-Host "Password checked: alias '$Alias' opens."

# Build the new file: keep every other line, replace old BYRDMAN_UPLOAD_* lines.
$existing = @()
if (Test-Path $PropertiesPath) {
    $existing = @(Get-Content -LiteralPath $PropertiesPath -Encoding Default |
        Where-Object { $_ -notmatch '^\s*BYRDMAN_UPLOAD_' })
    # Drop our old comment header too, so reruns don't stack copies of it.
    $existing = @($existing | Where-Object { $_ -ne '# Byrdman upload key (written by Set-UploadKeyProperties.ps1)' })
    $last = $existing.Count - 1
    while ($last -ge 0 -and [string]::IsNullOrWhiteSpace($existing[$last])) { $last-- }
    $existing = if ($last -ge 0) { @($existing[0..$last]) } else { @() }
} else {
    New-Item -ItemType Directory -Force (Split-Path -Parent $PropertiesPath) | Out-Null
}

$storeFile = $KeystorePath -replace '\\', '/'
$lines = @()
$lines += $existing
if ($existing.Count -gt 0) { $lines += '' }
$lines += '# Byrdman upload key (written by Set-UploadKeyProperties.ps1)'
$lines += "BYRDMAN_UPLOAD_STORE_FILE=$(ConvertTo-PropertiesValue $storeFile)"
$lines += "BYRDMAN_UPLOAD_KEY_ALIAS=$(ConvertTo-PropertiesValue $Alias)"
$lines += "BYRDMAN_UPLOAD_STORE_PASSWORD=$(ConvertTo-PropertiesValue $plain)"
$plain = $null

Set-Content -LiteralPath $PropertiesPath -Value $lines -Encoding Ascii
$lines = $null

# Only this Windows account may read the file.
$me = [System.Security.Principal.WindowsIdentity]::GetCurrent().Name
& icacls $PropertiesPath /inheritance:r /grant:r "${me}:(F)" | Out-Null
if ($LASTEXITCODE -ne 0) {
    Write-Host "Saved, but could not restrict who can read $PropertiesPath." -ForegroundColor Yellow
} else {
    Write-Host "Saved $PropertiesPath (readable by $me only)." -ForegroundColor Green
}
Write-Host ''
Write-Host 'Release builds will now be signed with the upload key:'
Write-Host '  .\gradlew :androidApp:bundleRelease'
