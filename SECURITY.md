# Security policy

## Reporting a vulnerability

Please report security problems privately, not in a public issue:

- **Preferred:** GitHub's private vulnerability reporting. Go to this repo's **Security** tab and
  choose **Report a vulnerability**.
- **Or email** `byrdman.support@gmail.com` with "Security" in the subject.

Include what you found, how to reproduce it, and which version of the app or which commit it
affects. We aim to reply within a week. Fixes ship in the next app update, and we're glad to credit
you in the release notes if you'd like.

## Scope

Byrdman is an offline game. It has **no server of its own**, no accounts, no analytics and no
ads. Players include children, so we take reports about their privacy most seriously of all.

In scope:

- **The apps:** the Android app in `androidApp/` (with the game in `core/`), and the iOS app when it ships.
- **Purchases:** the "Full Flight" unlock and how it's checked: Play Billing on Android,
  StoreKit on iOS. That includes ways to unlock it without paying, or to lose a purchase.
- **Saves:** anything that corrupts or loses a player's progress, or lets a crafted save file
  crash the app or run code.
- **The grown-up check:** ways for a child to get past it to a purchase, a link out of the app,
  or the "erase progress" button.
- **Data leaving the device:** any network call, permission or identifier the app shouldn't have.
- **The build:** this repo's GitHub Actions workflows, its dependencies, and anything that
  could leak signing material or let a pull request run code with secrets.

Out of scope: Google Play and the App Store themselves (report those to Google or Apple), and
modified builds of the app.

## Supported versions

Only the latest release on each store gets fixes.
