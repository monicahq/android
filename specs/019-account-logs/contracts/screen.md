# Contract: Logs and Emails sent screens

Both screens are stateless composables drawing their `UiState`, with previews of every state in light
and dark. Wording is the web's (`lang/en.json`, `lang/fr_FR.json`); French in brackets.

## Navigation

- Drawer entry **Logs** (`SettingsEntry.Logs`, `built = true`) → `LogsDestination`, `launchSingleTop`.
  The drawer highlights Logs on both `LogsDestination` and `EmailsSentDestination`.
- Logs top bar: title "Logs" (Historique), navigation icon opens the drawer, as Preferences does.
- "Browse all emails" → `EmailsSentDestination`. Its top bar: title "Emails sent", a back arrow
  labelled "Back to the logs" (Retour à l'historique). System Back returns to Logs.

## Logs screen (one `LazyColumn`, pull to refresh)

Emails sent comes first, unlike the web: it holds five rows at most, while Activity keeps loading as
it scrolls and would otherwise hide it from TalkBack, Switch Access and keyboard users (research R9).

1. `StaleNotice(staleSince)` when shown offline.
2. Heading **Emails sent** (E-mails envoyés) + the web's description.
3. Up to 5 email rows, or "No email has been sent yet" + sentence, or the section's error with Retry.
4. "Browse all emails" button (text button, 48 dp) when `showBrowseAll`.
5. Heading **Activity** (Activité) + description "Every action that touched this account, newest
   first, with where it came from."
6. Activity rows, or the empty state "Nothing has happened yet" + sentence, or the section's error
   with Retry, or a loading indicator ("Loading the logs").
   Row (one TalkBack element, not clickable):
   - **author** (title style) · `action` (monospace, small, wraps anywhere)
   - description (body)
   - "3 hours ago · 10 Dec 2026, 12:04" · ip address (monospace) or "No address, so this was the
     application itself"
7. At the end: loading row ("Loading more", announced), or the load-more error with Retry, or, offline
   with more to load, "Connect to the internet to see older entries."

The two sections load independently: a failed email list does not hide the activity. The Refresh
action is on the list and on every row TalkBack focuses (rows, section titles, empty states).

## Email row (shared)

- Clickable row (48 dp min), role Button, state expanded / collapsed
  (`stateDescription`) and the matching expand or collapse action, chevron icon decorative (rotation without animation when animations are off).
- Mail icon (decorative) · **subject** (omitted when missing) · "To: address" · status chip with its
  word (Delivered / On its way / Bounced / Marked as spam; tone colours, contrast checked) ·
  "Sent 3 hours ago" (with the exact moment for TalkBack).
- Expanded: the note "We remove the links from this copy, since they have probably expired." (italic,
  small, centred), then the copy rendered from HTML; or a small progress "Loading the email"; or
  "You need a connection to read this email."; or the error with Retry.
- The copy is plain text with styles: no clickable link.

## Emails sent screen

`StaleNotice`, the page description alone (the top bar already titles it) "Every email we sent to your account, most recent first. Open one
to read what was sent.", the email rows, the end-of-list states as Activity ("Connect to the internet
to see older emails."), the empty state, pull to refresh.

## Accessibility

- Section titles are headings; reading order follows the visual order.
- An activity row is read as one item: author, action, sentence, moment, address.
- Status is a word, never colour alone. Loading, errors and "loading more" are announced (live region
  polite).
- Everything wraps at the largest font; long IPv6 addresses and action keys break anywhere.
- Contrast 4.5:1 for text in both themes, including the status chips.

## New strings (English · French, from the web unless marked new)

Activity · Activité; Every action… · Chaque action…; Nothing has happened yet · Rien ne s'est encore
passé; Every change to your account… · Chaque changement…; No address, so this was the application
itself · Aucune adresse, c'était donc l'application elle-même; Emails sent · E-mails envoyés; If one
you expected… · Si l'un que vous attendiez…; No email has been sent yet · Aucun e-mail n'a encore été
envoyé; The emails we send you… · Les e-mails que nous vous envoyons…; Browse all emails · Voir tous
les e-mails; Delivered · Distribué; On its way · En cours d'acheminement; Bounced · Rejeté; Marked as
spam · Signalé comme indésirable; Sent %s · Envoyé %s; To: %s · À : %s; We remove the links… · Nous
retirons les liens…; Every email we sent… · Chaque e-mail que nous avons envoyé…; Back to the logs ·
Retour à l'historique.
New (app only): Loading the logs · Chargement de l'historique; Loading more · Chargement de la suite;
Connect to the internet to see older entries · Connectez-vous à Internet pour voir les entrées plus
anciennes; Connect to the internet to see older emails · Connectez-vous à Internet pour voir les
e-mails plus anciens; Loading the email · Chargement de l'e-mail; You need a connection to read this
email · Il faut une connexion pour lire cet e-mail; Expanded / Collapsed state descriptions (reuse the
app's existing ones if present).
