# Contract: Monica API (Story 0) and the calls the app makes

All under `/api/v1`, in the authenticated group of `routes/api.php` (`auth:sanctum,api`,
`api.token`, `query.body`). Errors keep the API's shape: 422 `{message, errors:{field:[msg]}}`,
404 for anything unreachable, never 403. Every answer carrying a user is `UserResource`.

## Changed: `UserResource` (all user answers)

```json
{
  "data": {
    "type": "user",
    "id": "1",
    "attributes": {
      "first_name": "Michael", "last_name": "Scott",
      "email": "michael.scott@dundermifflin.com", "email_verified": true,
      "has_photo": true,
      "has_password": true,
      "uploads_available": true,
      "has_subscription": false,
      "…": "every attribute already documented"
    },
    "links": {
      "self": "https://…/api/v1/me",
      "photo": "https://…/api/v1/me/photo/96"
    }
  }
}
```

- `has_photo`: `photo_path` is set. `links.photo` is present only when it is true.
- `has_password`: the password column is not null (false for SSO or passkey-only accounts).
- `uploads_available`: `FlagState::isOn('file-upload', account)`, as `ContactPagesResource` says it.
- `has_subscription`: the account has an open subscription that deleting it would stop (false where
  billing is off).

## New: read the photo

`GET /me/photo/{size}`, `size` ∈ {96, 192} (else 404). Answers the WebP bytes with
`Content-Type: image/webp`, `Cache-Control: private, max-age=3600`; 404 without a photo. Same
logic as web `settings.photo.show`, restricted to the token's own user.

## New: replace the photo

`POST /me/photo`, `multipart/form-data`, field `photo`.
Rules (same as web `PhotoController`): `required|image|mimes:jpeg,jpg,png,webp|max:5120|dimensions:max_width=8192,max_height=8192`.
Runs `UpdateUserPhoto` (logs `UserPhotoUpdate`). `InvalidArgumentException` /
`NotEnoughStorageLeft` → 422 on `photo`. Middleware `flag:file-upload`: 404 when uploads are off
(as `contacts.avatar.update`); the app reads `uploads_available` first so it never relies on it.
Answers 200 `UserResource`.

## New: remove the photo

`DELETE /me/photo`. Runs `DestroyUserPhoto` (logs `UserPhotoDeletion`). Answers 200 `UserResource`
(`has_photo: false`). Removing when there is none is not an error.

## New: change the email address

`PUT /me/email`, JSON `{ "email": "new@example.com", "password": "…" }`, throttle
`confirm-password` (5 a minute per user, the web's limiter).

1. The password is checked with `App\Actions\ConfirmPassword` (logs `PasswordConfirmed` /
   `PasswordConfirmationRefused`). Wrong → 422 on `password`: "That is not the right password."
   No password on the account → 422 on `password`: "Your account has no password. Change this from
   Monica on the web, where you can confirm it is you with a passkey." (new string, en + fr).
2. Then the web's rules on `email`: `required|string|lowercase|email|max:255|unique:users` (ignoring
   the user). 422 on `email` with the web's messages.
3. `UpdateUserProfile(first, last, email)`: clears `email_verified_at`, sends the confirmation,
   logs `UserProfileUpdate`.

Answers 200 `UserResource` (`email_verified: false`).

## New: delete the account

`DELETE /me`, JSON `{ "password": "…" }`, throttle `confirm-password`.

1. Password checked as above (422 on `password`).
2. `DestroyAccount(account)`: cancels a subscription, deletes everything, deletes every token of the
   user (so this very token stops working), removes files.
   `ProviderUnreachable` / `AccountDeletionFailed` → 422 on `account` with the web's messages
   (nothing deleted).

Answers **204**. Any later call with the token answers 401.

The web additionally asks to type the email address; the API's password is the stronger proof and is
what a phone can ask. Decided in research R6.

## Not added: MCP tools

No MCP tool exists for the user today. Password-guarded actions are not offered to an assistant (it
must never be handed the person's password), and a photo upload through MCP has no consumer.
Decided in research R7; the spec's FR-M-006 is updated to say so.

## Documentation and tests (Monica's definition of done)

- `resources/docs/api/03-profile.php`: the four new attributes, `links.photo`, and five sections
  (`me-photo-show`, `me-photo-update` with `'flag' => ['file-upload']`, `me-photo-destroy`,
  `me-email-update`, `me-destroy`), each with rate limit, body params, returns, errors.
  `BuildOpenApiDocumentTest` fails until every new route is described.
- Feature tests in `tests/Feature/Controllers/Api/` (`MePhotoControllerTest`,
  `MeEmailControllerTest`, `MeDestroyTest`, additions to `MeControllerTest`): success, each 422,
  404s (size, no photo, flag off), throttling, another user's data unreachable, tokens revoked after
  deletion, log entries.
- `RouteProtectionTest`: the two new password-guarded routes are listed as needing a credential.
- Translations: the new message in `lang/en.json` and `lang/fr_FR.json` (others follow Monica's
  usual process).

## Calls the app makes

| Call | When | Handles |
|---|---|---|
| `GET /me` | Signed-in app starts; Profile opens; Try again | 200 → update stored user; offline → copy |
| `PUT /me` `{first_name,last_name}` | Save changes | 200, 422 per field |
| `GET` `links.photo` | After any user answer with a photo | Image via `ApiClient.getImage` (same origin), memory only |
| `POST /me/photo` (multipart `photo`) | Photo picked and checked | 200, 422 on `photo`, 404 → uploads off |
| `DELETE /me/photo` | Remove confirmed | 200 |
| `PUT /me/email` `{email,password}` | Password dialog confirmed | 200, 422 on `password` / `email`, 429 → "Too many attempts" |
| `DELETE /me` `{password}` | Deletion confirmed | 204 → session ended, 422 on `password` / `account`, 429 |

An instance without `has_photo` in `/me` is older: the app does not call the four new endpoints.
