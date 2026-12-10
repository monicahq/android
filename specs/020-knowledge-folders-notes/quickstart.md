# Quickstart: Knowledge folders and notes

## Automated checks

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
./gradlew connectedDebugAndroidTest   # OfflineDatabaseTest: migration 6 → 7 and knowledge_parts
```

Unit tests to expect green: `KnowledgeTest`, `NoteBlocksTest`, `KnowledgeRepositoryTest`,
`KnowledgeViewModelTest`, `NoteViewModelTest`, `StringResourcesParityTest`.

## By hand (emulator against the local instance)

Set up the emulator for `monica.test` (`adb root`, `adb reverse` for 443 and 80). On the web, in one
vault, make three folders (one empty), a few notes and one list; write one note using every
formatting: headings 1 to 3, bold, italic, strikethrough, inline code, nested bullets and numbers,
tasks done and not done, a quote, a fenced code block, a table, a rule, `<b>raw html</b>`, an image,
an `https` link, a bare `https://` address and a `javascript:` link. Write one empty note.

1. **Tab**: open the vault: Knowledge is enabled in the navigation bar. Tap it: selected, screen
   titled Knowledge. Switch to People and back, and to Dashboard.
2. **Contents**: compare with `https://monica.test/vaults/{vault}/knowledge`: same summary, folders in
   the same order, same counts, notes and lists together by title, "Edited …" on each note, the list
   dimmed with "Not in the app yet", the empty folder says so.
3. **Note**: tap the formatted note: each formatting matches the web; raw HTML reads as text; the image
   shows its description only; the `https` link and bare address open the browser; the `javascript:`
   link is plain text; tasks show their state and cannot be ticked; text can be selected. Rotate: same
   place. Open the empty note: "This note is empty."
4. **Contact page**: open a contact, tap Knowledge in its navigation bar: Knowledge opens.
5. **Deleted**: delete a note on the web, open it in the app: "This note no longer exists.", Go back,
   it is gone from the list.
6. **Offline**: having opened two notes, turn on airplane mode, reopen Knowledge: the copy and the
   notice; both notes open with the notice; another note says a connection is needed with Try again.
7. **Empty vault**: a vault with no folder shows "Nothing in Knowledge yet" and its explanation.
8. **French**: switch the app to French: every text as on the web in French.
9. **Accessibility**: TalkBack reads each row whole (lists say "Not in the app yet"); headings
   navigation moves through folders and through a note's headings; task items say Done / Not done;
   largest font and display size wrap without cutting; Accessibility Scanner shows no issue; dark
   theme contrast holds for links and dimmed rows.
10. **Session end**: sign out, sign back in offline: no Knowledge is shown from before.
