# Quickstart: Account Logs

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # OfflineDatabaseTest: migration 5 → 6 and account_parts
```

Unit tests to expect green: `AccountLogsTest`, `AccountLogsRepositoryTest`, `LogsViewModelTest`,
`EmailsSentViewModelTest`, `SettingsMenuTest`, `StringResourcesParityTest`.

## By hand (emulator against the local instance)

Set up the emulator for `monica.test` as usual (`adb root`, `adb reverse` for 443 and 80). Use an
account with more than 25 log entries and more than 5 emails sent (request a few sign-in links).

1. **Drawer**: open the settings drawer; Logs is enabled. Tap it: the drawer closes, Logs opens and
   is highlighted.
2. **Activity**: compare the first rows with `https://monica.test/settings/account/logs`: same
   author, action, sentence, address, same order. Scroll to the bottom: older entries load, none
   twice, until the first entry of the account.
3. **System entry**: find an entry written by the system: author "The system", "No address, so this
   was the application itself".
4. **Emails**: the 5 latest emails show with status and time. Tap one: the note and the copy appear,
   with no clickable link. Tap again: it closes.
5. **Browse all emails**: opens Emails sent; scroll to the end; Back returns to Logs.
6. **Offline**: having opened one email, turn on airplane mode, leave and reopen Logs: the copy and the
   offline notice show; scrolling to the end says a connection is needed; the opened email still
   reads; another one says a connection is needed.
7. **French**: switch the app to French: every text reads as on the web in French (the sentences come
   in the account's language).
8. **Accessibility**: TalkBack reads each activity row whole and each email as a button with its
   expanded state; headings navigate; largest font and display size wrap without cutting; Accessibility
   Scanner shows no issue; dark theme contrast holds.
9. **Session end**: sign out, sign back in offline: no logs are shown from before.
