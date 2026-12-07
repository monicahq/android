# Quickstart: Mark a Contact as a Favourite

## Automated

```sh
./gradlew spotlessApply lintDebug testDebugUnitTest koverVerifyDebug assembleDebug
```

The tests that prove the feature (see [contracts/favourite.md](contracts/favourite.md)):

- `ApiClientTest`: a `PUT` is sent with its body and is renewed once on 401.
- `ContactRepositoryTest`: the body is `{"favourite":true|false}`. On 200 the header is parsed, the
  copy is replaced and the vault is said changed. On 404 the copy is removed. On 422 or offline the
  copy is unchanged and nothing is said.
- `ContactViewModelTest`: off → on and on → off with their messages; a second tap while saving is
  ignored; `Failed`, `Invalid`, `NotFound` and `SessionEnded`; a tap before the header is loaded is
  ignored; a stale header becomes fresh after success.
- `PeopleViewModelTest` and `VaultViewModelTest`: a change in their vault reloads, and a change in
  another vault does not.

No `connectedDebugAndroidTest` change: no Keystore or SQLCipher code is touched.

## By hand (emulator or device, against a Monica instance)

1. Open a contact who is not a favourite: an outlined star shows on the face's corner. With TalkBack,
   it reads "Favourite", a toggle, off.
2. Tap it: a short progress ring ("Saving…", disabled), then a filled amber star and "Marked as a
   favourite.". TalkBack reads the toggle as on.
3. Go back to People: the contact is in the Favourites group, and the Favourites filter count went
   up. Go back to the vault dashboard: they are in Favourite people. On the web, the contact's star
   is filled.
4. Tap the star again: it is outlined, "No longer a favourite.", and People and the dashboard drop
   the contact.
5. Airplane mode: open the contact (its offline copy, marked as not up to date) and tap the star. It
   stays as it was, and the snackbar says the instance can't be reached. Turn the network back on
   and tap: it changes once.
6. Tap twice quickly: only one change is made.
7. A contact with a photo, dark theme, font at 200 %, French, rotation: the star stays at the corner,
   readable, with a 48 dp target. Run Accessibility Scanner on the screen.
8. Keyboard or Switch Access: the star can be reached and toggled, and the focus is visible.
