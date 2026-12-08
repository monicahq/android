# Research: Settings Menu and Profile

Facts about Monica come from the Monica repository (`../monica`), read on 2026-12-08: `routes/api.php`,
`routes/web.php:765-777, 1015-1017`, `app/Http/Controllers/Api/MeController.php`,
`app/Http/Resources/UserResource.php`, `App/Settings/Account/Profile/{Photo,Email}Controller.php`,
`App/Settings/Account/AccountController.php`, `app/Actions/{UpdateUserProfile,UpdateUserPhoto,
DestroyUserPhoto,DestroyAccount,ConfirmPassword}.php`, `app/Models/{User,Account}.php`,
`app/Mcp/Servers/MonicaServer.php`, `resources/docs/api/03-profile.php`,
`resources/views/app/settings/account/profile/index.blade.php`, `lang/fr_FR.json`.

## R1 — Where the menu lives and how it opens

- **Decision**: one Material 3 `ModalNavigationDrawer` wrapping the signed-in `NavHost` in
  `SignedInApp`, its open state in `AccountViewModel` (`menuOpen`), opened by every existing
  `onAccountClick` and by Profile's menu button. It replaces `AccountSheet`, which is deleted.
  `gesturesEnabled = menuOpen`: a swipe closes it, but an edge swipe never opens it (it would fight
  the system Back gesture and the contact page's horizontal tabs). `ModalDrawerSheet(drawerState)`
  gives the predictive Back.
- **Rationale**: the design is a modal drawer from the start edge; one drawer for the whole app
  means one place to add entries later. The view model already owns "the account sheet is open"
  and forgets it when the session ends.
- **Alternatives**: a drawer per screen (three copies); keep the bottom sheet and add a "Settings"
  row (does not match the design); a `settings` screen with a list (the design is a drawer).
- **API checked (Context7, material3)**: `ModalNavigationDrawer(drawerContent, modifier,
  drawerState, gesturesEnabled, scrimColor, content)`; `NavigationDrawerItem(label, selected,
  onClick, modifier, icon, badge, shape, colors, interactionSource)` — no `enabled` parameter.

## R2 — Entries not built yet

- **Decision** (user's choice in the spec): every entry of the design is shown in its group.
  Built entries are `NavigationDrawerItem`s. Entries not built are a row of the same geometry, not
  clickable, with a "Coming soon" badge, and `semantics(mergeDescendants = true) { disabled() }`.
  The list is a pure `enum class SettingsEntry` with a `built` flag, so a later feature enables its
  entry by flipping it and adding its route.
- **Rationale**: `NavigationDrawerItem` cannot be disabled (R1). Fading with alpha would break the
  4.5:1 contrast; the badge says it in words (not by colour alone).
- **Alternatives**: hide unbuilt entries (refused by the user); snackbar "coming soon" on tap
  (a control that does nothing but talk is worse for TalkBack than a disabled one).

## R3 — The Profile destination

- **Decision**: `@Serializable data object ProfileDestination`, a `composable` pushed above the
  current screen; its top bar's navigation icon is the menu (design), Back pops it. While it is on
  top, `AccountViewModel.current = Profile` so the drawer highlights it. Choosing Profile while on
  Profile only closes the drawer (no second copy on the stack: `launchSingleTop`).
- **Rationale**: matches the design and the platform (top-level settings screen with a drawer);
  Back stays predictable.

## R4 — Where the profile copy lives (offline, Principle VIII)

- **Decision**: the profile is already stored: `SignedInUser` is kept encrypted with the session in
  `AuthStore` (excluded from backups, erased at every session end, and the session itself dies with
  the 30-day refresh token). It gains `firstName`, `lastName`, `emailVerified`, `syncedAt` (defaults
  keep older stored sessions readable). `SessionManager.updateUser()` replaces it after every user
  answer. The photo's address and bytes are **not** stored: like contacts' photos, they live in
  memory only (`AvatarRepository`, specs/005 R4); offline the initials show.
- **Rationale**: no new table, no Room migration, one source for the account button, the menu and
  Profile. Same encryption, erasure and backup rules as the offline copy.
- **Alternatives**: a `ProfileCopy` in `OfflineCopy` (duplicates the stored user); keeping the
  photo on disk (breaks the rule that photos never touch the disk).

## R5 — Knowing whether the instance has the new endpoints

- **Decision**: `has_photo` present in `/me` ⇒ the instance has Story 0. Absent ⇒
  `ProfileFeatures.none`: name only; photo, email and delete say the instance must be updated.
- **Rationale**: one read the app already makes; same approach as specs/016 (attributes present or
  not). No version parsing.

## R6 — The credential for the email change and the deletion

- **Decision**: the API takes the current `password` in the request body and checks it with
  Monica's existing `ConfirmPassword` action (same logs as the web), under the web's
  `confirm-password` limiter (5 a minute). Deletion asks for the password only, as the design does;
  the web's "type your email address" is not added.
- **Facts**: no API route checks a password today; the web uses a 3-hour session confirmation
  (`password.confirm`) with password, passkey or emailed link; `users.password` is null for SSO and
  passkey-only accounts.
- **Consequences**: an account without a password gets a 422 saying to do it from the web
  (`has_password: false` lets the app say it before asking). Passkeys cannot be checked from a token.
- **Alternatives**: a short-lived "confirmed" token from a `POST /me/confirm-password` endpoint (two
  calls and a state on the server for no gain); opening the web in a Custom Tab for these actions
  (leaves the app, loses the design).

## R7 — MCP

- **Decision**: no MCP tool in this feature; the spec's FR-M-006 is narrowed accordingly.
- **Facts**: MCP has no tool for the user at all today (`MonicaServer::$tools`).
- **Rationale**: password-guarded actions must never be performed by an assistant (it would have to
  be handed the password). A photo upload tool has no consumer.

## R8 — Ending the session after a deletion

- **Decision**: on 204, `SessionManager.accountDeleted()` ends the session with
  `SignOutReason.AccountDeleted`: same erasure as a sign-out (tokens, offline copy, memory), but no
  revocation call and no pending revocation (the instance already deleted the tokens; a pending one
  would retry for 30 days). The welcome screen shows "Your account is deleted. Everything in it is
  gone." as an information.
- **Alternatives**: `logOut()` (sends a useless revocation and stores a pending one when it fails).

## R9 — The photo

- **Decision**: reuse 014's pieces: `PickVisualMedia(ImageOnly)` (no permission), `PhotoSource.read`,
  `checkPhoto` (JPEG/PNG/WebP, 5 MB — the same rules as the user photo on the web),
  `ApiClient.postFile(path, "photo", …)`, `PhotoAnswer`. No camera button: the design has only
  "Choose a photo". After an answer, the new `links.photo` is fetched through `AvatarRepository`
  (the address does not change, so its memory entry is dropped first, as `ContactRepository` does).
- **Note**: `checkPhoto`, `PickedPhoto`, `MAX_PHOTO_BYTES` move from `contact/PhotoSource.kt` only if
  a second package makes it awkward; importing from `contact` is acceptable (Principle I).

## R10 — Strings

English from the web where it exists; French from Monica's `lang/fr_FR.json`. † = new text, French
written here.

| Key | English | French |
|---|---|---|
| settings_menu_title | Settings | Paramètres |
| settings_open_menu | Open the settings menu | Ouvrir le menu des paramètres |
| settings_group_you | YOU | VOUS |
| settings_group_contacts | CONTACTS AND TYPES | CONTACTS ET TYPES |
| settings_group_possessions | POSSESSIONS | BIENS |
| settings_group_account | ACCOUNT | COMPTE |
| settings_profile | Profile | Profil |
| settings_security | Security and access | Sécurité et accès |
| settings_preferences | Preferences | Préférences |
| settings_notifications | Notifications | Notifications |
| settings_logs | Logs | Historique |
| settings_export_import | Export and import | Export et import |
| settings_contacts_more | Contacts and more | Contacts et plus |
| settings_keep_in_touch | Keep in touch | Garder le contact |
| settings_templates | Templates | Modèles |
| settings_value_lists | Value lists | Listes de valeurs |
| settings_relationship_types | Relationship types | Types de relation |
| settings_life_event_types | Life event types | Types d’événement de vie |
| settings_locations | Locations | Emplacements |
| settings_possession_types | Possession types | Types de bien |
| settings_possession_tags | Possession tags | Mots-clés de bien |
| settings_possession_conditions | Possession conditions | États de bien |
| settings_billing | Billing | Facturation |
| settings_coming_soon † | Coming soon | Bientôt disponible |
| profile_title | Profile | Profil |
| profile_photo_title | Profile photo | Photo de profil |
| profile_photo_choose | Choose a photo | Choisir une photo |
| profile_photo_remove | Remove the photo | Supprimer la photo |
| profile_photo_remove_title | Remove it for good? | Supprimer définitivement ? |
| profile_photo_keep † | Keep it | La garder |
| profile_photo_help | A square photo reads best. JPEG, PNG or WebP, up to 5 MB. Without one you keep your initials on a coloured background. | Une photo carrée s’affiche le mieux. JPEG, PNG ou WebP, jusqu’à 5 Mo. Sans photo, vous gardez vos initiales sur un fond coloré. |
| profile_photo_too_big | The photo must be under 5 MB. | La photo doit faire moins de 5 Mo. |
| profile_photo_wrong_type † | Choose a JPEG, PNG or WebP photo. | Choisissez une photo JPEG, PNG ou WebP. |
| profile_uploads_off | Uploads are unavailable on this account for now. | Les envois de fichiers sont indisponibles sur ce compte pour le moment. |
| profile_photo_description † | Your profile photo | Votre photo de profil |
| profile_photo_sending † | Sending the photo… | Envoi de la photo… |
| profile_details_title | Details | Détails |
| profile_first_name | First name | Prénom |
| profile_last_name | Last name | Nom |
| profile_save_changes | Save changes | Enregistrer les modifications |
| profile_name_saved † | Your name is saved. | Votre nom est enregistré. |
| profile_email_title | Email address | Adresse e-mail |
| profile_email_help | Change it and we will ask you to confirm the new one. We ask for a credential first. | Changez-la et nous vous demanderons de confirmer la nouvelle. Nous demandons d’abord un identifiant. |
| profile_email_save | Save this address | Enregistrer cette adresse |
| profile_email_unverified † | Waiting for confirmation: open the message we sent to this address. | En attente de confirmation : ouvrez le message envoyé à cette adresse. |
| profile_email_saved † | Your email address is saved. Confirm it from its inbox. | Votre adresse e-mail est enregistrée. Confirmez-la depuis sa boîte de réception. |
| profile_password_title † | Confirm it is you | Confirmez que c’est vous |
| profile_password_email_text † | Enter your password to change the address you sign in with. | Saisissez votre mot de passe pour changer l’adresse avec laquelle vous vous connectez. |
| profile_password_label † | Your password | Votre mot de passe |
| profile_password_help † | Enter it to confirm it is you. | Saisissez-le pour confirmer que c’est vous. |
| profile_password_show † | Show the password | Afficher le mot de passe |
| profile_no_password † | Your account has no password. Do this from Monica on the web, where you can confirm it is you with a passkey. | Votre compte n’a pas de mot de passe. Faites-le depuis Monica sur le web, où vous pouvez confirmer que c’est vous avec une clé d’accès. |
| profile_delete_title | Delete your account | Supprimer votre compte |
| profile_delete_text | Everything you have put in Monica is deleted with it: every vault, every person in them, every note and every photograph. We keep no copy, so nothing can be recovered afterwards. | Tout ce que vous avez mis dans Monica est supprimé avec lui : chaque coffre, chaque personne qui s’y trouve, chaque note et chaque photographie. Nous n’en gardons aucune copie, donc rien ne peut être récupéré ensuite. |
| profile_delete_subscription | Your subscription stops the moment the account is gone. The days already paid for are not refunded, and your invoices stay with Stripe. | Votre abonnement s’arrête au moment où le compte disparaît. Les jours déjà payés ne sont pas remboursés, et vos factures restent chez Stripe. |
| profile_delete_dialog_title † | Delete your account? | Supprimer votre compte ? |
| profile_delete_dialog_text † | Every vault, every person in them, every note and every photograph is deleted. We keep no copy, so nothing can be recovered afterwards. | Chaque coffre, chaque personne qui s’y trouve, chaque note et chaque photographie est supprimé. Nous n’en gardons aucune copie, donc rien ne peut être récupéré ensuite. |
| profile_delete_confirm † | Delete my account | Supprimer mon compte |
| profile_cancel | Cancel | Annuler |
| profile_offline † | You need a connection to change your profile. | Il faut une connexion pour modifier votre profil. |
| profile_instance_too_old † | Update your Monica instance to change this from the app. | Mettez à jour votre instance Monica pour modifier ceci depuis l’application. |
| profile_loading † | Loading your profile | Chargement de votre profil |
| account_deleted | Your account is deleted. Everything in it is gone. | Votre compte est supprimé. Tout ce qu’il contenait a disparu. |
| auth_error_too_many † | Too many attempts. Wait a minute, then try again. | Trop de tentatives. Attendez une minute, puis réessayez. |

Existing keys reused: `account_button`, `account_sign_out`, `welcome_instance_settings`,
sign-out dialog strings, `StaleNotice` strings, connection errors. `account_connected` and the sheet's
title are removed with `AccountSheet` if nothing else uses them.

## R11 — Icons

- **Decision**: new vector drawables from the Monica design system's glyphs (same source and header
  comment as the existing `ic_*.xml`): `ic_menu`, `ic_lock`, `ic_file`, `ic_calendar_repeat`,
  `ic_list`, `ic_relationship`, `ic_tag`, `ic_hash`, `ic_coin`, `ic_sign_out`. Reused: `ic_profile`,
  `ic_settings`, `ic_reminder`, `ic_timeline`, `ic_organization`, `ic_template`, `ic_life_event`,
  `ic_place`, `ic_star_outline`, `ic_instance`.
- **Rationale**: no icon library (Principle I); consistent with the app's other glyphs.

## R12 — 429 Too Many Requests

- **Decision**: `ApiClient` maps 429 to a new `AuthError.TooManyRequests` ("Too many attempts. Wait
  a minute, then try again."), shown in the password dialog. Today 429 falls into `ServerError`,
  which would mislead someone mistyping their password six times.
