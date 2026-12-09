<#
.SYNOPSIS
    Leases one of byrdman's test emulators to one agent at a time.

.DESCRIPTION
    Several agents share the byrdman_test* AVDs. Before this script, each one was
    handed a serial by hand, and two of them landing on the same emulator broke
    both runs (an install in the middle of someone's instrumented test). A lease
    is a lock file per serial in $env:TEMP\byrdman-emulators\<serial>.lock, made
    with CreateNew so two claimants can never both win it.

        claim   [-Owner x] [-Prefer 5554] [-Boot]   print one free serial on stdout
        release -Serial emulator-NNNN               give it back
        list                                        every lease, with its owner and age
        prune                                       delete stale leases

    A lease is stale, and anyone may take it, after 6 hours or once the process
    that owns it has exited. The owner PID is the Claude Code process that ran
    this (the first claude/node ancestor), not this short-lived shell. That is
    the whole session, so a crashed subagent's lease looks alive until the 6 h
    mark: whoever knows the subagent is gone runs `release -Serial` for it
    (`list` shows each lease's owner, worktree and age). A PID of 0 means no
    ancestor was found; such a lease is judged by its age alone.

    Taking over a stale lease is atomic: under a <serial>.lock.reclaim guard
    (CreateNew) the lease is re-read, checked to be the same stale content, and
    moved to a unique name; then the new lease is made with CreateNew and read
    back to check its token is ours.

    Serials and AVDs (the test AVDs are aosp_atd API 34, and render black
    screenshots):
        emulator-5554 byrdman_test    emulator-5556 byrdman_test2
        emulator-5558 byrdman_test3   emulator-5560 byrdman_test4
        emulator-5562 byrdman_test5
    and one that renders (a Google Play image, google_apis_playstore, so no
    adb root; API 36, a 2400x1080 420 dpi phone), for
    screenshots and visual checks:
        emulator-5570 byrdman_render

    byrdman_render is only handed out when asked for (`claim -Prefer 5570`), so
    a plain claim never takes the one emulator that renders. claim prefers
    -Prefer, then serials with no emulator running (a running emulator without a
    lease may belong to an agent that does not lease yet), then running ones. If
    the claimed emulator is not running, the boot command goes to stderr; -Boot
    starts it and waits for the boot to really finish.

    Never uninstall other apps on these emulators, never -wipe-data, never delete
    an AVD (the git-guard hook refuses all three).

.PARAMETER LockDir
    Where the lock files live. Default $env:BYRDMAN_LEASE_DIR, else
    $env:TEMP\byrdman-emulators. Tests point it at a scratch directory.

.EXAMPLE
    $serial = & .\.claude\scripts\emulator-lease.ps1 claim -Owner v4/20 -Boot
    # ... ANDROID_SERIAL=$serial ./gradlew :app:connectedDebugAndroidTest ...
    & .\.claude\scripts\emulator-lease.ps1 release -Serial $serial

.EXAMPLE
    # Screenshots or a visual check: the rendering AVD, asked for by name.
    s=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner v4/28 -Prefer 5570 -Boot) && [ -n "$s" ] && echo "leased $s"

.EXAMPLE
    # From Git Bash, claim and use in ONE call (tool calls don't share variables):
    s=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner "$(git branch --show-current)" -Boot) && [ -n "$s" ] \
      && (cd android-game && ANDROID_SERIAL=$s ./gradlew :app:connectedDebugAndroidTest)

.NOTES
    Exit status: 0 done, 1 nothing free (claim) or no such lease (release), 2 usage or environment.
#>
[CmdletBinding()]
param(
    [Parameter(Position = 0, Mandatory = $true)]
    [ValidateSet('claim', 'release', 'list', 'prune')]
    [string]$Action,
    [string]$Owner,
    [string]$Prefer,
    [string]$Serial,
    [switch]$Boot,
    [string]$LockDir,
    [int]$StaleHours = 6,
    [int]$BootTimeoutSeconds = 300
)

$ErrorActionPreference = 'Stop'

$Avds = [ordered]@{
    'emulator-5554' = 'byrdman_test'
    'emulator-5556' = 'byrdman_test2'
    'emulator-5558' = 'byrdman_test3'
    'emulator-5560' = 'byrdman_test4'
    'emulator-5562' = 'byrdman_test5'
    'emulator-5570' = 'byrdman_render'
}

