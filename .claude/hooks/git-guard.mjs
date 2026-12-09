#!/usr/bin/env node
/**
 * PreToolUse on Bash|PowerShell, in every session: what byrdman's agents must
 * never run, refused before it runs.
 *
 * Design principle: this catches ACCIDENTAL rule-breaking by well-meaning agents;
 * it is not a sandbox against deliberate evasion. It runs on every Bash and
 * PowerShell call, so a false deny of normal work is the worst failure it can
 * have: judge only the words a shell would execute (never a commit message, a PR
 * or reply body, or a heredoc), and keep the everyday-commands test green.
 *
 *   deny   git: a push that lands on main or master (or whose target can't be
 *          worked out), --all / --mirror / a bare ":", inline config that moves
 *          where a push lands, `git checkout main` / `git switch main`,
 *          `git config` that sets push.default / remote.*.push / a pushing alias
 *          (HEAD and bare pushes resolve where an earlier cd / Set-Location /
 *          pushd in the same line left the shell; one it can't follow denies)
 *          (a `cd` inside bash's `( )` / `$( )` ends at its `)`; a bare or HEAD
 *          push under GIT_DIR / --git-dir / --work-tree denies)
 *          gh: a squash or rebase merge (this repo uses merge commits), an API
 *          write to refs/heads/main, a graphql query= that names a ref-moving
 *          mutation (updateRef, createRef, deleteRef, mergeBranch,
 *          createCommitOnBranch); only the query= value is read, never body fields
 *          shared machine: `gradlew --stop` (other agents share the daemons),
 *          killing java (taskkill, Stop-Process, kill, pkill, killall, .Kill(),
 *          `% Kill`, WMI/CIM Terminate, wmic, or a wildcard name matching java),
 *          judged per pipeline and never in git/gh/echo arguments,
 *          `uninstall` / `pm uninstall` of any package that is not byrdman's by
 *          adb or by an unresolved program (`"$ADB"`, `& $adb`),
 *          `avdmanager delete`, -wipe-data passed to any program
 *   ask    a force-push or delete of any other branch
 *   allow  everything else, `gh pr merge --merge --admin` included (the owner
 *          asked for admin merges, after /batch-pr's gates), and tag pushes
 *          (`refs/tags/...`, even with a variable suffix): only branches are protected
 *
 * The shell reading is guard-parse.mjs (quotes, separators, comments, heredocs,
 * wrappers, substitutions; PowerShell tool input keeps backslashes as path characters).
 * `iex` / `Invoke-Expression` / `[scriptblock]::Create` strings and
 * `Start-Process <judged> -ArgumentList` are read again as commands; when their
 * argument isn't a literal string they deny. Registered as `node ... || exit 2`, so a missing node blocks
 * loudly instead of failing open. On an internal error it denies only when the
 * raw text looks dangerous; anything else is let through.
 *
 * Adapted from blissfullypassing's .claude/hooks/git-guard.mjs and its burndown
 * guard (same author); the projects.json milestone branches and the merged-PR
 * lookup were dropped.
 */

