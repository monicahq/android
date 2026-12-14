# Quickstart: Keep the bottom menu in the settings screens

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

By hand (emulator or device, see `take-screenshot` and the emulator memory notes):

1. Open a vault, open the account menu, pick Preferences: the bottom menu is shown, no place selected.
2. Tap People: People of that vault opens; Back leads to the dashboard.
3. Repeat for Profile, Logs, and Logs > browse all emails (bar still there). Open another settings
   screen from the menu while on one: bar stays, same vault.
4. From the vault list (no vault yet), open Preferences: no bar, no gap.
5. French; largest font: last setting scrolls fully above the bar.
6. TalkBack: five places announced with name; Add and Things unavailable; none selected.
7. Run `accessibility-reviewer` and Accessibility Scanner.
