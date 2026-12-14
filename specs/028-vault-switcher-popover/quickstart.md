# Quickstart

1. `./gradlew testDebugUnitTest --tests '*VaultMenu*'`
2. Run the app, open any vault screen, tap the vault name: the card opens under the bar, equal
   margins left and right, rounded, shadow, content as before.
3. Check by hand: rotate (landscape and tablet width capped), font scale 200 %, French, an RTL
   locale, TalkBack (expanded state, heading, selected vault), tap outside and back close it.
4. `./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug`
