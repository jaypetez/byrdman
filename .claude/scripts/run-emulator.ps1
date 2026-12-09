<#
.SYNOPSIS
    Builds, installs and launches Byrdman on a leased test emulator, or hands the owner a debug APK.

.DESCRIPTION
    Takes the current worktree to the game on screen in one command:

        * leases a free byrdman_test* emulator (emulator-lease.ps1 claim -Boot),
          or byrdman_render with -Prefer 5570 (the one that renders: use it for
          -Screenshot), unless -Serial names one, and boots it if it is not running,
        * waits for sys.boot_completed = 1 AND init.svc.bootanim stopped, not
          for `adb wait-for-device`, which returns long before there is a UI,
        * runs :androidApp:installDebug with ANDROID_SERIAL set to that one emulator,
        * starts the launcher activity the device itself resolves,
        * optionally saves a screenshot (-Screenshot) and streams logcat (-Logcat).

    The lease is kept after the run so nobody installs over the game while you
    look at it. Release it when you are done (the script prints the command).

    -Apk is the owner hand-off instead: it builds :androidApp:assembleDebug from this
    worktree, copies the APK to $env:USERPROFILE\Downloads\byrdman-debug.apk and
    opens Explorer on it. No emulator is touched.

    A run that exits 0 is not evidence the game works. Take a -Screenshot and
    read the PNG.

.PARAMETER Serial
    Use this emulator (e.g. emulator-5562) instead of leasing one. It must be
    attached already; lease it first if other agents may be using emulators.

.PARAMETER Prefer
    Lease this serial or port (e.g. 5562) if it is free. 5570 is byrdman_render,
    the Google Play (google_apis_playstore) AVD whose screenshots render: that one or nothing.

.PARAMETER Owner
    The lease owner name (default: the worktree's branch).

.PARAMETER SkipBuild
    Do not run Gradle; launch whatever is installed.

.PARAMETER Screenshot
    Save a PNG of the screen here after launch: screencap on the device, then
    adb pull. (`adb exec-out screencap -p > file` corrupts the PNG in
    PowerShell: the redirect is text-mode.)

.PARAMETER ScreenshotDelay
    Seconds to wait after launch before the screenshot. Default 6.

.PARAMETER Logcat
    Stream the game's logcat after launch, filtered to its pid. Ctrl-C stops the stream.

.PARAMETER Apk
    Build the debug APK and copy it to Downloads\byrdman-debug.apk for the owner.

.EXAMPLE
    .\.claude\scripts\run-emulator.ps1 -Screenshot "$env:TEMP\byrdman.png"

.EXAMPLE
    .\.claude\scripts\run-emulator.ps1 -Serial emulator-5562 -SkipBuild -Logcat

.EXAMPLE
    .\.claude\scripts\run-emulator.ps1 -Apk

.NOTES
    Exit status: 0 the game is running (or the APK was copied), 2 environment
    problem (no SDK, no free emulator, boot timed out, launch failed), otherwise
    Gradle's own code.
#>
[CmdletBinding()]
param(
    [string]$Serial,
    [string]$Owner,
    [string]$Prefer,
    [switch]$SkipBuild,
    [string]$Screenshot,
    [int]$ScreenshotDelay = 6,
    [switch]$Logcat,
    [switch]$Apk
)

$ErrorActionPreference = 'Stop'

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$GameDir = $RepoRoot  # the Gradle build is at the repo root
$Gradlew = Join-Path $GameDir 'gradlew.bat'
$Lease = Join-Path $PSScriptRoot 'emulator-lease.ps1'
# No applicationIdSuffix in androidApp/build.gradle.kts: debug and release share this id.
$ApplicationId = 'com.jaypetez.byrdman'
$FallbackActivity = "$ApplicationId/$ApplicationId.MainActivity"
$BootTimeoutSeconds = 300

function Fail([string]$Message) {
    Write-Host ''
    Write-Host "ERROR: $Message" -ForegroundColor Red
    Write-Host ''
    exit 2
}

function Write-Step([string]$Message) { Write-Host "==> $Message" -ForegroundColor Cyan }

# Under Windows PowerShell 5.1 a native program's redirected stderr arrives as
# ErrorRecords, which decorate the text and set $? to false on exit 0.
function Invoke-Native([string]$FilePath, [string[]]$Arguments = @()) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $FilePath @Arguments 2>&1 | ForEach-Object { $_.ToString() } | Out-String
        return [pscustomobject]@{ ExitCode = $LASTEXITCODE; Output = [string]$output }
    } catch {
        return [pscustomobject]@{ ExitCode = -1; Output = $_.Exception.Message }
    } finally {
        $ErrorActionPreference = $previous
    }
}

