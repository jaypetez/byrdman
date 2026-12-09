#!/usr/bin/env bash
# Temp-dir run of the lease script: plain claims never take 5570; -Prefer 5570 gets it or nothing.
cd "$(dirname "$0")/../.." || exit 2
L=$(mktemp -d)
P="powershell -NoProfile -File .claude/scripts/emulator-lease.ps1"
fail=0
ok() { echo "ok   $1"; }
bad() { echo "FAIL $1"; fail=1; }
got=()
for i in 1 2 3 4 5; do s=$($P claim -Owner t$i -LockDir "$L" 2>/dev/null); got+=("$s"); done
echo "plain claims: ${got[*]}"
[[ " ${got[*]} " != *"emulator-5570"* ]] && ok "five plain claims skip 5570" || bad "a plain claim took 5570"
s=$($P claim -Owner t6 -LockDir "$L" 2>/dev/null); rc=$?
[ -z "$s" ] && [ $rc -eq 1 ] && ok "sixth plain claim: nothing free (rc $rc), 5570 not handed out" || bad "sixth plain claim got '$s' rc $rc"
s=$($P claim -Owner r1 -Prefer 5570 -LockDir "$L" 2>/dev/null)
[ "$s" = "emulator-5570" ] && ok "-Prefer 5570 gets emulator-5570" || bad "-Prefer 5570 got '$s'"
$P release -Serial emulator-5554 -LockDir "$L" 2>/dev/null
s=$($P claim -Owner r2 -Prefer 5570 -LockDir "$L" 2>"$L/err"); rc=$?
[ -z "$s" ] && [ $rc -eq 1 ] && grep -q "only it renders" "$L/err" && ok "-Prefer 5570 while leased: nothing, no fallback to 5554 (rc $rc)" || bad "-Prefer 5570 while leased got '$s' rc $rc"
$P list -LockDir "$L" 2>/dev/null | grep -qE "emulator-5570 +held +owner=r1" && ok "list shows the 5570 lease" || bad "list misses 5570"
$P release -Serial 5570 -LockDir "$L" 2>/dev/null && ok "release 5570" || bad "release 5570"
s=$($P claim -Owner t7 -Prefer 5556 -LockDir "$L" 2>/dev/null)
[ "$s" = "emulator-5554" ] && ok "-Prefer a held test AVD falls back to a free test AVD" || bad "fallback got '$s'"
rm -rf "$L"
exit $fail
