#!/usr/bin/env bash
# Ported from mattpocock/skills (MIT) via chronary, see .claude/skills/THIRD_PARTY_NOTICES.md
# Human-in-the-loop reproduction loop for Byrdman.
# The agent copies this file to the scratchpad and edits the steps below; the USER runs it in
# their own terminal (the agent's tool calls have no interactive stdin, so the first `read`
# would hit EOF and abort) and pastes the Captured block back.
#
# Usage (user's terminal, Git Bash on Windows works):
#   bash <copy-of-this-file>.sh
#
# Two helpers:
#   step "<instruction>"          -> show instruction, wait for Enter
#   capture VAR "<question>"      -> show question, read response into VAR
#
# At the end, captured values are printed as KEY=VALUE for the user to paste back.
#
# Everything captured gets pasted into the chat, so capture observations only.
# Never capture a password, a card number, a purchase token or a Google account:
# signing in and paying stay a `step`.

set -euo pipefail

step() {
  printf '\n>>> %s\n' "$1"
  read -r -p "    [Enter when done] " _
}

capture() {
  local var="$1" question="$2" answer
  printf '\n>>> %s\n' "$question"
  read -r -p "    > " answer
  printf -v "$var" '%s' "$answer"
}

# --- edit below ---------------------------------------------------------

step "Install the build from the closed-testing link (or Downloads/byrdman-debug.apk) and open Byrdman."

capture PHONE "Phone model and Android version (Settings > About phone):"

step "Play World 1-2 and jump onto the first moving platform three times."

capture FELL_THROUGH "Did Byrdman fall through the platform? (y/n, and which attempt)"

capture REPLAY "If the run ended, open the result screen and paste the replay text (or 'none'):"

# --- edit above ---------------------------------------------------------

printf '\n--- Captured ---\n'
printf 'PHONE=%s\n' "$PHONE"
printf 'FELL_THROUGH=%s\n' "$FELL_THROUGH"
printf 'REPLAY=%s\n' "$REPLAY"
