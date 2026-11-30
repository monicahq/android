# Quickstart: Vault Card Details

How to check that the feature works, end to end.

## Prerequisites

- A Monica instance including PR #8062 (`origin/main` of `../monica`, commit `311e289e4` or later).
- An account with three vaults:
  - **A**: six contacts, two with a photo, one reminder due this month and one overdue; opened on
    the web a few minutes ago.
  - **B**: two contacts, no photo; opened on the web yesterday.
  - **C**: no contact; never opened on the web.
- An emulator or device signed in to that account.

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

They cover: the new attributes parsed (and absent on an older answer), `sort=recent` requested, the
photo request staying on the instance's origin, the memory cache (one hour, owner change), the
ViewModel filling `avatars`, the migration 1 → 2, the copy keeping faces without addresses, and every
card state on screen with the accessibility checks in light and dark.

## Manual checks

1. **Order**: the list shows A, B, C, as the web vaults page does.
2. **Opened line**: A says "Opened N minutes ago", B "Opened 1 day ago", C "Not opened yet".
3. **Faces**: A shows four faces (two photos, two initials) and "and 2 more"; B two initials; C
   "Nobody in it yet".
4. **Dates**: A's footer says 2 "Dates this month"; B and C say 0.
5. **TalkBack**: A reads "A, Opened N minutes ago, Default vault, 6 contacts, 2 dates this month"
   (default part only if A is the default), faces not read one by one.
6. **French**: switch the phone to French: "Ouvert il y a N minutes", "et 2 de plus", "Dates ce
   mois-ci", "Personne dedans pour l’instant".
7. **Offline**: airplane mode, relaunch: same order, opened lines (still relative to now), initials
   in place of photos, the "Not up to date" notice.
8. **Largest font and dark mode**: nothing cut off, faces and counts readable.
9. **Older instance** (optional): against an instance before #8062, cards look as before this feature.
