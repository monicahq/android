# Data Model: Knowledge folders and notes

All types live in `app/src/main/java/com/monicahq/android/knowledge/`. Pure types and functions are
in `Knowledge.kt` and `NoteBlocks.kt` and are unit tested without Android.

## From the instance

### KnowledgeFolder (from `GET /knowledge/folders`)

| Field | Type | Rule |
|---|---|---|
| `id` | String | required; a folder without one is dropped |
| `name` | String | required; blank → dropped |
| `position` | Int | the answer's order is kept; `position` is only kept for the copy |
| `notes` | List<DocumentRef> | `{id, title}`; a ref without id is dropped |
| `lists` | List<DocumentRef> | `{id, title}` |

`note_count` and `list_count` are read but the counts shown come from `notes` and `lists`, so what is
counted is what is shown.

### NoteSummary (from `GET /knowledge/notes`)

| Field | Type | Rule |
|---|---|---|
| `id` | String | required |
| `title` | String | as given (the instance gives its default title for an untitled note) |
| `folderId` | String | `folder.id` |
| `createdAt` | Long | seconds → milliseconds |
| `updatedAt` | Long? | seconds → milliseconds; null when never edited |

### KnowledgeNote (from `GET /knowledge/notes/{note}`)

`id`, `title`, `folderName`, `editedAt` (`updated_at ?: created_at`, ms), `body: String?` (Markdown,
exactly as written). `headings` is not read: headings come from the body (research R3).

## Joined for the screen

```text
KnowledgeContents
  folders: List<FolderContents>            # the instance's order

FolderContents
  id, name
  documents: List<Document>                # research R4 order

Document
  Note(id, title, editedAt: Long?)         # editedAt null: the note list did not name it
  ListDoc(id, title)                       # shown, not openable

counts (computed): folderCount, noteCount, listCount, per folder documents.size
```

`joinContents(folders, notes, collator): KnowledgeContents` builds it: each folder's notes take their
date from the note of the same id; notes in no folder of the answer are dropped.

## Note blocks (research R3)

```text
NoteBlock
  Heading(level: Int 1..6, text: NoteText)
  Paragraph(text: NoteText, quoteDepth: Int = 0)
  ListItem(depth: Int, marker: Marker, text: NoteText, quoteDepth: Int = 0)
  Code(text: String)                        # fenced, indented, or raw HTML block
  Rule
  TableRow(cells: List<NoteText>, isHeader: Boolean)

Marker: Bullet | Number(n: Int) | Task(done: Boolean)

NoteText(text: String, spans: List<Span>)
Span(start: Int, end: Int, style: Style)    # 0 <= start < end <= text.length
Style: Bold | Italic | Code | Strikethrough | Link(url: String)   # url is http(s) only
```

## UI state

```text
KnowledgeUiState
  vault: Vault?             # top bar and switcher, from the vault copy then the instance
  vaults: List<Vault>
  switcherOpen: Boolean
  contents: ContentsState
  refreshing: Boolean
  refreshError: AuthError?  # said once, then cleared

ContentsState
  Loading
  Loaded(contents: KnowledgeContents, staleSince: Long?)   # staleSince set: offline notice
  Failed(error: AuthError)                                 # no copy: error + Try again
  (empty states are Loaded with no folder, or a folder with no document)

NoteUiState
  title: String             # the row's title at once, then the note's
  note: NoteState
  refreshing: Boolean
  refreshError: AuthError?

NoteState
  Loading
  Loaded(note: KnowledgeNote, blocks: List<NoteBlock>, staleSince: Long?)
  Failed(error: AuthError)  # offline and never read: connection error + Try again
  NotFound                  # 404: "This note no longer exists." + Go back
```

Transitions (both screens): `Loading` → copy found: `Loaded(copy, staleSince = syncedAt)` → instance
answers: `Loaded(answer, null)`; instance unreachable: stays `Loaded(copy, syncedAt)`; instance
refuses with a copy shown: `refreshError`; no copy and failure: `Failed`; note 404: `NotFound`. A
refresh never goes back to `Loading`.

## Offline copy: `knowledge_parts` (Room version 7)

| Column | Type | Note |
|---|---|---|
| `local_id` | TEXT PK | `{vaultId}:contents` or `{vaultId}:note:{noteId}` |
| `server_id` | TEXT? unique | null (a part has no id on the instance) |
| `sync_state` | TEXT, default `synced` | always `synced` |
| `server_updated_at` | INTEGER? | null |
| `synced_at` | INTEGER | when the instance answered |
| `vault_id` | TEXT, indexed | |
| `note_id` | TEXT? | null for the contents |
| `content` | TEXT | `KnowledgeContents` or `KnowledgeNote` as JSON |

`AutoMigration(6, 7)`, schema exported to `app/schemas/.../7.json`.

### KnowledgeCopy (in `OfflineCopy`)

```text
contents(vaultId): Cached<String>?
replaceContents(owner, vaultId, content, noteIds, syncedAt)   # also deletes note parts not in noteIds
note(vaultId, noteId): Cached<String>?
replaceNote(owner, vaultId, noteId, content, now)
removeNote(owner, vaultId, noteId)
```

As implemented, the copy holds JSON text, like the other tables; `KnowledgeRepository` encodes and
decodes it, and after a 404 rewrites the contents without the note, keeping their `syncedAt`.
`FolderContents` keeps no `position`: the answer's order is the order kept.

Every write is dropped unless `owner` is still the copy's owner. Unreadable JSON reads as no copy.
`VaultCopy.replaceAll` and `VaultCopy.remove` delete the parts of vaults that are gone, as for the
other tables. Erasure: unchanged, the whole database.
