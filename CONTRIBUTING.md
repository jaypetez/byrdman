# Contributing to Byrdman

Thanks for wanting to help. Bug reports, ideas and pull requests are all welcome.

## Before you open a pull request

- Gameplay lives in `core` (pure Kotlin: no `android.*` imports, no wall-clock time, and random numbers only through `Rng`). `androidApp` only draws and reads input.
- Run the gates from the repo root, and include a test that fails without your change:
  `./gradlew :core:jvmTest :androidApp:testDebugUnitTest :androidApp:assembleDebug :androidApp:lintDebug`
- Byrdman's audience includes children. Don't add network access, analytics, ads SDKs, accounts or new permissions. A pull request that adds any of these will be closed.
- Never commit keys, passwords, promo codes, or anyone's personal details.

## Licence of contributions

Byrdman ships on Google Play and, later, on Apple's App Store. The App Store's terms add restrictions that the GPL does not allow, so the maintainer can only ship code on that store if they hold the rights to all of it.

So, by submitting a contribution you agree that:

1. your contribution is licensed under the GPL-3.0-or-later, like the rest of the code; **and**
2. you also grant Jayson Petersen (the maintainer) a perpetual, worldwide, non-exclusive, royalty-free, irrevocable licence to use, change and distribute your contribution under other terms, including in the official Byrdman apps on any app store; **and**
3. the contribution is your own work, or you have the right to submit it under these terms.

To confirm this, add a `Signed-off-by: Your Name <you@example.com>` line to each commit (`git commit -s`). The `signoff` check fails a pull request with any commit that lacks it. Only the maintainer's own commits and Dependabot's are exempt.
