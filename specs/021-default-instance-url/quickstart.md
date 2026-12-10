# Quickstart: Default instance address my.monicahq.com

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug assembleRelease
```

`InstanceTest` proves both defaults (see [contracts/default-instance.md](contracts/default-instance.md)).

## By hand

1. **Debug build, fresh install** (`adb uninstall com.monicahq.android` first): the welcome screen
   says `monica.test`; "Log in" opens the local instance (see the emulator ↔ local instance setup).
2. **Release build, fresh install**: the welcome screen says `my.monicahq.com`; "Log in" and
   "Create an account" open the sign-in and registration pages of `https://my.monicahq.com`.
3. **Release build**: save a self-hosted address, open the instance sheet, tap "Reset to default":
   the field shows `https://my.monicahq.com`. Empty the field and save: the welcome screen says
   `my.monicahq.com`.
4. **Upgrade**: with an address already saved, install the new build over the old one: the saved
   address and the session are unchanged.
