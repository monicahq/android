# Quickstart: Vault Dashboard

How to check that the feature works, end to end.

## Prerequisites

- The Monica pull request adding `sort=last-viewed` (contracts/vault-dashboard.md, §0) is merged, and
  the instance used runs it (local `../monica` or a staging instance).
- An account with a vault that holds:
  - at least four past life events (one known only to the month), and one dated next week;
  - reminder dates: one overdue, one today, one in five days, one in ten days;
  - four favourite contacts, one with a photo;
  - contacts whose pages were opened on the web today, yesterday and last month.
- A second, empty vault, and a third vault.
- An emulator or a device signed in to that instance.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # migration 2 → 3 and the sections table under SQLCipher
```

The unit tests cover every section state, the journey (open, fold, switch, refresh, offline), the
parsing of each answer, the copy and its erasure, and the wording functions (see `tasks.md`).

## By hand

1. **Sections** (US1): open the full vault. Timeline says the number of past life events and lists the
   three latest, with "With …" and how long ago. The month-only one never says a number of days.
   Needs your attention says 3 (not 4) and the first row says "Overdue". Favourite people says 4,
   shows three, and the photo shows. Recently viewed shows Today, Yesterday and a date. Compare with
   the web dashboard of the same vault.
2. **Empty**: open the empty vault. Each card says its empty text and 0.
3. **Fold** (US2): fold Timeline and Favourite people, rotate. They stay folded. Turn off animations
   in the developer options and fold again: no animation.
4. **Switcher** (US3): open the menu. Every vault is listed with its contacts and "Default", and the
   current one is ticked. Choose the third vault: its dashboard shows. Press Back: the list shows. Open
   a vault, open the menu, choose "All my vaults": the list shows.
5. **Offline** (US4): with the full vault loaded, turn on aeroplane mode and relaunch the app, then
   open the vault. The sections show, faces show initials, and the notice says since when. Open a
   vault never opened before: the connection error shows with Try again. Turn the network back on and
   pull down: the notice goes.
6. **Inactive chrome** (US5): tap search, a "see all", a row and each tab. Nothing happens. The
   initials open the account sheet.
7. **Older instance**: against an instance without the Monica change, Recently viewed is not shown and
   the other three are.
8. **Accessibility**: with TalkBack, each card title is read as a heading with its count, each header
   says expanded or collapsed, each row is read once, the menu reads each vault with its state, and the
   disabled controls say "disabled". Run Accessibility Scanner on the screen and on the open menu, in
   light and dark. Use the largest font and display size, and in French.
9. **Session end**: sign out, sign in again offline. No dashboard shows from the copy.
