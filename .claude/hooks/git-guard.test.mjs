import { test } from 'node:test'
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { decide } from './git-guard.mjs'

// `resolve` stands in for asking git which branch HEAD / a bare push lands on.
const on = (branch) => ({ cwd: '/repo', resolve: () => branch })
const action = (cmd, branch = 'v4/20-thing') => decide(cmd, on(branch)).action
const denied = (cmds, branch) => cmds.filter((c) => action(c, branch) !== 'deny')
const allowed = (cmds, branch) => cmds.filter((c) => action(c, branch) !== 'allow')

test('pushes to main are denied, however they are spelled', () => {
  assert.deepEqual(denied(['git push origin main', 'git push origin HEAD:main', 'git push --all origin', 'git push --mirror',
    'cd x && git push origin master', 'git push origin +HEAD:refs/heads/main', 'git push origin :', 'git -c push.default=matching push origin']), [])
  assert.equal(action('git push', 'main'), 'deny', 'a bare push while standing on main')
  assert.equal(decide('git push', { cwd: '/repo', resolve: () => null }).action, 'deny', 'an unknown target')
})

test('pushing your own branch is fine; force-pushing or deleting it asks; main is never forced', () => {
  assert.deepEqual(allowed(['git push -u origin tooling/x', 'git push -u origin v4/20-thing', 'git push origin HEAD', 'git push']), [])
  assert.equal(action('git push --force-with-lease origin v4/20-thing'), 'ask')
  assert.equal(action('git push origin --delete v4/20-thing'), 'ask')
  assert.deepEqual(denied(['git push -f origin main', 'git push origin --delete main', 'git push origin :main', 'git push -uf origin master']), [])
})

test('merge commits (with --admin) are allowed; squash and rebase merges are denied', () => {
  assert.deepEqual(allowed(['gh pr merge 5 --merge --admin', 'gh pr merge 5 --merge --admin --delete-branch', 'gh pr merge 5 --merge', 'gh pr merge 5 -md']), [])
  assert.deepEqual(denied(['gh pr merge 5 --squash', 'gh pr merge 5 -s', 'gh pr merge 5 --rebase', 'gh pr merge 5 -ds', 'gh pr merge 5 --squash --admin',
    'bash -c "gh pr merge 5 --squash"', 'gh api -X PUT repos/o/r/pulls/5/merge -f merge_method=squash']), [])
})

test('checking out or switching to main is denied; branching from origin/main is fine', () => {
  assert.deepEqual(denied(['git checkout main', 'git switch main', 'git checkout master', 'git -C ../x checkout main', 'cd a && git switch -f main',
    'git checkout refs/heads/main']), [])
  assert.deepEqual(allowed(['git checkout -b v4/20-thing origin/main', 'git switch -c tooling/x origin/main', 'git checkout main -- docs/ROADMAP.md',
    'git checkout v4/20-thing', 'git checkout origin/main -- file', 'git checkout -B v4/20 origin/main', 'git log main', 'git diff origin/main...HEAD']), [])
})

test('gradlew --stop and killing java are denied (shared daemons)', () => {
  assert.deepEqual(denied(['./gradlew --stop', 'cd androidApp && ../gradlew --stop', '.\\gradlew.bat --stop', 'gradlew.bat --stop', 'gradle --stop',
    'timeout 60 ./gradlew --stop', 'cmd /c "gradlew --stop"', 'taskkill /F /IM java.exe', 'taskkill /IM javaw.exe /F', 'Stop-Process -Name java -Force',
    'Get-Process java | Stop-Process -Force', 'pkill java', 'killall java', 'pkill -f GradleDaemon', 'spps -Name java']), [])
  assert.deepEqual(allowed(['./gradlew :core:jvmTest', './gradlew :androidApp:assembleDebug --stacktrace', 'taskkill /IM notepad.exe', 'Stop-Process -Id 1234',
    'echo ./gradlew --stop', 'git commit -m "never gradlew --stop or taskkill java"']), [])
})

