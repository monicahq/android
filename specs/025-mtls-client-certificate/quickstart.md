# Quickstart: validating client certificates

## Prerequisites

- Unit tests: `./gradlew testDebugUnitTest` (no device).
- By hand: an emulator or phone, and a Monica behind a proxy that requires a client certificate. For
  example nginx with `ssl_verify_client on;` and a test CA, in front of the local instance of
  `docs`/the emulator note (`adb reverse`).
- Create a CA, a client certificate signed by it, and one signed by another CA. Install both
  `.p12` files on the phone (Settings, Security, Install a certificate, VPN & app user certificate).

## Scenarios

1. **No certificate**: save the proxy address without choosing one. Expected: "requires a client
   certificate" and an action to choose one; the previous instance is untouched.
2. **Valid certificate**: choose the good one, save. Expected: check succeeds, sheet closes.
3. **Sign in**: log in (the browser must hold the certificate too, import it in the browser), open
   a vault and a contact with a photo. Expected: everything loads; the proxy log shows the client
   certificate on every request.
4. **Wrong certificate**: choose the one from the other CA. Expected: "not accepted", the choice is
   kept in the sheet, nothing saved.
5. **Removed certificate**: delete it in Android's settings while signed in, then refresh a vault.
   Expected: "no longer available" message; still signed in; offline copy still readable.
6. **Other host**: switch to a recording server (`https`, any address). Expected: it never receives
   a client certificate (log), the sheet shows "None".
7. **Default instance**: type `my.monicahq.com`. Expected: no "Client certificate" row.
8. **Restart**: kill the app, restart the phone. Expected: still works without choosing again.
9. **Accessibility**: TalkBack reads the row name, role and value; the remove action has its own
   name; font scale at maximum wraps; Accessibility Scanner clean.

## Done when

`./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug` passes and the
scenarios above were checked by hand.
