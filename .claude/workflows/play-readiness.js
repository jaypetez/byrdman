export const meta = {
  name: 'play-readiness',
  description: 'One-time Play launch readiness dive for Byrdman: 5 read-only auditors, then a blockers-vs-nice-to-haves report',
  whenToUse: 'Once, before the first production release on Google Play (or after a big policy change). Read-only: edits nothing, files nothing.',
  phases: [
    { title: 'Audit', detail: '5 parallel read-only auditors: policy, release, performance, accessibility, IAP' },
    { title: 'Synthesize', detail: 'one readiness report: blockers vs nice-to-haves' },
  ],
}

// Optional args: { ref: 'origin/main' } — the git ref the auditors read (default origin/main).
const REF = (args && args.ref) || 'origin/main'

const COMMON = `You are auditing Byrdman, a Kotlin Android one-button pixel side-scroller, for its Google Play launch.
Repo root is the current directory. The game is at the root: :core (core/) is the pure deterministic sim (+ JUnit),
:androidApp (androidApp/) draws and reads input (+ instrumented tests). Read docs/DESIGN.md (esp. "Monetization"),
docs/PUBLISHING.md and docs/research/ for decisions already made. Audience includes under-13s
(Families policy); monetization is free + one-time "Full Flight" IAP + Supporter Pack, no ads, Play Pass.
Read the code at ${REF} (use \`git show ${REF}:<path>\` or \`git grep <pattern> ${REF}\` if the checkout differs).

STRICTLY READ-ONLY: do not edit files, build, install, commit, comment on issues or touch emulators.
You may run read-only commands (git, gh issue/pr view, grep) and fetch official Google Play / Android docs.
Cite file:line for every code claim and a URL for every policy claim. Say "unverified" when you could not check.
Classify each finding: "blocker" (Play would reject, suspend, or it breaks for real players) or "nice-to-have".
Also list owner-only steps (Play Console forms, signing, pricing) separately as "owner".`

const FINDINGS = {
  type: 'object',
  properties: {
    area: { type: 'string' },
    summary: { type: 'string' },
    findings: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          title: { type: 'string' },
          severity: { type: 'string', enum: ['blocker', 'nice-to-have', 'owner'] },
          evidence: { type: 'string' },
          fix: { type: 'string' },
          sources: { type: 'array', items: { type: 'string' } },
        },
        required: ['title', 'severity', 'evidence', 'fix'],
      },
    },
    unverified: { type: 'array', items: { type: 'string' } },
  },
  required: ['area', 'summary', 'findings'],
}