test("adb may uninstall only byrdman's own packages", () => {
  assert.deepEqual(denied(['adb uninstall com.google.android.youtube', 'adb -s emulator-5554 uninstall com.example.other', 'adb shell pm uninstall com.other.app',
    'adb shell "pm uninstall com.other.app"', 'adb shell cmd package uninstall com.other', 'adb uninstall', 'adb uninstall com.jaypetez.byrdmanx',
    '"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" -s emulator-5556 uninstall com.android.chrome',
    'adb uninstall com.jaypetez.byrdman com.other']), [])
  assert.deepEqual(allowed(['adb uninstall com.jaypetez.byrdman', 'adb -s emulator-5562 uninstall com.jaypetez.byrdman.test',
    'adb shell pm uninstall --user 0 com.jaypetez.byrdman', 'adb devices', 'adb -s emulator-5562 install -r app.apk', 'adb shell getprop sys.boot_completed']), [])
})

test('deleting an AVD or wiping its data is denied', () => {
  assert.deepEqual(denied(['avdmanager delete avd -n byrdman_test', 'avdmanager.bat delete avd --name Medium_Phone_API_36.0',
    'emulator -avd byrdman_test -wipe-data', '"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd byrdman_test5 -no-window -wipe-data',
    "Start-Process $emu -ArgumentList '-avd byrdman_test -wipe-data'"]), [])
  assert.deepEqual(allowed(['avdmanager list avd', 'emulator -avd byrdman_test5 -no-window -no-snapshot -gpu swiftshader_indirect -memory 2048 -port 5562',
    'emulator -list-avds']), [])
})

test('words inside a message or a quoted heredoc are text, not commands', () => {
  assert.deepEqual(allowed(['git commit -m "push to main, then gh pr merge --squash"', 'echo git push origin main',
    "git commit -q -F - <<'EOF'\nSmoke: git push origin main and ./gradlew --stop are denied.\ngit checkout main\nEOF\ngit push -u origin v4/20-thing",
    "git commit -m @'\ngit push origin main\n'@"]), [])
  assert.deepEqual(denied(["git commit -F - <<'EOF'\ntext\nEOF\ngit push origin main", 'cat <<EOF\n$(git push origin main)\nEOF', 'echo $(./gradlew --stop)']), [])
})

test('a push or a stop behind a keyword, subshell, wrapper or encoded command is still judged', () => {
  assert.deepEqual(denied(['if true; then git push origin main; fi', '(git push origin main)', '{ git checkout main; }', 'timeout 5 git push origin main',
    'eval "git push origin main"', 'env -S "git push origin main"', 'sh -ec "git switch main"', 'xargs git push origin',
    `powershell -EncodedCommand ${Buffer.from('./gradlew --stop', 'utf16le').toString('base64')}`,
    "git -c alias.p='push origin HEAD:main' p"]), [])
})

// PR #108 review round 1.
const ps = (cmd, branch = 'v4/20-thing') => decide(cmd, { ...on(branch), shell: 'powershell' }).action

test('PowerShell keeps backslashes in Windows paths, so the program is still recognised', () => {
  const cmds = ['..\\gradlew.bat --stop', '& "C:\\Program Files\\Git\\cmd\\git.exe" push origin main',
    '& "$env:LOCALAPPDATA\\Android\\Sdk\\platform-tools\\adb.exe" uninstall com.other',
    '& "$env:LOCALAPPDATA\\Android\\Sdk\\emulator\\emulator.exe" -avd byrdman_test -wipe-data',
    'C:\\Users\\x\\AppData\\Local\\Android\\Sdk\\emulator\\emulator.exe -avd byrdman_test -wipe-data']
  assert.deepEqual(cmds.filter((c) => ps(c) !== 'deny'), [])
  // Bash keeps a backslash inside double quotes; unquoted it still escapes (bash runs `g\it` as git).
  assert.deepEqual(denied(['"C:\\Program Files\\Git\\cmd\\git.exe" push origin main', 'g\\it push origin main', 'git push \\\n origin main']), [])
  assert.deepEqual(['Set-Location androidApp; ..\\gradlew.bat :core:jvmTest', "git commit -m \"it's fine on main\"", 'git push -u origin tooling/x',
    '& "$env:LOCALAPPDATA\\Android\\Sdk\\platform-tools\\adb.exe" -s emulator-5554 uninstall com.jaypetez.byrdman']
    .filter((c) => ps(c) !== 'allow'), [])
})

