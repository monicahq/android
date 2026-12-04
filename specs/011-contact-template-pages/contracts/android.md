# Contract: what the app reads, launches and keeps

## Requests

| Request | When | Answer used |
|---------|------|-------------|
| `GET /vaults/{v}/contacts/{c}/pages` (unchanged address) | as in 009 | new keys of [monica-api.md](monica-api.md) §1, all optional |
| `GET <file.content>` image `Accept` | a template page holding pictures is shown | bytes, memory only |
| `GET <file.content>` `Accept: */*` | a file field is tapped | bytes written to `cacheDir/opened-files/` |

Every address is checked same-origin by `ApiClient` before the token is sent.

## Intents launched by the screen

| Field | Intent | Data |
|-------|--------|------|
| phone | `ACTION_DIAL` | `tel:<raw, encoded>` |
| email | `ACTION_SENDTO` | `mailto:<raw, encoded, @ kept>` |
| url | `ACTION_VIEW` | `https://…` (scheme added when missing; other schemes not launched) |
| address | `ACTION_VIEW` | `geo:0,0?q=<lines joined, encoded>` |
| file | `ACTION_VIEW` + `FLAG_GRANT_READ_URI_PERMISSION` | `content://com.monicahq.android.files/opened/<id>/<name>`, type = `mime_type` |

`ActivityNotFoundException` → view model message ("No app on this phone can open this").

## FileProvider

- Manifest: `androidx.core.content.FileProvider`, authority `${applicationId}.files`,
  `exported=false`, `grantUriPermissions=true`, meta-data `res/xml/file_paths.xml` exposing
  `<cache-path name="opened" path="opened-files/" />` only.

## Navigation

- Relation to a non-partial contact → `actions.onContact(recordId)` (existing
  `ContactDestination(vaultId, contactId)`).

## Offline copy

- `contact_parts` row `pages` stores the widened `ContactPages` JSON (no schema change).
- Pictures: memory only. Files: `cacheDir/opened-files/`, deleted by `RoomOfflineCopy.erase()`
  (every session end, 30 days) and entries older than a day on each download.
