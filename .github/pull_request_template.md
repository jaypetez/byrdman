## What and why

<!-- What does this change, and why? Link the issue it closes: "Closes #N". -->

## Test plan

<!-- The commands you ran and their results. From the repo root: -->
<!-- ./gradlew :core:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug -->

- [ ] The gates in `CONTRIBUTING.md` pass.
- [ ] There is a test that fails without this change. Say which test it is.
- [ ] Gameplay changes are in `core`, with no `android.*` imports, no wall-clock time, and random numbers only through `Rng`.
- [ ] No new network access, analytics, ads, accounts or permissions. Players include children.
- [ ] No keys, passwords, promo codes or personal details, in the code or in this description.
- [ ] Every commit has a `Signed-off-by:` line (`git commit -s`). This agrees to the licence terms in `CONTRIBUTING.md`, and the sign-off check fails without it.

## Bug class & siblings

<!-- Bug fixes only; delete this section otherwise. -->
<!-- The root pattern, the search you ran for other instances of it, and the instances you fixed or filed. -->
