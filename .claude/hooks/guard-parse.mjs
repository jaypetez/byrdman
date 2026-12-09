/**
 * Reads a shell or PowerShell command line the way the shell would, for
 * git-guard.mjs: quotes, separators (`;` `&&` `||` `|` `&` parentheses),
 * heredocs and here-strings, `$( )` and backtick substitutions, wrappers
 * (`timeout`, `env -S`, `sudo`, `xargs` ...), and git's own global options
 * and push arguments. Pure functions, no I/O.
 *
 * Adapted from blissfullypassing's .claude/skills/burndown/scripts/guard.mjs
 * (same author), with the project/milestone configuration removed.
 */

// ----- reading the command the way a shell does -----

/**
 * Split a command line into segments of words: quotes removed, `;` `&&` `||` `|` `&`,
 * newlines and unquoted `(` `)` end a segment. The parentheses matter because a
 * subshell, a `$( )`, a `case` pattern and a function's `()` each start a command
 * right after them (BH-09: `(git push origin main)` was one word, "(git").
 *
 * `shell` picks the escape rules. 'bash' (the default) reads like bash: an unquoted backslash
 * escapes the next character (so `g\it` is git) and a backslash-newline joins the lines; inside
 * double quotes a backslash escapes only `$`, a backtick, `"`, `\` and a newline, so
 * `"C:\Program Files\Git\cmd\git.exe"` keeps its path. 'powershell' reads like PowerShell
 * (also used for cmd.exe): a backslash is always a plain character (Windows paths), the
 * backtick is the escape, and a doubled quote inside quotes is a literal quote.
 *
 * Each segment carries `end`: the character that ended it (`(` after `git push origin ("main")`
 * means part of the command was cut off into a subexpression), and `open` / `close`: how many
 * unquoted `(` and `)` came between the previous segment and this one (an empty `()`, as in
 * `f() {`, counts as neither). Bash runs `( )` and `$( )` in a subshell, so a `cd` inside one
 * ends at its `)`: git-guard.mjs keeps a stack of these scopes.
 *
 * An unquoted `#` that starts a word starts a comment, to the end of the line, in both shells.
 */
export function segments(command, shell = 'bash') {
  const ps = shell === 'powershell'
  const out = []
  let words = []
  let word = ''
  let has = false
  let quote = null
  let open = 0
  let close = 0
  const endWord = () => { if (has) words.push(word); word = ''; has = false }
  const endSeg = (c) => {
    endWord()
    if (words.length) { words.end = c; words.open = open; words.close = close; open = 0; close = 0; out.push(words) }
    words = []
    if (c === '(') open++
    else if (c === ')') { if (open) open--; else close++ }
  }
  for (let i = 0; i < command.length; i++) {
    const c = command[i]
    const next = command[i + 1]
    if (quote) {
      if (c === quote) {
        if (ps && next === quote) { word += c; i++ } // PowerShell's '' and "" inside quotes
        else quote = null
      } else if (ps && c === '`' && quote === '"' && next !== undefined) word += command[++i]
      else if (!ps && c === '\\' && quote === '"' && next !== undefined && '$`"\\\n'.includes(next)) { if (next !== '\n') word += next; i++ }
      else word += c
      continue
    }
    if (c === '"' || c === "'") { quote = c; has = true; continue }
    if (!ps && c === '\\' && next === '\n') { i++; continue } // line continuation
    if (!ps && c === '\\' && next !== undefined) { word += command[++i]; has = true; continue }
    if (c === '`' && next === '\n') { i++; continue }
    if (ps && c === '`' && next !== undefined) { word += command[++i]; has = true; continue }
    if (/\s/.test(c) && c !== '\n') { endWord(); continue }
    if (c === '#' && !has) { while (i + 1 < command.length && command[i + 1] !== '\n') i++; continue } // a comment
    if (c === '\n' || c === ';' || c === '|' || c === '&' || c === '(' || c === ')') { endSeg(c); continue }
    word += c
    has = true
  }
  endSeg(null)
  return out
}

