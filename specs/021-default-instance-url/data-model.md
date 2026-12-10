# Data Model: Default instance address my.monicahq.com

## Instance (unchanged entity, new default)

| Field | Rule |
|-------|------|
| url | Saved on the device under DataStore key `instance_url`. Absent means the default. |
| default (release) | `https://my.monicahq.com` |
| default (debug) | `https://monica.test` |

No migration: an existing `instance_url` value is kept as is. No new field, no state transition.
