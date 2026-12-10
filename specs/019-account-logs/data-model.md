# Data Model: Account Logs

All types are pure Kotlin in `account/AccountLogs.kt`, `@Serializable` where they are kept offline.

## LogEntry

| Field | Type | From the API | Rule |
|---|---|---|---|
| id | String | `id` | required; a row without it is dropped |
| author | String | `attributes.author` | required |
| action | String | `attributes.action` | required; any key accepted |
| description | String | `attributes.description` | required |
| ipAddress | String? | `attributes.ip_address` | null → "No address, so this was the application itself" |
| createdAt | Long | `attributes.created_at` (seconds) | stored in milliseconds; required |

## EmailSent

| Field | Type | From the API | Rule |
|---|---|---|---|
| id | String | `id` | required |
| subject | String? | `attributes.subject` | null or blank → row shows no subject line |
| emailAddress | String | `attributes.email_address` | required |
| status | DeliveryStatus? | `attributes.delivery_status` | unknown value → null (no status word) |
| sentAt | Long? | `attributes.sent_at` (seconds) | stored in ms; null → no "Sent :time" |

`DeliveryStatus`: `Delivered` ("delivered", success tone), `Sent` ("sent", "On its way", warning
tone), `Bounced` ("bounced", danger), `Complained` ("complained", "Marked as spam", danger). The word
is always shown; the tone only adds colour.

## EmailCopy

`id: String`, `body: String?` (HTML as the instance cleaned it). Null or blank (an email recorded
before the instance kept copies): the opened row shows the note alone, as the web does. Read from
`GET /emails-sent/{id}`.

## Paged lists

```text
LogPage(entries: List<LogEntry>, total: Int, nextPage: Int?)
EmailPage(emails: List<EmailSent>, total: Int, nextPage: Int?)
```

- `nextPage` = `page + 1` while `items.size < total` and the last page received at least one row,
  else null (research R3).
- Appending drops rows whose id is already loaded.
- The Logs section uses `EmailPage` with 5 rows; `hasMore = total > 5`.

## Offline parts (`AccountPart`)

| Part | Stored id | Content | Written when |
|---|---|---|---|
| Activity | `activity` | `LogPage`, every page loaded | each page received |
| LatestEmails | `latest_emails` | `EmailPage` (5) | Logs screen load |
| Emails | `emails` | `EmailPage`, every page loaded | each page received on Emails sent |
| Email | `email:{id}` | `EmailCopy` | an email is opened online |

Table `account_parts` (Room version 6, `AutoMigration(5, 6)`): `local_id` (= stored id, primary key),
`server_id` (= local id, unique), `sync_state` (default `synced`), `server_updated_at` (always null),
`synced_at`, `part` (kind), `content` (JSON). Read and written whole, as `contact_parts`. Content that
cannot be decoded counts as no copy. Erased with the rest of the copy (session end, 30 days); a write
for an owner that is no longer current is dropped.

## UI state

```text
LogsUiState(
  activity: ListState<LogPage>,            // Loading | Loaded(page, staleSince?) | Failed(error)
  emails: ListState<EmailPage>,            // the 5 latest, same states, independent
  loadingMore: Boolean, loadMoreError: AuthError?,
  refreshing: Boolean,
  openEmails: Map<String, EmailCopyState>, // id → Loading | Shown(body) | NeedsConnection | Failed(error)
) {
  staleSince        // the older of the two copies' dates when shown offline, else null
  moreNeedsConnection  // staleSince != null && activity.nextPage != null
  showBrowseAll     // emails loaded && total > 5
}

EmailsSentUiState(list: ListState<EmailPage>, loadingMore, loadMoreError, refreshing, openEmails)
```

Transitions:
- Open: show the copy at once (`Loaded(copy, staleSince = syncedAt)`), then ask the instance; on
  success replace with `staleSince = null`; on failure keep the copy (or `Failed` when there is none).
- End of list reached: if `nextPage` and online → `loadingMore`, then append or `loadMoreError`
  (list kept). Offline → `moreNeedsConnection`.
- Tap an email: closed → open (`Loading`, then `Shown` from the instance, or from the kept copy when
  the instance cannot be reached, or `NeedsConnection` when there is none). Open → closed. A second
  tap while `Loading` closes it and drops the late answer.
- Pull to refresh: page 1 again, replacing the loaded pages; open emails stay open.
