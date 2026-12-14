# Quickstart: Full-width vault switcher menu

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Expected: green, including `VaultMenuPositionTest`.

## By hand (emulator or device)

1. Open a vault, tap the switcher: the menu touches both edges, right under the top bar.
2. Rotate: it stays open and follows the new width.
3. Tap a vault: it opens and the menu closes. Tap "All vaults": the list opens.
4. Reopen; tap outside, press back, tap the switcher: it closes and nothing changes.
5. Largest font and display size, a vault with a very long name, more vaults than fit: scrolls,
   nothing cut.
6. Dark theme: same contrast. TalkBack: focus moves into the menu, each vault is announced with its
   name and "selected" when current; closing returns focus to the switcher.
7. Run Accessibility Scanner on the open menu; check the 4 screens (home, people, knowledge, other
   vault places).
