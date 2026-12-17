# Data model: Photos readable offline

## `photos` (offline copy)

| Column | Notes |
| --- | --- |
| `local_id` | Primary key: the photo's address on the instance (also `server_id`) |
| `sync_state`, `server_updated_at` | As every table; the endpoint gives no version, so always null |
| `synced_at` | When the instance served the photo (milliseconds, phone clock) |
| `content` | The bytes as served (WebP, 96 pixels square) |

Only the 200 latest by `synced_at` are kept. Erased with the database. Rows of the other tables now keep
their `avatarUrl`.
