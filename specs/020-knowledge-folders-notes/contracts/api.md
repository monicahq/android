# Contract: Monica API used by Knowledge

Read only. No Monica change. Every call carries the session's bearer token through `ApiClient`; a 401
ends the session as on every screen; 404, 429 and 5xx come back as `ApiResult` failures.

## `GET /api/v1/vaults/{vault}/knowledge/folders`

Every folder, whole, in the vault's order (`resources/docs/api/33-knowledge-folders.php`).

```json
{
  "data": [
    {
      "type": "knowledge_folder",
      "id": "9b1c…",
      "attributes": {
        "name": "Office",
        "position": 1,
        "note_count": 1,
        "list_count": 1,
        "notes": [{ "id": "a1…", "title": "Dundies speech" }],
        "lists": [{ "id": "c3…", "title": "Paper clients" }]
      },
      "links": { "self": "…", "web": "…" }
    }
  ]
}
```

Read: `id`, `attributes.name`, `attributes.position`, `attributes.notes[]`, `attributes.lists[]`.
Unknown keys ignored. A folder without `id` or `name` is dropped.

## `GET /api/v1/vaults/{vault}/knowledge/notes`

Every note, whole, by title, without its text (`resources/docs/api/34-knowledge-notes.php`).

Read per `data[]`: `id`, `attributes.title`, `attributes.folder.id`, `attributes.created_at`
(seconds), `attributes.updated_at` (seconds or null).

## `GET /api/v1/vaults/{vault}/knowledge/notes/{note}`

One note. Read: `data.id`, `data.attributes.title`, `data.attributes.folder.name`,
`created_at`, `updated_at`, `body` (Markdown or null). `headings` is ignored.

## Calls per screen

| Moment | Calls |
|---|---|
| Knowledge opened or refreshed | folders + notes, in parallel; both must answer |
| Note opened or refreshed | the note |
| 404 on folders or notes | the vault is gone: handled as on People (vault removed from the copy) |
| 404 on a note | the note's part removed, `NotFound` shown |