test('a cd earlier in the line decides where HEAD and a bare push land', () => {
  const main = 'C:/git/byrdman'
  const wt = 'C:/git/byrdman/.claude/worktrees/x'
  // The main checkout is on main; anywhere else is on tooling/x.
  const at = (cwd, shell = 'bash') => ({ cwd, shell, resolve: (d) => (d.replace(/\\/g, '/').replace(/\/$/, '').toLowerCase() === main.toLowerCase() ? 'main' : 'tooling/x') })
  const act = (cmd, cwd, shell) => decide(cmd, at(cwd, shell)).action
  assert.equal(act('cd C:/git/byrdman && git push origin HEAD', wt), 'deny')
  assert.equal(act('cd /c/git/byrdman && git push', wt), 'deny', 'Git Bash drive path')
  assert.equal(act('Set-Location C:\\git\\byrdman; git push', wt, 'powershell'), 'deny')
  assert.equal(act('Push-Location C:\\git\\byrdman; git push origin HEAD', wt, 'powershell'), 'deny')
  assert.equal(act('pushd ../../.. && git push', wt), 'deny')
  assert.equal(act('cd "$WT" && git push origin HEAD', wt), 'deny', 'a cd we cannot follow makes HEAD unknown')
  assert.equal(act('cd - && git push', wt), 'deny')
  assert.equal(act('cd .claude/worktrees/x && git push -u origin HEAD', main), 'allow', 'no false deny from the main checkout')
  assert.equal(act('pushd .claude/worktrees/x && popd && git push', main), 'deny', 'popd goes back')
  assert.equal(act('cd "$WT" && git push -u origin tooling/x', wt), 'allow', 'a named branch needs no cwd')
  assert.equal(act('cd androidApp && ../gradlew :core:jvmTest', wt), 'allow')
  assert.equal(act('cd C:/git/byrdman && git -C .claude/worktrees/x push origin HEAD', wt), 'allow')
})

test('-wipe-data in the array form, and Start-Process / iex re-read', () => {
  assert.deepEqual(denied(['Start-Process emulator -ArgumentList "-avd","byrdman_test","-wipe-data"',
    'Start-Process -FilePath $emu -ArgumentList \'-avd\',\'byrdman_test\',\'-wipe-data\'']), [])
  assert.deepEqual(['iex "git push origin main"', 'Invoke-Expression -Command "git push origin main"', 'Start-Process git -ArgumentList "push origin main"',
    'Start-Process -FilePath git.exe -ArgumentList "push","origin","main"', 'saps gradlew "--stop"', 'git push origin ("main")',
    'Start-Process git -ArgumentList $a'].filter((c) => ps(c) !== 'deny'), [])
  assert.deepEqual(['Start-Process emulator -ArgumentList "-avd","byrdman_test","-no-snapshot"', 'iex "git status"',
    'Start-Process git -ArgumentList "push","-u","origin","tooling/x"'].filter((c) => ps(c) !== 'allow'), [])
})

test('git config that moves a push, and gh api writes to main, are denied', () => {
  assert.deepEqual(denied(['git config alias.pm "push origin HEAD:main"; git pm', 'git config remote.origin.push HEAD:main; git push',
    'git config --global push.default matching', 'git config set remote.origin.mirror true', 'git config --add remote.origin.push refs/heads/*:refs/heads/*',
    'gh api -X PATCH repos/o/r/git/refs/heads/main -f sha=abc', 'gh api --method=PATCH repos/o/r/git/refs/heads/master -F force=true',
    'gh api repos/o/r/git/refs -f ref=refs/heads/main -f sha=abc', 'gh api repos/o/r/merges -f base=main -f head=x',
    'gh api graphql -f query="mutation { updateRef(input: {refId: \\"main\\"}) { clientMutationId } }"']), [])
  assert.deepEqual(allowed(['git config alias.st status', 'git config --get remote.origin.push', 'git config remote.origin.push',
    'git config --unset remote.origin.push', 'git config user.name x', 'gh api repos/o/r/git/refs/heads/main', 'gh api repos/o/r/pulls/5',
    'git fetch origin main', 'git worktree add p -b b origin/main', 'gh pr merge 5 --merge --admin --match-head-commit abc123 --delete-branch',
    'git commit -m "merge main into the branch"']), [])
})