# Claimed only when asked for with -Prefer: the one AVD whose screenshots render (google_apis_playstore: no adb root).
$OnRequest = @('emulator-5570')

if (-not $LockDir) {
    $LockDir = if ($env:BYRDMAN_LEASE_DIR) { $env:BYRDMAN_LEASE_DIR } else { Join-Path $env:TEMP 'byrdman-emulators' }
}
$Sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$Adb = Join-Path $Sdk 'platform-tools\adb.exe'
$Emulator = Join-Path $Sdk 'emulator\emulator.exe'

function Write-Err([string]$Message) { [Console]::Error.WriteLine($Message) }

function ConvertTo-Serial([string]$Value) {
    if (-not $Value) { return $null }
    if ($Value -match '^\d+$') { return "emulator-$Value" }
    return $Value
}

function Get-LockPath([string]$S) { Join-Path $LockDir "$S.lock" }

# The Claude Code process behind this shell: Bash/PowerShell tool calls are short-lived,
# so their own PIDs say nothing about whether the agent is still working.
function Get-OwnerPid {
    $id = $PID
    for ($n = 0; $n -lt 12 -and $id; $n++) {
        $p = Get-CimInstance Win32_Process -Filter "ProcessId=$id" -ErrorAction SilentlyContinue
        if (-not $p) { break }
        if ($n -gt 0 -and $p.Name -match '^(claude|node)(\.exe)?$') { return [int]$p.ProcessId }
        $id = $p.ParentProcessId
    }
    return 0
}

# Alive is $true / $false, or $null when the lease has no owner PID (0: no claude/node
# ancestor was found). An unknown owner is judged by age alone.
function Read-Lease([string]$S) {
    $path = Get-LockPath $S
    if (-not (Test-Path -LiteralPath $path)) { return $null }
    $raw = $null
    try { $raw = [IO.File]::ReadAllText($path) } catch { $raw = $null }
    $lease = $null
    if ($raw) { try { $lease = $raw | ConvertFrom-Json } catch { $lease = $null } }
    $age = $null
    $alive = $null
    if ($lease) {
        try {
            $claimed = [DateTime]::Parse($lease.claimedAt, [Globalization.CultureInfo]::InvariantCulture, [Globalization.DateTimeStyles]::RoundtripKind)
            $age = (Get-Date).ToUniversalTime() - $claimed.ToUniversalTime()
        } catch { $age = $null }
        if ($lease.pid -and [int]$lease.pid -gt 0) { $alive = [bool](Get-Process -Id $lease.pid -ErrorAction SilentlyContinue) }
        $stale = (-not $age) -or ($age.TotalHours -ge $StaleHours) -or ($alive -eq $false)
    } else {
        # Unreadable: possibly a claimant still writing it (CreateNew, then write). Only an old one is stale.
        try { $written = (Get-Item -LiteralPath $path -ErrorAction Stop).LastWriteTimeUtc } catch { return $null }
        $age = (Get-Date).ToUniversalTime() - $written
        $stale = $age.TotalSeconds -ge 60
    }
    [pscustomobject]@{ Serial = $S; Path = $path; Raw = $raw; Lease = $lease; Age = $age; Alive = $alive; Stale = $stale }
}