function Resolve-SdkRoot {
    if ($env:ANDROID_HOME) { return $env:ANDROID_HOME.TrimEnd('\') }
    if ($env:ANDROID_SDK_ROOT) { return $env:ANDROID_SDK_ROOT.TrimEnd('\') }
    $file = Join-Path $GameDir 'local.properties'
    if (Test-Path -LiteralPath $file) {
        $match = Select-String -LiteralPath $file -Pattern '^\s*sdk\.dir\s*=\s*(.+)$' | Select-Object -First 1
        if ($match) {
            # sdk.dir=C\:\\Users\\me\\AppData\\Local\\Android\\Sdk
            $raw = $match.Matches[0].Groups[1].Value.Trim()
            return (($raw -replace '\\:', ':') -replace '\\\\', '\').TrimEnd('\')
        }
    }
    $default = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (Test-Path -LiteralPath $default) { return $default }
    Fail "Cannot locate the Android SDK. Set ANDROID_HOME, or copy local.properties from the main checkout."
}

function Invoke-Gradle([string[]]$Tasks) {
    if (-not (Test-Path -LiteralPath (Join-Path $GameDir 'local.properties'))) {
        Write-Host "    local.properties is missing (it is gitignored); copy it from the main checkout's root, C:\git\byrdman." -ForegroundColor Yellow
    }
    Write-Step "gradlew $($Tasks -join ' ')"
    Push-Location $GameDir
    try { & $Gradlew @Tasks; $code = $LASTEXITCODE } finally { Pop-Location }
    if ($code -ne 0) {
        Write-Host "ERROR: Gradle exited with $code." -ForegroundColor Red
        exit $code
    }
}

function Get-AttachedSerials {
    $result = Invoke-Native $adb @('devices')
    $serials = @()
    foreach ($line in ($result.Output -split "`r?`n")) { if ($line -match '^(\S+)\s+device$') { $serials += $Matches[1] } }
    return , $serials
}

function Invoke-Adb([string[]]$Arguments) { Invoke-Native $adb (@('-s', $target) + $Arguments) }

function Get-Prop([string]$Name) {
    $r = Invoke-Adb @('shell', 'getprop', $Name)
    if ($r.ExitCode -ne 0) { return '' }
    return $r.Output.Trim()
}

# Both signals: sys.boot_completed can flip to 1 while the boot animation is still on screen,
# and an `am start` then fails with "Error type 3".
function Wait-ForBoot {
    $deadline = (Get-Date).AddSeconds($BootTimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if ((Get-Prop 'sys.boot_completed') -eq '1' -and (Get-Prop 'init.svc.bootanim') -ne 'running') { return }
        Start-Sleep -Seconds 3
    }
    Fail "$target did not finish booting within $BootTimeoutSeconds seconds. Leave it running and rerun with -Serial $target -SkipBuild."
}

# --- the owner hand-off: an APK in Downloads --------------------------------

if ($Apk) {
    Invoke-Gradle @(':androidApp:assembleDebug')
    $built = Join-Path $GameDir 'androidApp\build\outputs\apk\debug\androidApp-debug.apk'
    if (-not (Test-Path -LiteralPath $built)) { Fail "Gradle succeeded but $built is missing." }
    $dest = Join-Path $env:USERPROFILE 'Downloads\byrdman-debug.apk'
    Copy-Item -LiteralPath $built -Destination $dest -Force
    $head = (Invoke-Native 'git' @('-C', $RepoRoot, 'rev-parse', '--short', 'HEAD')).Output.Trim()
    Write-Host ''
    Write-Host "Copied the debug APK of $head to $dest" -ForegroundColor Green
    # explorer.exe returns 1 on success; ignore its exit code.
    Start-Process explorer.exe -ArgumentList "/select,`"$dest`"" | Out-Null
    exit 0
}

# --- choose the emulator ---------------------------------------------------

$sdk = Resolve-SdkRoot
$adb = Join-Path $sdk 'platform-tools\adb.exe'
if (-not (Test-Path -LiteralPath $adb)) { Fail "adb not found at $adb" }

$leased = $false
if ($Serial) {
    $target = $Serial
    if ((Get-AttachedSerials) -notcontains $target) {
        Fail "$target is not attached. Lease and boot one instead: .\.claude\scripts\emulator-lease.ps1 claim -Prefer $($target -replace 'emulator-','') -Boot"
    }
    Write-Step "Using $target (-Serial)"
} else {
    if (-not $Owner) { $Owner = (Invoke-Native 'git' @('-C', $RepoRoot, 'branch', '--show-current')).Output.Trim() }
    Write-Step "Leasing an emulator (owner $Owner)"
    $leaseArgs = @{ Owner = $Owner; Boot = $true }
    if ($Prefer) { $leaseArgs.Prefer = $Prefer }
    $claimed = & $Lease claim @leaseArgs
    if ($LASTEXITCODE -ne 0 -or -not $claimed) { Fail 'No emulator could be leased and booted (see the lease output above).' }
    $target = ([string]$claimed).Trim()
    $leased = $true
    Write-Step "Leased $target"
}

Wait-ForBoot
Write-Host "    $target is up: API $(Get-Prop 'ro.build.version.sdk'), $(Get-Prop 'ro.product.cpu.abi')" -ForegroundColor DarkGray

# --- build and install -----------------------------------------------------

if ($SkipBuild) {
    Write-Step 'Skipping the build (-SkipBuild)'
    $installed = Invoke-Adb @('shell', 'pm', 'path', $ApplicationId)
    if ($installed.Output -notmatch 'package:') { Fail "$ApplicationId is not installed on $target; rerun without -SkipBuild." }
} else {
    # installDebug targets ANDROID_SERIAL; without it AGP installs to every attached device.
    $previous = $env:ANDROID_SERIAL
    $env:ANDROID_SERIAL = $target
    try { Invoke-Gradle @(':androidApp:installDebug') } finally { $env:ANDROID_SERIAL = $previous }
}

# --- launch ----------------------------------------------------------------

# Ask the device what the LAUNCHER filter resolves to, rather than trusting a compiled-in name.
$component = $FallbackActivity
$resolved = Invoke-Adb @('shell', 'cmd', 'package', 'resolve-activity', '--brief', $ApplicationId)
foreach ($line in ($resolved.Output -split "`r?`n")) {
    if ($line.Trim() -match '^[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+$') { $component = $line.Trim() }
}
Write-Step "Launching $component"
$start = Invoke-Adb @('shell', 'am', 'start', '-n', $component)
if ($start.ExitCode -ne 0 -or $start.Output -match 'Error type|does not exist|Exception') { Fail "am start failed:`n$($start.Output)" }

# am start returns before zygote forks the process; poll briefly before calling it a crash.
$appPid = ''
$deadline = (Get-Date).AddSeconds(20)
while ((Get-Date) -lt $deadline) {
    $appPid = (Invoke-Adb @('shell', 'pidof', '-s', $ApplicationId)).Output.Trim()
    if ($appPid) { break }
    Start-Sleep -Milliseconds 500
}
if (-not $appPid) { Fail "am start succeeded but $ApplicationId has no process. Crash buffer: & `"$adb`" -s $target logcat -b crash -d" }
Write-Host "Byrdman is running on $target (pid $appPid)." -ForegroundColor Green

if ($Screenshot) {
    Start-Sleep -Seconds $ScreenshotDelay
    $shot = '/sdcard/byrdman-shot.png'
    $cap = Invoke-Adb @('shell', 'screencap', '-p', $shot)
    if ($cap.ExitCode -ne 0) { Fail "screencap failed: $($cap.Output)" }
    $out = [IO.Path]::GetFullPath($Screenshot)
    $pull = Invoke-Adb @('pull', $shot, $out)
    Invoke-Adb @('shell', 'rm', '-f', $shot) | Out-Null
    if ($pull.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $out)) { Fail "adb pull failed: $($pull.Output)" }
    Write-Step "Screenshot saved to $out (read it: exit 0 is not evidence)"
    if ((Get-Prop 'ro.product.name') -like 'sdk_slim*') {
        Write-Warning "$target is an aosp_atd image, which does not render: the PNG will be solid black. Use the process, topResumedActivity and the instrumented tests as evidence, or a rendering AVD for a picture."
    }
}

Write-Host ''
Write-Host "  Logs       : & `"$adb`" -s $target logcat --pid=$appPid" -ForegroundColor DarkGray
Write-Host "  Relaunch   : .\.claude\scripts\run-emulator.ps1 -Serial $target -SkipBuild" -ForegroundColor DarkGray
if ($leased) {
    Write-Host "  When done  : .\.claude\scripts\emulator-lease.ps1 release -Serial $target" -ForegroundColor Yellow
    Write-Host "               (and if you booted it: & `"$adb`" -s $target emu kill)" -ForegroundColor DarkGray
}
Write-Host ''

if ($Logcat) {
    Write-Step "Streaming logcat for pid $appPid (Ctrl-C stops the stream, not the game)"
    & $adb -s $target logcat --pid=$appPid
}

exit 0