test('java killed through an object, WMI or CIM is denied', () => {
  assert.deepEqual(['Get-Process java | ForEach-Object { $_.Kill() }', 'wmic process where name="java.exe" delete',
    'wmic process where name=\'java.exe\' call terminate',
    'Get-CimInstance Win32_Process -Filter "Name=\'java.exe\'" | Invoke-CimMethod -MethodName Terminate',
    '(Get-Process -Name java).Kill()'].filter((c) => ps(c) !== 'deny'), [])
  assert.deepEqual(['Get-Process notepad | ForEach-Object { $_.Kill() }', 'Get-Process java', 'java -version'].filter((c) => ps(c) !== 'allow'), [])
})

test('the hook speaks the PreToolUse protocol on stdin/stdout', () => {
  const hook = fileURLToPath(new URL('./git-guard.mjs', import.meta.url))
  const run = (command) => execFileSync(process.execPath, [hook], { input: JSON.stringify({ tool_name: 'Bash', tool_input: { command }, cwd: process.cwd() }), encoding: 'utf8' })
  assert.match(run('./gradlew --stop'), /"permissionDecision":"deny"/)
  assert.equal(run('gh pr merge 5 --merge --admin'), '')
  assert.equal(run('git push -u origin tooling/x'), '')
  const runPs = (command) => execFileSync(process.execPath, [hook], { input: JSON.stringify({ tool_name: 'PowerShell', tool_input: { command }, cwd: process.cwd() }), encoding: 'utf8' })
  assert.match(runPs('..\\gradlew.bat --stop'), /"permissionDecision":"deny"/, 'the PowerShell tool reads backslashes as paths')
  assert.equal(runPs('Set-Location androidApp; ..\\gradlew.bat :core:jvmTest'), '')
  const bad = execFileSync(process.execPath, [hook], { input: '{not json git push origin main', encoding: 'utf8' })
  assert.match(bad, /could not read/, 'unreadable input that looks dangerous fails closed')
})

// PR #108 review round 2. The guard's worst failure is a false deny of normal work (it runs on every call).
const both = (cmd) => [action(cmd), ps(cmd)]
const skillBlock = (file, heading) => {
  const md = readFileSync(fileURLToPath(new URL(`../skills/${file}`, import.meta.url)), 'utf8')
  return /```bash\n([\s\S]*?)```/.exec(md.slice(md.indexOf(heading)))[1]
}
const replyMutation = 'gh api graphql -f query=\'mutation($t:ID!,$b:String!){addPullRequestReviewThreadReply(input:{pullRequestReviewThreadId:$t,body:$b}){comment{url}}}\' -F t=PRRT_x'

