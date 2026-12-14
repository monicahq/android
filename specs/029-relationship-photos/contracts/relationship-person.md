# Contract: people of a relationship (Monica API)

Applies to `GET /api/v1/vaults/{vault}/contacts/{contact}/relationships`, `GET .../{relationship}`,
`POST` and `PUT` of the same resource. Additive change to `attributes.contact_a` and
`attributes.contact_b`:

```json
{
  "id": "uuid",
  "slug": "lorraine-xxxx",
  "name": "Lorraine Martin",
  "is_partial": false,
  "role": "partner",
  "avatar_colour": "#22c55e",
  "avatar": { "id": "uuid-of-file", "url": "https://instance/vaults/.../files/..." }
}
```

- `avatar_colour`: string, always present, the colour initials are drawn on.
- `avatar`: object with `id` and `url`, or `null` when the person has no photo.
- Existing fields keep their name, type and meaning.
- The photo bytes are read at `GET /api/v1/vaults/{vault}/contacts/{contact}/avatar`, already used by
  the app for contact photos; no new endpoint.

Tests (Monica): list and show with and without photo; create and update carry the same fields; a
partial person has no photo; query count does not grow with the number of relationships.
Docs: `resources/docs/api/23-relationships.php` field table and example.