const AUDITORS = [
  {
    label: 'store-policy',
    prompt: `Area: store policy, Families and Data safety.
Check: Families policy requirements for apps targeting children (ads, SDKs on the Families self-certified list,
data collection, account/sign-in, external links, Play Games Services in a kids' app); the Data safety form vs what
the app actually collects or sends (grep for network, analytics, billing, account ids, SharedPreferences contents);
target API level vs Play's current requirement; content rating questionnaire inputs; privacy policy existence and
link (issue #57); permissions in AndroidManifest.xml; store listing claims vs reality.`,
  },
  {
    label: 'release-packaging',
    prompt: `Area: release packaging, signing and R8.
Check androidApp/build.gradle.kts and gradle files: release buildType, isMinifyEnabled / isShrinkResources,
proguard rules (Play Billing keep rules if minified), signingConfig from ~/.gradle/gradle.properties BYRDMAN_UPLOAD_*
(never a committed key), versionCode/versionName bump process, AAB output, targetSdk/compileSdk/minSdk, 64-bit,
debuggable=false, no test-only hooks (seedForTests, manualTicks) reachable in release, BuildConfig secrets
(BYRDMAN_PLAY_LICENSE_KEY blank-skips the signature check: is that safe for release?), and whether CI ever builds release.`,
  },
  {
    label: 'performance',
    prompt: `Area: performance and jank on low-end devices (2-3 GB RAM, Mali/Adreno 3xx/5xx, Android 8-10).
Check the render loop and fixed-step sim (allocations per frame — see the allocation tests and issue #65 —
bitmap sizes and scaling, Canvas vs GL, overdraw), startup time (cold start work on the main thread), memory
(texture/bitmap budgets, audio), battery (frame pacing, Choreographer, does it idle on pause), ANR risks (disk
I/O or billing calls on the main thread, SharedPreferences commit on main), and minSdk vs what the code assumes.
Name the existing tests that guard each, and what is unguarded.`,
  },
  {
    label: 'accessibility',
    prompt: `Area: accessibility and photosensitivity.
Check: flashing/flicker rates (issue #70 boss hit-flicker was fixed to under 3 Hz — verify every flash, screen
shake and strobe in :androidApp and :core effect timers), a reduce-motion / reduce-flash setting, colour contrast of text
and UI (WCAG 4.5:1 — see ReadyPanelRenderTest), touch target sizes (48dp), content descriptions / TalkBack for
menus, one-button playability for motor impairments (hold vs tap timing windows, Zen mode), audio-only cues
without a visual (and vice versa), text size for young readers, and the parental gate's accessibility.`,
  },
  {
    label: 'iap-parental',
    prompt: `Area: in-app purchases and the parental gate.
Check the Play Billing 8 integration end to end: product ids (full_flight, supporter_pack), purchase flow, acknowledge
within 3 days, pending purchases, restore on reinstall / new device, refunds and revoked entitlements, signature
verification, offline behaviour, Play Pass entitlement, what is gated (worlds 2-7, remix, events) and that nothing
free regresses. Parental gate before every purchase entry point (randomised times-table "ASK A GROWN-UP"): can a
child bypass it (back button, rotation, retry loop, answer position)? Families policy for IAP in kids' apps. Name
the tests (core, app unit, instrumented E2E such as FullFlightE2ETest) that cover each path and the gaps.`,
  },
]

phase('Audit')
log(`Auditing ${REF} with ${AUDITORS.length} read-only agents`)

// Synthesis needs every area together (cross-area dedup and one ranked list), so a barrier is correct here.
const results = await parallel(
  AUDITORS.map(a => () =>
    agent(`${COMMON}

${a.prompt}`, { label: a.label, phase: 'Audit', schema: FINDINGS })),
)
const reports = results.map((r, i) => r && { ...r, area: AUDITORS[i].label }).filter(Boolean)
const missing = AUDITORS.filter((a, i) => !results[i]).map(a => a.label)
if (missing.length) log(`No report from: ${missing.join(', ')}; the synthesis will name the gap`)

phase('Synthesize')
const report = await agent(
  `You are writing Byrdman's Google Play launch readiness report from ${reports.length} auditor reports (JSON below).
Areas with no report (say so in the verdict; they are unaudited, not clean): ${missing.length ? missing.join(', ') : 'none'}.

Do not invent findings; you may spot-check a cited file:line or URL (read-only) when two auditors disagree or a
blocker looks wrong, and downgrade or drop it with a note if it does not hold.

Write markdown:
1. Verdict: READY / READY AFTER BLOCKERS / NOT READY, with one paragraph why.
2. Blockers: a numbered table (area, finding, evidence, fix, rough size S/M/L). Merge duplicates across areas.
3. Owner steps: Play Console / signing / pricing items only the owner can do, in the order to do them.
4. Nice-to-haves: grouped by area, one line each.
5. Unverified: what nobody could check, and how to check it.
6. Suggested batches: group the blockers into 1-4 /batch-pr sized GitHub issues (title + "Done when:" line).
Keep it under ~1200 words.

${JSON.stringify(reports, null, 1)}`,
  { label: 'synthesizer', phase: 'Synthesize' },
)

return { ref: REF, auditorsReturned: reports.length, missingAreas: missing, report }