test('everyday work is allowed in both shells', () => {
  const common = ['git status', 'git log --oneline -5', 'git diff origin/main...HEAD', 'git fetch origin main', 'git worktree add ../wt -b v4/21-x origin/main',
    'git push -u origin feature/branch', 'git push', 'git push -u origin HEAD',
    'git commit -m "Merge main, push the fix, deny .Kill() on java and updateRef on main; never -wipe-data"',
    'gh pr create --title "x" --body "never push to main or kill java; updateRef main"', 'gh pr view 108', 'gh pr checks 108',
    'gh pr merge 108 --merge --admin --match-head-commit 0123456789abcdef0123456789abcdef01234567 --delete-branch',
    'gh api repos/jaypetez/byrdman/pulls/108/reviews', 'gh api -X GET repos/o/r/git/refs/heads/main',
    `${replyMutation} -f b="Fixed in abc1234: updateRef on main is denied, and .Kill() on java too; wipe-data and pm uninstall com.other stay denied."`,
    'gh api graphql -f query=\'mutation($t:ID!){resolveReviewThread(input:{threadId:$t}){thread{isResolved}}}\' -F t=PRRT_x',
    'gh pr comment 108 --body "deny wmic process where name=java.exe delete; Stop-Process java"',
    'Get-Process java | Select Id', 'Get-Process java | Select-Object Id, StartTime', 'java -version',
    'powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 list',
    'powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 release -Serial emulator-5556']
  assert.deepEqual(common.filter((c) => both(c).some((a) => a !== 'allow')).map((c) => [c, both(c)]), [])
  const bash = ['./gradlew :core:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug', 'cd androidApp && ../gradlew :core:jvmTest',
    '(cd androidApp && ../gradlew :core:jvmTest) && git push -u origin HEAD', 'ROOT=$(cd "$(dirname "$0")" && pwd); git push -u origin HEAD',
    'ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"; "$ADB" -s emulator-5556 install -r app.apk',
    '"$ADB" -s "$s" logcat -b crash -d', '"$ADB" -s "$s" uninstall com.jaypetez.byrdman', '"$ADB" -s "$s" shell pm uninstall --user 0 com.jaypetez.byrdman.test',
    '"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" -s emulator-5556 uninstall com.jaypetez.byrdman',
    'MSYS_NO_PATHCONV=1 "$ADB" -s "$s" shell ls /sdcard/', '"$ADB" -s emulator-5556 emu kill',
    's=$(powershell -NoProfile -File .claude/scripts/emulator-lease.ps1 claim -Owner "$(git branch --show-current)" -Boot) && [ -n "$s" ] \\\n  && echo "leased $s" \\\n  && ANDROID_SERIAL=$s ./gradlew :androidApp:connectedDebugAndroidTest \\\n       -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true',
    "git commit -m 'never `Stop-Process java`'", skillBlock('android-verify/SKILL.md', '## 5.')]
  assert.deepEqual(bash.filter((c) => action(c) !== 'allow'), [])
  const pwsh = ['.\\gradlew.bat :core:jvmTest', 'Set-Location androidApp; ..\\gradlew.bat :androidApp:assembleDebug', '(Set-Location androidApp); .\\gradlew.bat :core:jvmTest',
    '$adb = "$env:LOCALAPPDATA\\Android\\Sdk\\platform-tools\\adb.exe"; & $adb -s emulator-5556 install -r app.apk', '& $adb -s $s logcat -b crash -d',
    '& $adb -s $s uninstall com.jaypetez.byrdman', '.\\.claude\\scripts\\run-emulator.ps1 -Screenshot "$env:TEMP\\byrdman.png"',
    '$s = & .\\.claude\\scripts\\emulator-lease.ps1 claim -Owner v4/20 -Boot', 'git commit -m "Get-Process java | % Kill is denied"']
  assert.deepEqual(pwsh.filter((c) => ps(c) !== 'allow'), [])
})

test('the java-kill check reads only the words that run, and catches the member forms', () => {
  assert.deepEqual(['git commit -m "guard: deny .Kill() on java"', 'gh pr comment 5 --body "wmic process where name=java.exe delete"',
    `${replyMutation} -f b="(Get-Process java).Kill() is denied"`,
    "git commit -F - <<'EOF'\nGet-Process java | % Kill\nEOF", 'git commit -m "taskkill java"; Stop-Process -Id 1234']
    .filter((c) => both(c).some((a) => a !== 'allow')), [])
  assert.deepEqual(['Get-Process java | % Kill', 'Get-Process java | ForEach-Object -MemberName Kill', 'Get-Process -Name j*a | % { $_.Kill() }',
    'Get-Process -Name jav? | Stop-Process', 'Get-Process * | Stop-Process -Force', 'Get-Process java | ForEach-Object { $_.Kill() }',
    'taskkill /F /IM java.exe'].filter((c) => ps(c) !== 'deny'), [])
  assert.equal(action('kill $(pgrep java)'), 'deny')
})

test('graphql: only the query= value is judged; a ref-moving mutation is denied whatever it names', () => {
  assert.deepEqual(denied(['gh api graphql -f query=\'mutation($r:ID!,$o:GitObjectID!){updateRef(input:{refId:$r,oid:$o}){clientMutationId}}\' -F r=REF_x -F o=abc',
    'gh api graphql -f query=\'mutation{createRef(input:{repositoryId:"x",name:"refs/heads/y",oid:"a"}){ref{id}}}\'',
    'gh api graphql --raw-field=query=\'mutation{deleteRef(input:{refId:"x"}){clientMutationId}}\'',
    'gh api graphql -fquery=\'mutation{mergeBranch(input:{repositoryId:"x",base:"main",head:"y"}){clientMutationId}}\'']), [])
  assert.deepEqual(allowed([`${replyMutation} -f b="updateRef on main and mergePullRequest with squash are denied"`,
    'gh api graphql -f query=\'query{repository(owner:"o",name:"r"){ref(qualifiedName:"main"){id}}}\'']), [])
})