/**
 * A command word's program name: path (either slash), `.exe`/`.bat`/`.cmd` and case dropped.
 * Leading dots go too: in bash, `.\gradlew.bat` is `.gradlew.bat` (the backslash escapes).
 */
export const base = (w) => w.replace(/^.*[\\/]/, '').replace(/^\.+(?=\w)/, '').replace(/\.(exe|bat|cmd)$/i, '').toLowerCase()

/**
 * Take the bodies of heredocs (`<<'EOF'`, `<<-EOF`) and PowerShell here-strings
 * (`@'...'@`, `@"..."@`) out of a command. A commit message or PR body written
 * that way is text, not commands: a line in it that starts "git push origin
 * main", or a `gh pr merge --squash` in backticks, runs nothing. Returns the
 * command without the bodies, plus the bodies of the unquoted ones, where `$( )`
 * and backticks still do run.
 */
export function stripHeredocs(command) {
  const lines = command.split('\n')
  const kept = []
  const live = []
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i]
    kept.push(line)
    const pending = [...line.matchAll(/<<(-?)\s*(['"]?)([A-Za-z_][A-Za-z0-9_]*)\2/g)].map((m) => ({ tabs: m[1] === '-', quoted: !!m[2], word: m[3] }))
    const ps = /@(['"])\s*$/.exec(line)
    if (ps) {
      pending.push({ ps: true, quoted: ps[1] === "'", word: `${ps[1]}@` })
      kept[kept.length - 1] = line.slice(0, ps.index) // its lone quote would swallow the rest
    }
    for (const h of pending) {
      const body = []
      for (i++; i < lines.length; i++) {
        const l = lines[i].replace(/\r$/, '')
        const end = h.ps ? l.startsWith(h.word) : (h.tabs ? l.replace(/^\t+/, '') : l) === h.word
        if (end) { if (h.ps) kept.push(l.slice(h.word.length)); break }
        body.push(l)
      }
      if (!h.quoted) live.push(body.join('\n'))
    }
  }
  return { command: kept.join('\n'), live }
}

/** Commands in `$( ... )` and `\`...\`` spans, so a push hidden inside a substitution is still seen. */
// Single quotes run nothing in either shell, so a `$( )` inside them is text (a reply body);
// inside double quotes it still runs. PowerShell's backtick is its escape, not a substitution.
// The outermost span is returned; reading it as a command line finds the ones nested in it.
export function substitutions(command, shell = 'bash') {
  const ps = shell === 'powershell'
  const out = []
  let quote = null
  for (let i = 0; i < command.length; i++) {
    const c = command[i]
    if (quote === "'") { if (c === "'") quote = null; continue }
    if (!ps && c === '\\') { i++; continue }
    if (ps && c === '`') { i++; continue }
    if (c === "'" && !quote) { quote = "'"; continue }
    if (c === '"') { quote = quote ? null : '"'; continue }
    if (c === '$' && command[i + 1] === '(') {
      let depth = 0
      let j = i + 1
      for (; j < command.length; j++) { if (command[j] === '(') depth++; else if (command[j] === ')' && --depth === 0) break }
      out.push(command.slice(i + 2, j))
      i = j
    } else if (!ps && c === '`') {
      const j = command.indexOf('`', i + 1)
      out.push(command.slice(i + 1, j < 0 ? command.length : j))
      if (j < 0) break
      i = j
    }
  }
  return out
}

// ----- git push -----

const GLOBAL_WITH_ARG = new Set(['-C', '-c', '--config-env', '--git-dir', '--work-tree', '--namespace', '--exec-path'])
// Config that decides where a push lands, so setting it inline (`git -c push.default=matching push`)
// makes the destination unreadable from the command: push.default, remote.<name>.push,
// remote.<name>.pushurl, and remote.<name>.mirror (which pushes every ref, main included).
export const PUSH_CONFIG = /^(push.default|remote..+.(push|pushurl|mirror))$/i
// An alias set for one command makes its subcommand whatever the alias says, so any is refused.
export const ALIAS_CONFIG = /^alias\./i

/**
 * Config names the command line sets through the environment, for every git it runs: the
 * GIT_CONFIG_KEY_<n> values (`GIT_CONFIG_KEY_0=push.default git push`, behind `env`, after
 * `export`, or PowerShell's `$env:GIT_CONFIG_KEY_0 = '...'`) and the names in
 * GIT_CONFIG_PARAMETERS. Read from anywhere in the command, not only in front of the git
 * word, because an exported one reaches every later segment; that can over-read, which fails
 * closed. GIT_CONFIG_COUNT is not needed to count: every key named is taken as set.
 */
export function environmentConfig(segs) {
  const out = []
  for (const words of segs) {
    for (let k = 0; k < words.length; k++) {
      const w = words[k]
      let m = /^(?:\$env:)?GIT_CONFIG_KEY_\d+=(.*)$/is.exec(w)
      if (m) { out.push(m[1]); continue }
      if (/^\$env:GIT_CONFIG_KEY_\d+$/i.test(w) && words[k + 1] === '=') { out.push(words[k + 2] ?? ''); continue }
      m = /^(?:\$env:)?GIT_CONFIG_PARAMETERS=(.*)$/is.exec(w)
      const params = m ? m[1] : /^\$env:GIT_CONFIG_PARAMETERS$/i.test(w) && words[k + 1] === '=' ? (words[k + 2] ?? '') : null
      if (params !== null) for (const p of params.matchAll(/'([^'=]+)(?:'=|=|')/g)) out.push(p[1])
    }
  }
  return out
}
// Options whose value is the next word. (--signed and --recurse-submodules take theirs only after `=`.)
const PUSH_LONG_WITH_ARG = ['push-option', 'repo', 'receive-pack', 'exec']
// git takes any unambiguous prefix of a long option (`--forc`), so a word that is a prefix of
// one of these is read as it, ambiguous or not: an ambiguous one makes git stop anyway (BH-34).
const PUSH_LONG = { force: 'force', 'force-with-lease': 'force', 'force-if-includes': 'force', delete: 'del', all: 'all', branches: 'all', mirror: 'all', prune: 'all' }
const longMatches = (word, names) => {
  const name = word.slice(2).split('=')[0]
  return name.length > 0 && names.filter((n) => n.startsWith(name))
}

/**
 * Words after `git` -> { path, sub, rest, config, gitDir } with global options skipped; `config` is
 * the names set by -c / --config-env; `gitDir` says --git-dir / --work-tree point git elsewhere.
 */
export function gitCall(words, i) {
  let path = null
  let gitDir = false
  const config = []
  let j = i + 1
  for (; j < words.length; j++) {
    const w = words[j]
    if (!w.startsWith('-')) break
    if (w === '-C') { path = words[++j] ?? null; continue }
    if (w === '-c' || w === '--config-env') { config.push((words[++j] ?? '').split('=')[0]); continue }
    if (w.startsWith('--config-env=')) { config.push(w.slice('--config-env='.length).split('=')[0]); continue }
    if (/^--(git-dir|work-tree)(=|$)/.test(w)) gitDir = true
    if (GLOBAL_WITH_ARG.has(w)) { j++; continue }
  }
  return { path, sub: words[j], rest: words.slice(j + 1), config, gitDir }
}

/** Pushes: every refspec's destination, whether it forces or deletes, and whether we can't tell where it goes. */
export function parsePush(rest) {
  const info = { all: false, force: false, del: false, refspecs: [], remote: null }
  const positional = []
  let options = true
  for (let i = 0; i < rest.length; i++) {
    const w = rest[i]
    if (!options || w === '-' || !w.startsWith('-')) { positional.push(w); continue }
    if (w === '--') { options = false; continue }
    if (w.startsWith('--')) {
      for (const n of longMatches(w, Object.keys(PUSH_LONG))) {
        const kind = PUSH_LONG[n]
        if (kind === 'force') info.force = true
        else if (kind === 'del') info.del = true
        else info.all = true
      }
      if (!w.includes('=') && longMatches(w, PUSH_LONG_WITH_ARG).length) i++
      continue
    }
    // A bundle of short options, read letter by letter like git does: `-uf` is `-u -f`;
    // `-o` takes the rest of the bundle as its value, or the next word when it is last.
    for (let k = 1; k < w.length; k++) {
      const c = w[k]
      if (c === 'f') info.force = true
      else if (c === 'd') info.del = true
      else if (c === 'o') { if (k === w.length - 1) i++; break }
    }
  }
  info.remote = positional[0] ?? null
  info.refspecs = positional.slice(1)
  return info
}

/** `+src:dst`, `src:dst`, `:dst`, `dst` -> { src, dst, force }. */
export function refspec(spec) {
  const force = spec.startsWith('+')
  const s = force ? spec.slice(1) : spec
  const at = s.indexOf(':')
  const src = at < 0 ? s : s.slice(0, at)
  const dst = at < 0 ? s : s.slice(at + 1)
  return { src, dst: dst.replace(/^refs\/heads\//, ''), force, delete: at === 0 }
}

export const unresolvable = (s) => /[$`]|\{\}/.test(s) // `{}` is xargs' or find's placeholder

// ----- wrappers: where a segment's command really starts -----

// The flag after which a shell's next word is a command line. POSIX shells take `-c` bundled with
// other letters (`-ec`, `-xc`, `-lc`), so any single-dash bundle holding a `c` counts (BH-09).
const POSIX_C = (w) => /^-[a-z]*c[a-z]*$/i.test(w)
const PS_COMMAND = (w) => /^-c(o(m(m(a(n(d)?)?)?)?)?)?$/i.test(w)
export const WRAPPERS = {
  bash: POSIX_C, sh: POSIX_C, zsh: POSIX_C, dash: POSIX_C, ksh: POSIX_C,
  su: (w) => w === '-c' || w === '--command',
  pwsh: PS_COMMAND, powershell: PS_COMMAND,
  cmd: (w) => /^\/[ck]$/i.test(w),
}
// PowerShell's base64 (UTF-16LE) command, decoded and judged like any other: `-e`, `-ec`, `-enc` ... `-EncodedCommand`.
export const PS_ENCODED = /^-e(c|n(c(o(d(e(d(c(o(m(m(a(n(d)?)?)?)?)?)?)?)?)?)?)?)?)?$/i

// Words that only introduce the command after them: shell keywords and grouping (BH-09).
const KEYWORDS = new Set(['if', 'then', 'elif', 'else', 'do', 'while', 'until', '!', '{', '}', 'fi', 'done', 'esac'])
// Programs that run the rest of their words as a command, after options of their own whose
// arguments we don't try to tell apart (`timeout 60`, `sudo -u x`, `nice -n 5`). After one of
// these, the first word that names git, gh, eval or a shell is taken as the command: that can
// over-read (`timeout 5 echo git push origin main` is judged as a push), which fails closed.
const PREFIXES = new Set([
  'command', 'builtin', 'sudo', 'doas', 'exec', 'env', 'time', 'nohup', 'timeout', 'nice', 'ionice', 'stdbuf', 'xargs',
  'setsid', 'chrt', 'taskset', 'flock', 'unbuffer', 'caffeinate', 'watch', 'parallel', 'noglob',
])
export const defaultIsHead = (w) => ['git', 'gh', 'eval'].includes(base(w)) || Object.hasOwn(WRAPPERS, base(w))

// env's own options: the short ones that take the next word as their value (`-u NAME`,
// `-C DIR`, BSD's `-P PATH`) and the ones that take none, and GNU's long ones. GNU takes any
// unambiguous prefix of a long option (`--spl` is --split-string; no other starts with `s`).
const ENV_SHORT_WITH_ARG = 'uCP'
const ENV_SHORT_FLAGS = 'i0v'
const ENV_LONG = ['ignore-environment', 'null', 'unset', 'chdir', 'split-string', 'debug', 'help', 'version',
  'block-signal', 'default-signal', 'ignore-signal', 'list-signal-handling']
const ENV_LONG_WITH_ARG = ['unset', 'chdir']

/**
 * The command line `env -S` / `--split-string` would run: { split, unknown } or null. While
 * env's options are all known, only its leading options and NAME=value assignments are read:
 * the first other word is the wrapped command, and an -S after it is that command's argument
 * (`env bash -c '...' -S` runs bash, not ''). Once an option the scan doesn't know turns up
 * (GNU's -a / --argv0, or anything newer), it can't tell that option's value from the command,
 * so it keeps looking for -S through every remaining word, which fails closed, and says
 * `unknown` so the caller judges the wrapped command as well.
 */
function envSplitString(words, from) {
  let unknown = false
  for (let k = from; k < words.length; k++) {
    const w = words[k]
    if (/^[A-Za-z_][A-Za-z0-9_]*=/.test(w)) continue
    if (w.startsWith('--') && w.length > 2) {
      const name = w.slice(2).split('=')[0]
      if (name && 'split-string'.startsWith(name)) {
        const eq = w.indexOf('=')
        return { split: eq >= 0 ? w.slice(eq + 1) : (words[k + 1] ?? ''), unknown }
      }
      if (unknown) continue
      const hits = name ? ENV_LONG.filter((n) => n.startsWith(name)) : []
      if (!hits.length) { unknown = true; continue }
      if (!w.includes('=') && hits.length === 1 && ENV_LONG_WITH_ARG.includes(hits[0])) k++
      continue
    }
    if (w.startsWith('-') && w !== '-' && w !== '--') {
      // A bundle of short options, letter by letter: `-iS cmd`, `-S"cmd"`; -u/-C/-P take the rest or the next word.
      for (let c = 1; c < w.length; c++) {
        if (w[c] === 'S') return { split: w.slice(c + 1).replace(/^=/, '') || words[k + 1] || '', unknown }
        if (unknown) continue
        if (ENV_SHORT_WITH_ARG.includes(w[c])) { if (c === w.length - 1) k++; break }
        if (!ENV_SHORT_FLAGS.includes(w[c])) unknown = true
      }
      continue
    }
    if (!unknown) return null // `--`, `-`, or the wrapped command
  }
  return null
}

/**
 * Where a segment's command starts, past assignments, keywords and wrappers: { i, viaXargs, inner? }.
 * `inner` is an `env -S` command line; when env's options were all known, `i` is past the end.
 */
export function commandStart(words, isHead = defaultIsHead) {
  let i = 0
  let prefixed = false
  let viaXargs = false
  let inner
  for (; i < words.length; i++) {
    const w = words[i]
    const b = base(w)
    if (/^[A-Za-z_][A-Za-z0-9_]*=/.test(w) || KEYWORDS.has(w)) continue
    if (w === 'function') { i++; continue } // `function name {`
    if (!PREFIXES.has(b)) break
    prefixed = true
    if (b === 'xargs') viaXargs = true
    if (b === 'env') { // `env -S "cmd"` / `--split-string=cmd` runs that string as a command line
      const found = envSplitString(words, i + 1)
      if (found && !found.unknown) return { i: words.length, viaXargs, inner: found.split }
      if (found) inner = found.split // and the wrapped command is judged too
    }
  }
  if (prefixed && i < words.length && !isHead(words[i])) {
    const k = words.findIndex((w, n) => n > i && isHead(w))
    if (k >= 0) i = k
  }
  return inner === undefined ? { i, viaXargs } : { i, viaXargs, inner }
}

