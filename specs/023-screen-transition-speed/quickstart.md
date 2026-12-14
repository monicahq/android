# Quickstart: Faster screen transitions

1. `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
2. Install on an emulator or device and sign in.
3. Open a vault, then People, then a contact. Press back three times.
   Expected: each change is short and soft; the new screen is readable at once (< 300 ms).
4. Open the account menu sheet and the Knowledge section, go back: same effect everywhere.
5. Developer options > "Animator duration scale" = off (or Settings > Remove animations), repeat
   step 3. Expected: screens change immediately.
6. Back gesture: drag slowly; the preview of the previous screen is unchanged.