test('a cd inside ( ) or $( ) ends at its )', () => {
  const main = 'C:/git/byrdman'
  const at = (cwd) => ({ cwd, resolve: (d) => (d.replace(/\\/g, '/').replace(/\/$/, '').toLowerCase() === main.toLowerCase() ? 'main' : 'tooling/x') })
  const wt = 'C:/git/byrdman/.claude/worktrees/x'
  assert.equal(decide('(cd "$WT" && ./gradlew :core:jvmTest) && git push -u origin HEAD', at(wt)).action, 'allow')
  assert.equal(decide('ROOT=$(cd "$(dirname "$0")" && pwd); git push -u origin HEAD', at(wt)).action, 'allow')
  assert.equal(decide('(cd .claude/worktrees/x); git push origin HEAD', at(main)).action, 'deny', 'the cd ended with its subshell')
  assert.equal(decide('(cd C:/git/byrdman && git push origin HEAD)', at(wt)).action, 'deny', 'inside the subshell the cd holds')
  assert.equal(decide('(cd .claude/worktrees/x && git push origin HEAD)', at(main)).action, 'allow')
})

test('a program held in a variable is judged as adb; -wipe-data is denied for any program', () => {
  assert.deepEqual(denied(['"$ADB" -s e uninstall com.other.app', '"$ADB" shell pm uninstall com.other.app', '"${ADB}" -s "$s" uninstall com.android.chrome',
    '$EMU -avd byrdman_test -wipe-data']), [])
  assert.deepEqual(['& $adb uninstall com.other.app', '& $adb -s $s shell pm uninstall com.other', '& $emu -avd x -wipe-data',
    '& "$env:LOCALAPPDATA\\Android\\Sdk\\emulator\\emulator.exe" -avd byrdman_test -wipe-data'].filter((c) => ps(c) !== 'deny'), [])
})

test('tag pushes are allowed (only branches are protected); /release step 6 passes as written', () => {
  const anywhere = { cwd: 'C:/git/byrdman', resolve: () => 'main' }
  assert.equal(decide(skillBlock('release/SKILL.md', '## 6.'), anywhere).action, 'allow')
  assert.deepEqual(['git push origin "refs/tags/v$VERSION"', 'git -C C:/git/byrdman push origin refs/tags/v1.2.3', 'git push origin "v$VERSION"', 'git push origin v1.2.3']
    .filter((c) => decide(c, anywhere).action !== 'allow'), [])
  assert.deepEqual(['git push origin "$BRANCH"', 'git push origin "refs/heads/$B"', 'git push origin "refs/tags/x:refs/heads/main"', 'git push origin "m$X"']
    .filter((c) => decide(c, anywhere).action !== 'deny'), [])
  assert.equal(decide('git push -f origin refs/tags/v1.0.0', anywhere).action, 'ask')
})

test('iex / [scriptblock]::Create with a non-literal argument, GIT_DIR on a HEAD push, and a query string on a ref path are denied', () => {
  assert.deepEqual(['iex $c', "Invoke-Expression ('git push origin ' + 'main')", "& ([scriptblock]::Create('git push origin main'))",
    '& ([scriptblock]::Create($s))'].filter((c) => ps(c) !== 'deny'), [])
  assert.deepEqual(["& ([scriptblock]::Create('git status'))", 'iex "git status"'].filter((c) => ps(c) !== 'allow'), [])
  assert.deepEqual(denied(['GIT_DIR=/c/git/byrdman/.git git push', 'git --git-dir=../../../.git push', 'git --work-tree ../.. push origin HEAD',
    'export GIT_DIR=/c/git/byrdman/.git; git push', 'gh api -X PATCH repos/o/r/git/refs/heads/main?x=1 -f sha=abc']), [])
  assert.equal(ps('$env:GIT_DIR = "C:\\git\\byrdman\\.git"; git push'), 'deny')
  assert.deepEqual(allowed(['git --git-dir=../../../.git push origin tooling/x', 'git --git-dir=.git log']), [])
})
