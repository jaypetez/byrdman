---
name: coverage
description: |
  Measure line coverage of `:core` (the sim) with Kover, applied by a Gradle init script so no
  build file changes; list the files under a threshold and suggest the exact tests to add.

  TRIGGER when the user says any of: "/coverage", "coverage", "what isn't tested", "which core
  files lack tests", "test gaps in core", "kover".

  SKIP when a test is failing (use `/ci-fix`), or for `:androidApp` / device coverage (not measured:
  `:androidApp` only draws and reads input; its checks are instrumented tests).
allowed-tools: Bash, PowerShell, Read, Grep, Glob
argument-hint: "[threshold %, default 90]"
---

## 1. Run Kover on `:core`

From the repo root in your worktree (copy `local.properties` from the main checkout if missing):

```bash
./gradlew --max-workers=2 -I .claude/scripts/kover.init.gradle.kts :core:koverXmlReport :core:koverLog
```

`.claude/scripts/kover.init.gradle.kts` pulls the Kover plugin into `:core` for this build only.
`:core` is Kotlin Multiplatform: Kover measures its JVM target, so this reruns `:core:jvmTest`
(`commonTest` and `jvmTest` sources) with instrumented classes. The iOS tests are not measured.
`IntObjMapTest` runs on its own `jvmAllocationTest` task, which the script leaves uninstrumented
(it counts allocations), so `IntObjMap.kt` reads a little low. It is slow: the 2026-12-14 run
(619 tests) took 3 h 50 min on a shared machine. Run it with `run_in_background` and keep working.
`koverLog` prints the total: `application line coverage: N%` (2026-12-14 baseline 96.9%; the
files under 90% were `Cli.kt` 0%, `AsciiRenderer.kt` 51%, `Rng.kt` 80%, the generated
`LevelText.kt` 86%). Never `./gradlew --stop` or `clean` to "fix" a stuck run: other agents
share the daemons.

## 2. Per-file table

The report is `core/build/reports/kover/report.xml` (JaCoCo format). PowerShell, from
the repo root:

```powershell
$t = 90   # threshold % (the argument)
[xml]$x = Get-Content core/build/reports/kover/report.xml
$x.report.package | ForEach-Object { $p = $_.name; $_.sourcefile | ForEach-Object {
  $c = $_.counter | Where-Object type -eq 'LINE'
  if ($c) { $m = [int]$c.missed; $v = [int]$c.covered
    [pscustomobject]@{ File = "$p/$($_.name)"; Pct = [math]::Round(100 * $v / [math]::Max(1, $m + $v), 1); Missed = $m } } } } |
  Where-Object Pct -lt $t | Sort-Object Pct | Format-Table -AutoSize
```

Missed line numbers for one file: its `<line nr=".." mi="N" ci="0">` entries (mi > 0, ci = 0),
or open `core/build/reports/kover/html/index.html` after `:core:koverHtmlReport`.

Two kinds of false gap (check the tests before writing one): a line that throws, such as a failing
`require`, counts as missed even when a test makes it throw, and a line with partly missed
instructions (`mi` > 0 with `ci` > 0) is often only Kotlin's generated code. A fully missed line
(`ci` = 0) that doesn't throw is a real gap.

## 3. Suggest tests

**Think carefully** about which gaps matter. For each file under the threshold, read its missed
lines and sort them:

- **Gameplay rules** (collisions, scoring, power-up timers, save encode/decode, the level
  generator): suggest an exact test, named like the existing ones, in the file's test class
  (`core/src/commonTest/kotlin/.../<File>Test.kt`): the hand-made level or pinned seed, the inputs, and
  the asserted state. These are the ones worth writing.
- **Error paths** (corrupt save, out-of-range input): a test that feeds the bad input.
- **CLI / debug-only** (`Cli.kt`, `--watch` printing): say so and skip; don't chase the number.

Report: the total %, the table, and up to 10 concrete test suggestions, most valuable first.
Write no tests unless asked. If the user wants a test added, it must fail without the code it
covers (plant the fault, see red, restore).
