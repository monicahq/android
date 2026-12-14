# Quickstart: Bottom menu without labels

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

Expected: green.

## By hand (emulator or device)

1. Open a vault: the bottom menu shows five icons and no text, on Dashboard, People, a contact,
   Knowledge and a note.
2. The current place has the pill behind its icon; tapping it does nothing, tapping another opens it.
3. Add and Things look disabled and do nothing.
4. Switch to French and set the font to the largest: nothing cut or overlapping.
5. TalkBack: each icon is announced with its name and as a tab; the current one as selected; Add and
   Things as unavailable. Run Accessibility Scanner: no target-size or label finding.
6. Check the previews (light, dark, French, 2x font) in Android Studio.
