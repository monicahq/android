# Research: Account Logs

All decisions below come from reading the web page (`resources/views/app/settings/account/logs/`),
its view models, the API controllers and resources (`Api/LogController`, `Api/EmailSentController`,
`LogResource`, `EmailSentResource`) and the app's existing patterns (`specs/015-contact-timeline`,
`specs/018-account-preferences`). The spec had no open question.

## R1. Endpoints: the API is complete

- **Decision**: use `GET /api/v1/logs?page&per_page`, `GET /api/v1/emails-sent?page&per_page` and
  `GET /api/v1/emails-sent/{id}` as they are. `GET /logs/{id}` is not used: a list row already holds
  every attribute.
- **Rationale**: the four routes exist, are read only and paged (`meta.page`, `meta.per_page`,
  `meta.total`). The log's `description` is already written in the account's language; `author` is
  already "The system" (translated) for the product's own entries.
- **Alternatives**: none needed; no Monica change (constitution: the API is extended only when
  something is missing).

## R2. Page sizes and order

- **Decision**: Activity loads 25 entries a page (API default); the Logs screen asks for the 5 latest
  emails (`per_page=5`, as the web's `EMAILS_SHOWN`) and shows "Browse all emails" when
  `meta.total > 5`; the Emails sent screen loads 25 a page.
- **Rationale**: the web's 5-per-page activity is a desktop "load more" button; on a phone the list
  loads the next page when its end comes into view, so a larger page means fewer requests (60 per
  minute, shared with the web).
- **Alternatives**: reuse the Emails sent first page (25) for the Logs section — rejected: the two
  screens would overwrite each other's offline copy.

## R3. Paging without duplicates or gaps

- **Decision**: page numbers, newest first, as the API orders them (`id` desc for logs, `sent_at`
  then `id` desc for emails). Rows already loaded are dropped by id when a page is appended; the next
  page exists while `loaded < total` and the last page was not empty. Same rule as
  `ContactTimelineRepository.withNext`.
- **Rationale**: the log is append only and emails are never deleted, so a new row only pushes older
  rows down: page offsets can repeat a row, never skip one. Dropping by id fixes the repeat.
- **Alternatives**: cursor paging — the API offers page numbers only.

## R4. Offline copy

- **Decision**: one new Room table `account_parts` (database version 6, auto-migration from 5), a
  row per part, its content as JSON, like `contact_parts`. Parts: `activity` (every entry loaded so
  far), `latest_emails` (the Logs section), `emails` (every email loaded on Emails sent),
  `email:{id}` (the copy of an email once opened). Exposed as `OfflineCopy.account: AccountCopy`
  with `one(part)` and `replace(owner, part, now)`.
- **Rationale**: the constitution requires both screens to read offline. A JSON part per screen is the
  pattern already used for People lists and contact parts; erasure needs no work since the whole
  database is erased in one place. Nothing about the account is per vault, so the key is the part
  alone (the database is already per instance and account).
- **Alternatives**: keep it in `AuthStore` like the preferences (018) — rejected: lists that grow
  with paging do not belong in the session record. In-memory only — violates principle VIII.

## R5. Email copy rendering

- **Decision**: the `body` is HTML cleaned by the instance (`CreateEmailSent`: HTML Purifier, then
  every `http(s)://` address removed). Render it with Compose's `AnnotatedString.fromHtml` in a plain
  `Text`, with no link listener; paragraphs and lists keep their breaks.
- **Rationale**: native, no WebView (principle V), no library; links are already gone server-side and
  none is made clickable.
- **Alternatives**: `HtmlCompat.fromHtml` into a `Spanned` (needs an `AndroidView`); stripping tags to
  plain text (loses paragraphs).

## R6. Times

- **Decision**: the view models hand epoch milliseconds to the screen; the screen writes the relative
  moment with `DateUtils.getRelativeTimeSpanString` and the exact one with
  `DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)` in the phone's zone and locale. Both
  are visible on the row ("3 hours ago · 10 Dec 2026, 12:04") and read by TalkBack.
- **Rationale**: platform formatting, localised (principle VI). The web shows the exact moment on
  hover, which a phone has no equivalent for; always showing it is simpler than a tooltip.
- **Alternatives**: a tooltip on long press — a gesture-only action, would need an alternative.

## R7. What is left out

- `integration_call` ("See the request"): no integration activity screen yet (spec Assumptions).
- `source`, `parameters`, `email_type`, `delivered_at`, `bounced_at`, `complained_at`: not shown by
  the web either; `delivery_status` already reads them. Not parsed.
- An unknown `delivery_status`: the row shows without a status word, never an error.

## R8. Shared email row and opening

- **Decision**: the email row composable and the "open an email" rules are shared by both screens:
  `EmailRow` in `LogsScreen.kt` (internal), and a pure `openEmail`/`emailCopyLoaded` pair of
  functions on a `Map<String, EmailCopyState>` in `AccountLogs.kt`, used by both view models.
- **Rationale**: two real consumers (principle I); keeps the rules in tested pure code (principle IV).

## R9. Emails sent above Activity (accessibility review)

- **Decision**: the Logs screen shows Emails sent (five rows and "Browse all emails") before
  Activity, the reverse of the web.
- **Rationale**: Activity loads its next page whenever its last row comes into view. Placed after it,
  the emails could only be reached by stepping through every entry of the account: TalkBack's
  heading navigation cannot jump to rows that are not composed yet. Five rows on top cost nothing to
  pass. Found by the `accessibility-reviewer` agent (WCAG 2.4.1, 2.1.1).
- **Alternatives**: a link to Emails sent at the top, keeping the web's order. Rejected: two ways to
  the same list, and the latest emails would still be out of reach on the Logs screen itself.