import { execFileSync } from 'node:child_process'
import { appendFileSync, readFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { isAbsolute, join, resolve } from 'node:path'
import { pathToFileURL } from 'node:url'
import {
  ALIAS_CONFIG, PS_ENCODED, PUSH_CONFIG, WRAPPERS, base, commandStart, environmentConfig, gitCall,
  parsePush, refspec, segments, stripHeredocs, substitutions, unresolvable,
} from './guard-parse.mjs'

const MAIN_BRANCHES = new Set(['main', 'master'])
/** byrdman's app and its instrumented-test APK. Everything else on the emulators belongs to someone else. */
export const OWN_PACKAGE = /^com\.jaypetez\.byrdman(\.[A-Za-z0-9_.]+)?$/
const DANGER = /\bgit(\.exe)?\b[^\n]*\b(push|checkout|switch)\b|\bgh\b[^\n]*\bmerge\b|--stop\b|\b(taskkill|stop-process|spps|pkill|killall|kill)\b|\buninstall\b|\bavdmanager\b|-wipe-data|\b(iex|invoke-expression|wmic|terminate)\b|\.kill\s*\(|git\/refs|\bconfig\b[^\n]*\b(alias|push)/i

// Programs this guard judges. A wrapper (`timeout 60 ./gradlew --stop`) is looked through to these.
const KILLERS = new Set(['taskkill', 'stop-process', 'spps', 'kill', 'pkill', 'killall'])
const JUDGED = new Set(['git', 'gh', 'eval', 'iex', 'invoke-expression', 'gradlew', 'gradle', 'adb', 'avdmanager', 'emulator', 'start-process', 'saps', ...KILLERS])
const isHead = (w) => JUDGED.has(base(w)) || Object.hasOwn(WRAPPERS, base(w))
const JAVA = /(^|[\s'"=,(])javaw?(\.exe)?([\s'"*,)]|$)|\bjava\*|GradleDaemon|GradleWorkerMain/i

// ----- git push -----

function git(args, cwd) {
  return execFileSync('git', args, { cwd, timeout: 3000, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim()
}

/** The branch a bare push or `HEAD` would land on: @{push}, else the current branch. Null when we can't tell. */
export function defaultDestination(cwd, run = git) {
  try { return run(['rev-parse', '--abbrev-ref', '@{push}'], cwd).replace(/^[^/]+\//, '') } catch { /* no upstream */ }
  try {
    const b = run(['rev-parse', '--abbrev-ref', 'HEAD'], cwd)
    return b === 'HEAD' ? null : b
  } catch { return null }
}

// `refs/tags/<anything>` (a variable suffix included), or `v$VERSION` / `v1.2.$PATCH`: names that can't be
// a branch called main. `..` is never in a valid ref name, so it can't climb back into refs/heads.
const isTag = (dst) => !dst.includes('..') && (/^refs\/tags\/[^:]+$/.test(dst) || /^v[0-9.]*\$\{?[A-Za-z_][A-Za-z0-9_]*\}?$/.test(dst))

function decidePush(call, ctx, viaXargs = false, cut = false) {
  const p = parsePush(call.rest)
  // ctx.cwd is null after a `cd` we couldn't follow (`cd "$WT"`): then only an absolute -C tells us where.
  const where = call.path && (ctx.cwd != null || isAbsolute(call.path)) ? resolve(ctx.cwd ?? '/', call.path) : ctx.cwd
  if (cut) return { action: 'deny', reason: "Part of this push is inside ( ), so where it lands can't be told. Spell the branch out." }
  if (p.all) return { action: 'deny', reason: 'git push --all/--mirror can land on main. Push the branch by name.' }
  if (viaXargs) return { action: 'deny', reason: "xargs adds words to the push from its input, so where it lands can't be told. Spell the push out." }
  const set = (call.config ?? []).find((n) => PUSH_CONFIG.test(n))
  if (set) return { action: 'deny', reason: `Setting ${set} inline changes where the push lands, which can be main. Push the branch by name without it.` }
  if (p.refspecs.some((r) => r === ':' || r === '+:')) return { action: 'deny', reason: 'A bare ":" pushes every matching branch, main included. Push the branch by name.' }
  const specs = p.refspecs.length ? p.refspecs.map(refspec) : [{ src: 'HEAD', dst: 'HEAD', force: false, delete: false }]
  let asked = null
  for (const s of specs) {
    let dst = s.dst
    // Only branches are protected, so a tag push is fine, even `refs/tags/v$VERSION` (/release step 6).
    if (isTag(dst) && !s.src.includes('*')) {
      if (p.force || s.force || p.del || s.delete) asked = { action: 'ask', reason: `Force-push or delete of tag ${dst}. Never move or delete a released tag.` }
      continue
    }
    if (unresolvable(dst)) return { action: 'deny', reason: `Can't tell where "${dst}" pushes - spell the branch out.` }
    if (s.src.includes('*') || dst.includes('*')) return { action: 'deny', reason: `"${s.src}${s.src === dst ? '' : `:${dst}`}" is a pattern that can match main. Push the branch by name.` }
    if (dst === 'HEAD') {
      if (call.gitDir || ctx.gitDirEnv) return { action: 'deny', reason: "GIT_DIR / --git-dir / --work-tree point git at another repository, so which branch HEAD pushes to can't be told. Spell the branch out." }
      if (where == null) return { action: 'deny', reason: "An earlier cd went somewhere that can't be worked out, so which branch HEAD pushes to can't be told. Spell the branch out." }
      dst = (ctx.resolve ?? defaultDestination)(where)
      if (!dst) return { action: 'deny', reason: "Can't tell which branch HEAD would push to - spell the branch out." }
    }
    if (MAIN_BRANCHES.has(dst)) return { action: 'deny', reason: `Never push to ${dst}. Push a branch and open a PR (/batch-pr).` }
    if (p.force || s.force || p.del || s.delete) asked = { action: 'ask', reason: `Force-push or delete of ${dst}. Confirm this is your own branch and nobody has pulled it.` }
  }
  return asked ?? { action: 'allow' }
}

// ----- git checkout / switch main -----

// Options that take the next word as their value, so the word after is not the branch.
const CHECKOUT_NEW = new Set(['-b', '-B', '--orphan', '-c', '-C', '--create', '--force-create'])
const CHECKOUT_WITH_ARG = new Set(['--conflict', '--pathspec-from-file'])

/** `git checkout main` / `git switch main` (main is checked out in C:/git/byrdman; never move a worktree onto it). */
function decideCheckout(call) {
  const positional = []
  for (let k = 0; k < call.rest.length; k++) {
    const w = call.rest[k]
    if (w === '--') return null // `git checkout main -- path` restores files; it does not switch
    if (CHECKOUT_NEW.has(w) || /^--(orphan|create|force-create)=/.test(w)) return null // creating a branch; main is only its start point
    if (CHECKOUT_WITH_ARG.has(w)) { k++; continue }
    if (w.startsWith('-')) continue
    positional.push(w)
  }
  const target = (positional[0] ?? '').replace(/^refs\/heads\//, '')
  if (positional.length === 1 && MAIN_BRANCHES.has(target))
    return { action: 'deny', reason: `Never \`git ${call.sub} ${target}\`: main stays checked out in the main checkout only. Sync with \`git fetch origin\`; branch with \`git worktree add <path> -b <branch> origin/main\`.` }
  return null
}

// ----- gh merges -----

// gh reads a single-dash bundle letter by letter (`-ds` is `-d -s`) until a letter that takes a
// value (-b body, -F body file, -t subject, -A author email) or `=`; long booleans take `=value`.
const isSquashOrRebase = (w) => {
  if (/^--(squash|rebase)(=.*)?$/.test(w)) return true
  if (!/^-[^-]/.test(w)) return false
  for (const c of w.slice(1)) {
    if (c === 's' || c === 'r') return true
    if (c === '=' || 'bFtA'.includes(c)) return false
  }
  return false
}

/**
 * The `query=` values of a `gh api graphql` call (`-f query=...`, `-fquery=...`, `--raw-field=query=...`).
 * Only these are judged: the other fields are variables, and a reply or review body is text.
 */
function graphqlQueries(words) {
  const out = []
  for (let k = 0; k < words.length; k++) {
    const w = words[k]
    let v = null
    if (/^(-f|-F|--field|--raw-field)$/.test(w)) v = words[++k] ?? ''
    else v = /^(?:-[fF]|--(?:raw-)?field=)(.*)$/s.exec(w)?.[1] ?? null
    if (v?.startsWith('query=')) out.push(v.slice('query='.length))
  }
  return out
}

function decideGh(words) {
  const [, a, b] = words
  const all = words.join(' ')
  const msg = { action: 'deny', reason: 'Merge commits only in this repo: `gh pr merge <N> --merge --admin`, never squash or rebase.' }
  if (a === 'pr' && b === 'merge') return words.some(isSquashOrRebase) ? msg : null
  if (a !== 'api') return null
  const merging = graphqlQueries(words).some((q) => /mergePullRequest|enablePullRequestAutoMerge/.test(q)) || words.some((w) => /\/pulls\/\d+\/merge\b/.test(w))
  if (merging && /squash|rebase/i.test(all)) return msg
  return null
}

// ----- the shared machine: Gradle daemons, java, emulators -----

// Programs whose arguments are text to print or search, never a command: a word there is not run.
const TEXT = new Set(['git', 'gh', 'echo', 'printf', 'write-output', 'write-host', 'write-error', 'write-warning', 'write-verbose', 'grep', 'rg', 'findstr', 'select-string', 'sls'])

function decideMachine(head, words, unresolved) {
  if ((head === 'gradlew' || head === 'gradle') && words.includes('--stop'))
    return { action: 'deny', reason: 'Never `gradlew --stop`: other agents share the Gradle daemons. Leave them running.' }
  // `"$ADB" uninstall x` / `& $adb ...`: a program held in a variable could be adb, so it is judged as adb.
  if (head === 'adb' || unresolved) {
    const at = words.findIndex((w) => w === 'uninstall')
    if (at > 0) {
      const pkgs = words.slice(at + 1).filter((w, k, all) => !w.startsWith('-') && all[k - 1] !== '--user')
      const other = pkgs.find((p) => !OWN_PACKAGE.test(p))
      if (!pkgs.length || other)
        return { action: 'deny', reason: `Never uninstall ${other ?? 'an unnamed package'}: only com.jaypetez.byrdman (and its .test APK) may be uninstalled. The emulators hold the owner's other apps.` }
    }
    // `adb shell "pm uninstall x"`: the quoted shell command is one word; read it as a command line.
    const sh = words.indexOf('shell')
    if (sh > 0 && sh + 1 < words.length) {
      const inner = words.slice(sh + 1).join(' ')
      if (/\buninstall\b/.test(inner) && !words.slice(sh + 1).includes('uninstall')) return decideMachine('adb', ['adb', ...inner.split(/\s+/)])
    }
  }
  if (head === 'avdmanager' && words.some((w) => /^delete$/i.test(w)))
    return { action: 'deny', reason: 'Never delete an AVD: byrdman_test* and the owner\'s Medium_Phone are shared.' }
  // Only the emulator takes -wipe-data, so it is refused whatever runs it (`& $emu`, Start-Process, a full path).
  // PowerShell's array form, `-ArgumentList "-avd","x","-wipe-data"`, reaches here as one word joined by commas.
  if (!TEXT.has(head) && words.some((w) => /(^|[\s,])-wipe-data\b/i.test(w)))
    return { action: 'deny', reason: 'Never boot with -wipe-data: it erases the shared AVD. Use -no-snapshot.' }
  return null
}

// Killing without a killer program: a .NET object's Kill() (or `% Kill`, `-MemberName Kill`),
// WMI/CIM Terminate, or wmic.
const OBJECT_KILL = /\.Kill\s*\(|\.Terminate\s*\(|(^|\s)(%|foreach-object|foreach)\s+(-m[a-z]*:?\s+)?Kill(\s|$)|-MemberName:?\s+Kill\b|\b(Invoke-CimMethod|Invoke-WmiMethod)\b[^\n]*\bTerminate\b|\bwmic\b[^\n]*\b(delete|terminate)\b/i
const NEVER_KILL_JAVA = { action: 'deny', reason: 'Never kill java: the Gradle daemons are shared with other agents.' }

/** A process-name wildcard (`j*a`, `*`, `jav?`) that would match java. */
const globMatchesJava = (w) => {
  const re = new RegExp(`^${w.replace(/[.+^${}()|[\]\\]/g, '\\$&').replace(/\*/g, '.*').replace(/\?/g, '.')}$`, 'i')
  return ['java', 'javaw', 'java.exe', 'javaw.exe'].some((n) => re.test(n))
}

/**
 * Whether a pipeline kills java. Read per pipeline (segments joined by `|` or cut by parentheses,
 * as in `(Get-Process java).Kill()` or `% { $_.Kill() }`), from the words that run: a git or gh
 * call's arguments (a commit message, a PR or reply body) and echo's are text, so only their
 * program name is kept.
 */
function killsJava(segs) {
  const groups = [[]]
  for (const words of segs) { groups.at(-1).push(words); if (!['|', '(', ')'].includes(words.end)) groups.push([]) }
  for (const group of groups) {
    const parts = []
    let killer = false
    let glob = false
    for (const words of group) {
      const { i } = commandStart(words, isHead)
      const head = base(words[i] ?? '')
      if (KILLERS.has(head)) killer = true
      const run = TEXT.has(head) ? words.slice(0, i + 1) : words
      if (run.some((w) => /[*?]/.test(w) && !w.startsWith('-') && globMatchesJava(w))) glob = true
      parts.push(run.join(' '), words.end ?? '')
    }
    const text = parts.join(' ')
    if ((killer || OBJECT_KILL.test(text)) && (glob || JAVA.test(text))) return true
  }
  return false
}

// ----- config and API calls that move where a push lands -----

// `git config` options that take the next word as their value, and the ones that only read or remove.
const CONFIG_WITH_ARG = new Set(['-f', '--file', '--blob', '--type', '--default', '--comment', '--value', '-t'])
const CONFIG_READ = /^(--get|--get-all|--get-regexp|--get-urlmatch|--get-color|--get-colorbool|-l|--list|--unset|--unset-all|--remove-section|--rename-section|--show-origin|--show-scope|--name-only|-e|--edit)$/

/**
 * `git config alias.pm "push origin HEAD:main"` then `git pm`, or `git config remote.origin.push
 * HEAD:main` then `git push`: the write itself is refused, since the later command (in this line or
 * a later one) looks harmless. Setting push.default / remote.*.push / pushurl / mirror is refused
 * outright; an alias only when its value mentions push.
 */
function decideConfig(rest) {
  const positional = []
  let read = false
  let verb = null
  for (let k = 0; k < rest.length; k++) {
    const w = rest[k]
    if (CONFIG_READ.test(w)) { read = true; continue }
    if (CONFIG_WITH_ARG.has(w)) { k++; continue }
    if (w.startsWith('-')) continue
    positional.push(w)
  }
  // git 2.46+: `git config set <name> <value>`, `git config get <name>`, ...
  if (['set', 'get', 'list', 'unset', 'edit', 'rename-section', 'remove-section'].includes(positional[0])) verb = positional.shift()
  if (read || (verb && verb !== 'set')) return null
  const [name = '', value] = positional
  if (value === undefined) return null // a read
  if (PUSH_CONFIG.test(name)) return { action: 'deny', reason: `Setting ${name} changes where later pushes land, which can be main. Push the branch by name instead.` }
  if (ALIAS_CONFIG.test(name) && /\bpush\b/i.test(value)) return { action: 'deny', reason: `An alias that pushes (${name}) hides the push from this guard. Run git push itself.` }
  return null
}

const API_FIELDS = /^(-f|-F|--field|--raw-field|--input)(=.*)?$/
const MAIN_REF = /(^|\/)git\/refs\/heads\/(main|master)(?:[?#/]|$)|(^|=)refs\/heads\/(main|master)(?:[?#/]|$)/
// GraphQL mutations that move a ref. Their arguments are opaque ids, so the name alone decides.
const REF_MUTATION = /\b(updateRefs?|createRef|deleteRef|mergeBranch|createCommitOnBranch)\b/

/** `gh api -X PATCH repos/o/r/git/refs/heads/main -f sha=...` (or a graphql updateRef on main) moves main without a push. */
function decideGhApi(words) {
  let method = null
  for (let k = 0; k < words.length; k++) {
    const w = words[k]
    if (w === '-X' || w === '--method') method = (words[k + 1] ?? '').toUpperCase()
    else if (/^-X./.test(w)) method = w.slice(2).toUpperCase()
    else if (w.startsWith('--method=')) method = w.slice(9).toUpperCase()
  }
  const writes = method ? method !== 'GET' : words.some((w) => API_FIELDS.test(w))
  const all = words.join(' ')
  const deny = { action: 'deny', reason: 'Never move main through the API (git/refs, updateRef, merges). Open a PR (/batch-pr).' }
  if (writes && words.some((w) => MAIN_REF.test(w))) return deny
  if (writes && words.some((w) => /\/merges$/.test(w)) && /\bbase=(main|master)\b/.test(all)) return deny
  if (graphqlQueries(words).some((q) => REF_MUTATION.test(q))) return { action: 'deny', reason: 'Never move a branch through a GraphQL mutation (updateRef, createRef, deleteRef, mergeBranch, createCommitOnBranch): its target can be main. Push a branch and open a PR (/batch-pr).' }
  return null
}

// ----- commands PowerShell runs from a string -----

const PS_FILE = (n) => n.length > 0 && 'filepath'.startsWith(n)
const PS_ARGS = (n) => n === 'args' || (n.length > 0 && 'argumentlist'.startsWith(n))
const PS_WITH_ARG = ['windowstyle', 'workingdirectory', 'verb', 'redirectstandardinput', 'redirectstandardoutput', 'redirectstandarderror', 'credential', 'environment']

/** `Start-Process git -ArgumentList "push origin main"` -> { file, args } (args may be null). */
function startProcessCall(words) {
  let file = null
  let args = null
  const positional = []
  for (let k = 1; k < words.length; k++) {
    const w = words[k]
    if (/^-[A-Za-z]/.test(w)) {
      const n = w.slice(1).replace(/:$/, '').toLowerCase()
      if (PS_FILE(n)) file = words[++k] ?? ''
      else if (PS_ARGS(n)) args = words[++k] ?? ''
      else if (n.length > 1 && PS_WITH_ARG.some((p) => p.startsWith(n))) k++
      continue
    }
    positional.push(w)
  }
  file ??= positional.shift() ?? null
  args ??= positional.shift() ?? null
  return { file, args }
}

// ----- following cd -----

const CD = new Set(['cd', 'chdir', 'set-location', 'sl', 'pushd', 'push-location', 'popd', 'pop-location'])

/** Git Bash's `/c/git/x` is `C:/git/x` to node on Windows. */
const nativePath = (p) => (process.platform === 'win32' ? p.replace(/^\/([a-z])(?=\/|$)/i, '$1:') : p)

/** Where a cd / Set-Location / pushd / popd leaves the shell; null when it can't be worked out. */
function changeDir(cwd, head, args, stack) {
  if (head === 'popd' || head === 'pop-location') return stack.length ? stack.pop() : null
  if (head === 'pushd' || head === 'push-location') stack.push(cwd)
  const target = args.filter((w) => !(w.startsWith('-') && w !== '-') && !/^\/d$/i.test(w))[0]
  if (target === undefined || target === '-' || unresolvable(target) || /[%`*?]/.test(target)) return null
  if (/^~([\\/]|$)/.test(target)) return join(homedir(), target.slice(1))
  const t = nativePath(target)
  if (cwd == null && !isAbsolute(t)) return null
  return resolve(cwd ?? '/', t)
}

// ----- the entry point -----

/**
 * Decide on a whole command line. `ctx`: { cwd, resolve(cwd), shell } (resolve stands in for git
 * in tests; shell is 'bash' or 'powershell', which picks how backslashes read).
 * Returns { action: 'allow'|'deny'|'ask', reason? }.
 */
export function decide(command, ctx = {}, depth = 0) {
  ctx = { cwd: process.cwd(), shell: 'bash', ...ctx }
  let result = { action: 'allow' }
  const take = (r) => {
    if (r?.action === 'deny') { if (result.action !== 'deny') result = r }
    else if (r?.action === 'ask' && result.action === 'allow') result = r
  }
  const { command: code, live } = stripHeredocs(command)
  command = code
  const segs = segments(command, ctx.shell)
  ctx = {
    ...ctx,
    envConfig: [...(ctx.envConfig ?? []), ...environmentConfig(segs)],
    gitDirEnv: ctx.gitDirEnv || segs.some((words) => words.some((w, k) => /^(\$env:)?GIT_(DIR|WORK_TREE)=/i.test(w) || (/^\$env:GIT_(DIR|WORK_TREE)$/i.test(w) && words[k + 1] === '='))),
  }
  // An earlier `cd` in this command line moves where HEAD and `git -C` resolve (null: unknown).
  let cwd = ctx.cwd
  const stack = []
  // Bash runs `( )` and `$( )` in a subshell: a cd inside one ends at its `)`. PowerShell has no subshells.
  const scopes = []
  let createArg = false
  const as = (shell) => ({ ...ctx, cwd, shell })
  if (depth < 3) for (const body of live) for (const inner of substitutions(body)) take(decide(inner, ctx, depth + 1))
  if (killsJava(segs)) take(NEVER_KILL_JAVA)
  for (const words of segs) {
    if (ctx.shell !== 'powershell') {
      for (let k = 0; k < (words.close ?? 0) && scopes.length; k++) cwd = scopes.pop()
      for (let k = 0; k < (words.open ?? 0); k++) scopes.push(cwd)
    }
    // `[scriptblock]::Create('...')`: the string in its parentheses is code. A literal is read; anything else denies.
    if (createArg) {
      if (words.length === 1 && words.end === ')' && !unresolvable(words[0]) && depth < 3) take(decide(words[0], as('powershell'), depth + 1))
      else take({ action: 'deny', reason: "Can't read the code [scriptblock]::Create is given. Run the command directly." })
    }
    createArg = /^\[scriptblock\]::create$/i.test(words.at(-1)) && words.end === '('
    const { i, viaXargs, inner } = commandStart(words, isHead)
    const head = base(words[i] ?? '')
    const nested = inner !== undefined || ['eval', 'iex', 'invoke-expression'].includes(head) || Object.hasOwn(WRAPPERS, head)
    if (nested && depth >= 3) { take({ action: 'deny', reason: 'Too many shells inside shells to read safely. Run the command directly.' }); continue }
    if (inner !== undefined) take(decide(inner, as('bash'), depth + 1))
    if (CD.has(head)) {
      cwd = changeDir(cwd, head, words.slice(i + 1), stack)
    } else if (head === 'git') {
      const call = gitCall(words, i)
      call.config.push(...ctx.envConfig)
      const alias = call.config.find((n) => ALIAS_CONFIG.test(n))
      if (alias) take({ action: 'deny', reason: `Setting ${alias} for one command makes "${call.sub}" run whatever it says. Run the git command itself.` })
      else if (call.sub === 'push') take(decidePush(call, { ...ctx, cwd }, viaXargs, words.end === '('))
      else if (call.sub === 'checkout' || call.sub === 'switch') take(decideCheckout(call))
      else if (call.sub === 'config') take(decideConfig(call.rest))
    } else if (head === 'gh') {
      take(decideGh(words.slice(i)))
      if (words[i + 1] === 'api') take(decideGhApi(words.slice(i + 2)))
    } else if (head === 'eval') {
      take(decide(words.slice(i + 1).join(' '), as('bash'), depth + 1))
    } else if (head === 'iex' || head === 'invoke-expression') {
      // `iex $c` or `iex ('git push ' + 'origin main')`: the string is built at run time and can't be read.
      const args = words.slice(i + 1).filter((w) => !/^-c(o(m(m(a(n(d)?)?)?)?)?)?:?$/i.test(w))
      if (words.end === '(' || args.some(unresolvable)) take({ action: 'deny', reason: `Can't read the string ${words[i]} runs. Run the command directly.` })
      else take(decide(args.join(' '), as('powershell'), depth + 1))
    } else if (Object.hasOwn(WRAPPERS, head)) {
      const isFlag = WRAPPERS[head]
      const shell = head === 'pwsh' || head === 'powershell' || head === 'cmd' ? 'powershell' : 'bash'
      const at = words.findIndex((w, k) => k > i && isFlag(w))
      if (at >= 0 && words[at + 1]) take(decide(words.slice(at + 1).join(' '), as(shell), depth + 1))
      const enc = head === 'pwsh' || head === 'powershell' ? words.findIndex((w, k) => k > i && PS_ENCODED.test(w)) : -1
      if (enc >= 0 && words[enc + 1]) take(decide(Buffer.from(words[enc + 1], 'base64').toString('utf16le'), as('powershell'), depth + 1))
    } else {
      take(decideMachine(head, words.slice(i), /^\$/.test(words[i] ?? '')))
      if (['start-process', 'saps', 'start'].includes(head)) {
        // `Start-Process git -ArgumentList "push origin main"`: judge the program with its arguments.
        const { file, args } = startProcessCall(words.slice(i))
        if (file && isHead(file) && !['start-process', 'saps', 'start'].includes(base(file))) {
          if (args !== null && (unresolvable(args) || /^@?$/.test(args) || words.end === '('))
            take({ action: 'deny', reason: `Can't read the arguments Start-Process passes to ${base(file)}. Run it directly.` })
          else if (depth >= 3) take({ action: 'deny', reason: 'Too many shells inside shells to read safely. Run the command directly.' })
          else take(decide(`'${file.replace(/'/g, "''")}' ${(args ?? '').replace(/,/g, ' ')}`, as('powershell'), depth + 1))
        }
      }
    }
  }
  if (depth < 3) for (const inner of substitutions(command, ctx.shell)) take(decide(inner, ctx, depth + 1))
  return result
}

function logDenial(command, reason) {
  try { appendFileSync(join(homedir(), '.claude', 'hook-denials.log'), `${new Date().toISOString()} byrdman ${reason} :: ${command.slice(0, 300).replace(/\s+/g, ' ')}\n`) } catch { /* a courtesy */ }
}

const reply = (action, reason) => process.stdout.write(`${JSON.stringify({
  hookSpecificOutput: { hookEventName: 'PreToolUse', permissionDecision: action, permissionDecisionReason: reason },
})}\n`)

export function main(stdin = readFileSync(0, 'utf8')) {
  let command = ''
  try {
    const input = JSON.parse(stdin)
    command = input.tool_input?.command ?? ''
    const r = decide(command, { cwd: input.cwd ?? process.cwd(), shell: input.tool_name === 'PowerShell' ? 'powershell' : 'bash' })
    if (r.action === 'deny') { logDenial(command, r.reason); reply('deny', `git guard: ${r.reason}`) }
    else if (r.action === 'ask') reply('ask', `git guard: ${r.reason}`)
  } catch (e) {
    if (DANGER.test(command || stdin)) {
      logDenial(command || stdin, `guard error: ${e.message}`)
      reply('deny', `git guard could not read this command (${e.message}) and it looks dangerous`)
    }
  }
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) main()
