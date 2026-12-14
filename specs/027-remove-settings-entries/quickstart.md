# Quickstart: Remove settings menu entries

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

By hand (emulator or device, see `take-screenshot`):

1. Open a vault, open the account menu: Notifications, Export and import and Billing are not
   listed; there is no "Account" heading; the three groups and 14 entries are in order.
2. Profile, Preferences and Logs still open and work.
3. French: same check, no "Facturation", "Export et import" or "Compte" heading.
4. TalkBack: swipe through the menu, headings announced as headings; largest text: last entry
   ("Possession conditions") fully visible.
