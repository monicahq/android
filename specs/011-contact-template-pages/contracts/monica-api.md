# Contract: Monica API, MCP and documentation changes

Made in the Monica repository (`../monica`), on its own dated branch and pull request, following its
`.claude/CLAUDE.md`, `.claude/rules/` (`mcp.md`, `testing.md`, `code-style.md`) and its
`definition-of-done`, `api-writer` and `api-docs-writer` skills. Lands before the app stories that
use it.

## 1. `GET /api/v1/vaults/{vault}/contacts/{contact}/pages` (changed)

Every existing key keeps its meaning. Added on **each field object** (top level and inside
`rows[].fields`):

```jsonc
{
  "id": "41",
  "key": "interests",
  "label": "Interests",
  "type": "multiselect",
  "is_required": false,
  "is_sensitive": false,
  "is_hidden": false,
  "value": "Jokes, Foosball",               // unchanged
  "input": { "value": [3, 7], "label_id": null, "label_wording": null,
             "year_is_unknown": false, "month_is_unknown": false },  // unchanged
  "file": null,
  "rows": null,

  // new
  "stores_value": true,                     // false for divider, heading, help
  "help_text": null,                        // the field's help; the text of a help field
  "choices": ["Jokes", "Foosball"],         // multiselect only, list order; else null
  "address_lines": null,                    // address only: ["15 Yemen Road", "Apartment 20", "New York, NY 10014", "United States"]
  "reminder": null,                         // date / recurring_date with an active reminder: the web's mark sentence
  "record": null                            // relation only, see below
}
```

`record` for a relation:

```jsonc
// to a contact
{ "type": "contact", "id": "<uuid>", "name": "Monica Geller", "initials": "MG",
  "avatar_colour": "#…", "is_partial": false, "entity_type": null }
// to another record
{ "type": "entity", "id": "<uuid>", "name": "Ad agency", "initials": null,
  "avatar_colour": null, "is_partial": null, "entity_type": "Organization" }
```

`file` for file, image and avatar fields:

```jsonc
{ "id": "<uuid>", "name": "apartment-20-lease.pdf",
  "url": "https://…/vaults/…/files/…",                  // unchanged (web)
  "mime_type": "application/pdf",                         // new
  "size": 245760,                                         // new, bytes
  "content": "https://…/api/v1/vaults/{v}/contacts/{c}/files/{f}/content" }  // new
```

Layout fields (divider, heading, help) now appear in `fields` (and rows' `fields`) at their
position, with `stores_value: false`, their `label` and `help_text`, and `value`, `input`, `file`,
`rows`, `choices`, `address_lines`, `reminder`, `record` all null.

A field with `is_hidden: true` has every new key null (except `stores_value` and `help_text`).

**Feature tests** (`tests/Feature/Controllers/Api/ContactPagesControllerTest.php`): one test per
addition (multiselect order, address lines, reminder present and absent or inactive, relation to a
contact, to a partial contact, to an entity, file keys and content address, layout fields in place
at top level and in a row), sensitive field without scope carries nothing new, `$jsonStructure`
updated.

## 2. `GET /api/v1/vaults/{vault}/contacts/{contact}/files/{file}/content` (new)

- Route name `contacts.files.content.show` (prefix `api.v1.`), `Route::match(['GET', 'QUERY'], …)`
  like its neighbours, uuid parameters, in the `auth:sanctum` group, behind `flag:file-upload` as
  the group file route is.
- Controller `App\Http\Controllers\Api\ContactFileContentController::show(Request, string $vault,
  string $contact, string $file): StreamedResponse`.
- `200`: the bytes, `Content-Type` = `mime_type`, `Content-Disposition` from
  `File::contentDisposition()` with the original name, `Cache-Control: private, max-age=31536000,
  immutable`, `X-Content-Type-Options: nosniff` (as `GroupFileContentController`).
- `404`: vault not in the account, contact not in the vault, file not held by an attached field
  value of that contact, file missing on its disk, or a sensitive field's file asked by a key without
  the sensitive fields scope.
- `401` without a token (Sanctum).

**Feature tests** (`ContactFileContentControllerTest.php`): success with headers; another account;
another vault; another contact's file; a group file's uuid; a detached value; sensitive with and
without the scope; missing on disk.

## 3. MCP

- `App\Mcp\Tools\GetContactPages`: `#[Description]` names the new keys (`stores_value`,
  `help_text`, `choices`, `address_lines`, `reminder`, `record`, file `mime_type`, `size`,
  `content`) and says layout fields are listed with `stores_value: false`. No code change: it
  mirrors the endpoint. No test file (`.claude/rules/mcp.md`).
- No tool for the content route (bytes, not JSON; the group content route has none either).
  `McpCatalogueTest` keeps passing.

## 4. Documentation

- `resources/docs/api/06-contacts.php`: every new attribute in `$contactPagesAttributes`, with the
  `fields` line rewritten (layout fields listed, not left out), the example answer updated, and a new
  endpoint entry "Read the content of a contact's file" (address, scopes, answers, errors, example
  request), modelled on `group-files-content-show`.
- Monica's own changelog / features list as its definition of done asks.