# Take a stale lease away without ever deleting a fresh one. Two claimants can both read
# the same lease as stale; a plain Remove-Item by the slower one would delete the lease the
# faster one just created. So: hold <serial>.reclaim (CreateNew) while re-reading the lease,
# check it is still the same stale content, and move it to a unique name (a failed move means
# someone else got there). Returns 'reclaimed' when this call moved the stale lease away,
# 'gone' when it had already gone (another claimant reclaimed it), and $null when the serial
# is not free (a fresh lease replaced it, or another reclaim is in progress).
function Remove-StaleLease($Stale, [switch]$Retried) {
    $guard = "$($Stale.Path).reclaim"
    try {
        $g = [IO.File]::Open($guard, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
        $g.Close()
    } catch [IO.IOException] {
        # A reclaimer that died mid-reclaim leaves its guard; one older than 2 minutes is abandoned:
        # remove it and try once more, so this claim still gets the stale lease.
        try { $old = ((Get-Date).ToUniversalTime() - (Get-Item -LiteralPath $guard -ErrorAction Stop).LastWriteTimeUtc).TotalMinutes -ge 2 } catch { $old = $false }
        if ($old -and -not $Retried) {
            Remove-Item -LiteralPath $guard -Force -ErrorAction SilentlyContinue
            return (Remove-StaleLease $Stale -Retried)
        }
        return $null
    }
    try {
        $now = Read-Lease $Stale.Serial
        if (-not $now) { return 'gone' }
        if (-not $now.Stale -or $now.Raw -ne $Stale.Raw) { return $null } # replaced by a fresh lease
        $tomb = "$($Stale.Path).stale-$([guid]::NewGuid().ToString('N'))"
        try { [IO.File]::Move($Stale.Path, $tomb) } catch { return $null }
        Remove-Item -LiteralPath $tomb -Force -ErrorAction SilentlyContinue
        return 'reclaimed'
    } finally {
        Remove-Item -LiteralPath $guard -Force -ErrorAction SilentlyContinue
    }
}

# Returns the new lease's token, or $null when the serial is already leased.
function New-Lease([string]$S) {
    $token = [guid]::NewGuid().ToString('N')
    $body = [ordered]@{
        serial    = $S
        avd       = $Avds[$S]
        owner     = $(if ($Owner) { $Owner } else { Split-Path -Leaf (Get-Location).Path })
        pid       = Get-OwnerPid
        worktree  = (Get-Location).Path
        claimedAt = (Get-Date).ToUniversalTime().ToString('o')
        token     = $token
    } | ConvertTo-Json -Compress
    $bytes = (New-Object Text.UTF8Encoding $false).GetBytes($body)
    try {
        # CreateNew is the lock: it fails if the file exists, atomically, even across processes.
        $stream = [IO.File]::Open((Get-LockPath $S), [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
    } catch [IO.IOException] {
        return $null
    }
    try { $stream.Write($bytes, 0, $bytes.Length) } finally { $stream.Close() }
    return $token
}

# Windows PowerShell 5.1 turns a native program's stderr into a terminating error under
# ErrorActionPreference Stop (`adb: device offline` while booting), so adb runs under Continue.
function Get-Running {
    $ErrorActionPreference = 'Continue'
    if (-not (Test-Path -LiteralPath $Adb)) { return @() }
    $out = & $Adb devices 2>$null
    $serials = @()
    foreach ($line in $out) { if ($line -match '^(emulator-\d+)\s+(device|offline)$') { $serials += $Matches[1] } }
    return , $serials
}

function Get-Prop([string]$S, [string]$Name) {
    $ErrorActionPreference = 'Continue'
    $value = & $Adb -s $S shell getprop $Name 2>$null
    if ($LASTEXITCODE -ne 0) { return '' }
    return ([string]$value).Trim()
}

function Get-BootCommand([string]$S) {
    $port = $S -replace '^emulator-', ''
    return "`"$Emulator`" -avd $($Avds[$S]) -no-window -no-snapshot -gpu swiftshader_indirect -memory 2048 -port $port"
}

function Start-Emulator([string]$S) {
    $port = $S -replace '^emulator-', ''
    $emuArgs = @('-avd', $Avds[$S], '-no-window', '-no-snapshot', '-gpu', 'swiftshader_indirect', '-memory', '2048', '-port', $port)
    Write-Err "booting $($Avds[$S]) on $S"
    # emulator.exe resolves its libraries relative to its own directory.
    Start-Process -FilePath $Emulator -ArgumentList $emuArgs -WorkingDirectory (Split-Path -Parent $Emulator) -WindowStyle Hidden | Out-Null
    $deadline = (Get-Date).AddSeconds($BootTimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 3
        if ((Get-Running) -notcontains $S) { continue }
        # sys.boot_completed can be 1 while the boot animation still runs; wait for both.
        if ((Get-Prop $S 'sys.boot_completed') -eq '1' -and (Get-Prop $S 'init.svc.bootanim') -ne 'running') { return $true }
    }
    return $false
}

New-Item -ItemType Directory -Force -Path $LockDir | Out-Null

switch ($Action) {
    'claim' {
        $running = Get-Running
        $preferred = ConvertTo-Serial $Prefer
        if ($preferred -and -not $Avds.Contains($preferred)) { Write-Err "unknown serial $preferred (known: $($Avds.Keys -join ', '))"; exit 2 }
        $order = @()
        if ($preferred) { $order += $preferred }
        # Asked for the rendering AVD: that one or nothing (a test AVD's screenshots are black).
        # Otherwise every test AVD, never one handed out only on request.
        $pool = @()
        if (-not ($preferred -and $OnRequest -contains $preferred)) {
            $pool = @($Avds.Keys | Where-Object { $_ -ne $preferred -and $OnRequest -notcontains $_ })
        }
        $order += @($pool | Where-Object { $running -notcontains $_ })
        $order += @($pool | Where-Object { $running -contains $_ })
        foreach ($s in $order) {
            $existing = Read-Lease $s
            if ($existing) {
                if (-not $existing.Stale) { continue }
                # Tests widen the race window here (two claimants that both read the lease as stale).
                if ($env:BYRDMAN_LEASE_RACE_MS) { Start-Sleep -Milliseconds ([int]$env:BYRDMAN_LEASE_RACE_MS) }
                $reclaim = Remove-StaleLease $existing
                if (-not $reclaim) { continue } # someone else holds or is reclaiming it
                if ($reclaim -eq 'reclaimed') { Write-Err "reclaimed stale lease on $s (owner $($existing.Lease.owner))" }
            }
            $token = New-Lease $s
            if (-not $token) { continue } # someone else won the race
            # Belt and braces: the file on disk must be ours.
            $mine = Read-Lease $s
            if (-not $mine -or -not $mine.Lease -or $mine.Lease.token -ne $token) { Write-Err "lost the race for $s"; continue }
            if ($running -notcontains $s) {
                if ($Boot) {
                    $booted = $false
                    try { $booted = Start-Emulator $s } catch {
                        Remove-Item -LiteralPath (Get-LockPath $s) -Force -ErrorAction SilentlyContinue
                        Write-Err "booting $s failed: $($_.Exception.Message); lease released"
                        exit 2
                    }
                    if (-not $booted) {
                        Write-Err "$s did not finish booting in $BootTimeoutSeconds s; the lease is kept. Release it with: release -Serial $s"
                        exit 2
                    }
                } else {
                    Write-Err "$s is not running. Boot it (background), then poll sys.boot_completed and init.svc.bootanim:"
                    Write-Err "  $(Get-BootCommand $s)"
                }
            } elseif (-not $existing) {
                Write-Err "note: $s was already running with no lease; check nobody else is using it"
            }
            Write-Output $s
            exit 0
        }
        if ($preferred -and $OnRequest -contains $preferred) {
            Write-Err "$preferred ($($Avds[$preferred])) is leased, and only it renders. Run 'list', wait, or 'prune'."
        } else {
            Write-Err "no free emulator: every serial is leased. Run 'list', wait, or 'prune'."
        }
        exit 1
    }
    'release' {
        $s = ConvertTo-Serial $Serial
        if (-not $s) { Write-Err 'release needs -Serial emulator-NNNN'; exit 2 }
        $path = Get-LockPath $s
        if (-not (Test-Path -LiteralPath $path)) { Write-Err "no lease on $s"; exit 1 }
        Remove-Item -LiteralPath $path -Force
        Write-Err "released $s"
        exit 0
    }
    'list' {
        $any = $false
        foreach ($s in $Avds.Keys) {
            $l = Read-Lease $s
            if (-not $l) { continue }
            $any = $true
            $age = if ($l.Age) { '{0:N1}h' -f $l.Age.TotalHours } else { '?' }
            $state = if ($l.Stale) { 'STALE' } else { 'held' }
            $alive = if ($null -eq $l.Alive) { '(unknown: age only)' } elseif ($l.Alive) { '' } else { '(dead)' }
            Write-Output ("{0}  {1,-6} owner={2} pid={3}{4} age={5} worktree={6}" -f $s, $state, $l.Lease.owner, $l.Lease.pid, $alive, $age, $l.Lease.worktree)
        }
        if (-not $any) { Write-Err 'no leases' }
        exit 0
    }
    'prune' {
        foreach ($s in $Avds.Keys) {
            $l = Read-Lease $s
            if ($l -and $l.Stale -and ((Remove-StaleLease $l) -eq 'reclaimed')) {
                Write-Output "pruned $s (owner $($l.Lease.owner))"
            }
        }
        exit 0
    }
}
