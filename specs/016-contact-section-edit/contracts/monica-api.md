# Contract: Monica API (Story 0 and the calls the app makes)

Made in `../monica` on its own dated branch and pull request, following Monica's rules, before the
app's stories that need it. Files: `app/Http/Resources/ContactPagesResource.php`, the MCP tool reading
contact pages (it mirrors the endpoint), `resources/docs/api/06-contacts.php`, feature tests under
`tests/Feature/Api/`.

## 1. `GET /api/v1/vaults/{vault}/contacts/{contact}/pages` – new attributes per field

Added beside the existing ones (nothing existing changes, FR-M-008/009). Null for a divider, heading,
help, and for a field with `is_hidden: true`.

```jsonc
{
  "id": "118",
  "type": "phone",
  "is_required": false,
  "input": { "value": "+1 555 0100", "label_id": 31, "label_wording": null,
             "year_is_unknown": false, "month_is_unknown": false },
  // NEW
  "offer": {
    "items": [                       // select, radio, multiselect: its list; email/phone/address: its labels
      { "id": 31, "label": "Mobile", "is_active": true,  "takes_wording": false },
      { "id": 32, "label": "Work",   "is_active": true,  "takes_wording": false },
      { "id": 33, "label": "Other",  "is_active": true,  "takes_wording": true  }
    ],
    "takes_new_choices": false,      // true for a multiselect with a list
    "min": null, "max": null,        // number: bounds the save enforces
    "accepted_mime_types": [],       // file, image: options.accepted_mime_types; image adds image/*
    "max_file_size": null,           // file, image: bytes (monica.max_file_size_in_kilobytes × 1024)
    "uploads_available": null,       // file, image: false when the account's file upload is off
    "relation": null,                // relation: { "target": "contact" } or
                                     //           { "target": "entity", "entity_type": { "id": "…", "name": "Organization" } }
                                     //           ("entity_type": null when any kind is accepted)
    "rows_min": null, "rows_max": null,  // repeater
    "takes_reminder": false,         // date, recurring date at the top of a section
    "year_may_be_unknown": false     // recurring date
  },
  "reminder_input": null             // NEW: date/recurring date with an active reminder:
                                     // { "cadence": "yearly", "interval": 1, "time": "09:00",
                                     //   "timezone": "Europe/Paris", "name": null }
}
```

Rules:

- `items`: active items of the field's list in list order; an inactive item only when this contact
  holds it, with `is_active: false`. For email/phone/address, only when the field has a label list.
- An item's `id` is what `fields` (select, radio, multiselect) or `labels` take.
- Inside a repeater's rows, child fields carry `offer` too; `takes_reminder` is false there.
- `reminder_input.name` is null when the reminder uses the default name.

Tests (Monica feature tests): one per type's offer; inactive held item; label list with an open item;
number bounds; file field with accepted types and uploads off; relation to contact, to an entity type,
to any entity; repeater bounds and child offer; reminder input present/absent; hidden sensitive field
carries neither; MCP answer equals the endpoint's. Docs: one entry per new attribute in
`$contactPagesAttributes`, and a sentence in the endpoint's body.

## 2. `PUT /api/v1/vaults/{vault}/contacts/{contact}/sections/{section}` – existing, used as is

JSON body, only changed fields (see [../data-model.md](../data-model.md) `SectionChanges`):

```json
{
  "fields": { "118": "+1 555 0199", "121": "1990-04-19", "130": [12, 31], "140": null,
              "150": [{ "id": 7, "values": { "151": "Flu" } }, { "values": { "151": "COVID-19" } }] },
  "labels": { "118": 32 },
  "label_wordings": { "118": null },
  "year_is_unknown": { "121": true },
  "new_choices": { "130": ["Finer Things Club"] },
  "reminders": { "121": { "cadence": "yearly", "interval": 1, "time": "08:30" } }
}
```

With a file: `POST` the same path as `multipart/form-data` with `_method=PUT`, keys flattened
(`fields[118]`, `fields[150][0][id]`, `fields[150][0][values][151]`, `labels[118]`,
`reminders[121][cadence]`, booleans `1`/`0`, null as empty string), the file as part `fields[160]`,
and `fields[161]` as an empty string to remove a file.

| Answer | App |
|---|---|
| 200 contact object | keep the header, report edited, close |
| 422 `errors` keyed `fields`, `fields.{id}`, `fields.{id}.{part}`, `fields.{id}.{n}.values.{child}`, `labels.{id}`, `label_wordings.{id}`, `new_choices.{id}.{n}`, `reminders.{id}.*` | errors on fields (research R6) |
| 404 | "This section no longer exists" |
| offline / 5xx / 429 | connection message, draft kept |

## 3. Reads used by pickers – existing

- `GET /api/v1/countries` – the country list of an address (not kept).
- `GET /api/v1/vaults/{vault}/search?query=…&group=people` or `group=entity-type-{id}` – the record of
  a relation (not kept). With `relation.entity_type: null`, the search runs without `group` and keeps
  the `entity-type-*` groups.
