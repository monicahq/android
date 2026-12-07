# Contract: Instance API used by the edit screen

All under `/api/v1`, bearer token, `Accept: application/json`. Statuses map through `ApiResult` as
everywhere: 404 → `NotFound`, 422 → `Invalid(message, fields)`, network → `Failed`, 401 → renewal once.

| Call | Request | Success | App result / effect |
|---|---|---|---|
| Read contact | `GET /vaults/{v}/contacts/{c}` | 200 contact | `ContactHeader` with `name`, `structureVersionId`, `otherNameWays`; replaces the copy |
| Change a name | `PUT /vaults/{v}/contacts/{c}/name` `{"last_name":"Bingg","nickname":null}` (changed keys only) | 200 contact | header replaced in copy; `ContactChanges.changed(v)` |
| Delete | `DELETE /vaults/{v}/contacts/{c}` | 204 | parts removed from copy; `changed(v)`; 404 treated as already deleted; 422 = Me |
| Put a picture | `POST /vaults/{v}/contacts/{c}/avatar`, multipart field `avatar` (jpeg/png/webp ≤ 5 MB) | 200 contact | header replaced; `AvatarRepository.forget`; 422 = quota or type (instance's words); 404 + contact still readable = uploads off |
| Remove a picture | `DELETE /vaults/{v}/contacts/{c}/avatar` | 200 contact | header replaced; `forget` |
| Make partial | `PUT /vaults/{v}/contacts/{c}/partial` `{"partial":true}` | 200 contact | header replaced; `changed(v)`; 422 message under `partial` |
| List templates | `GET /templates?page=n&per_page=25` | 200 page | keep `applies_to=contact`, `is_active`, `published_version_number!=null`, by `position` |
| List versions | `GET /templates/{t}/versions?page=n` | 200 page | keep `status=published`; `id`, `version_number`, `published_at` |
| Preview | `GET /vaults/{v}/contacts/{c}/template-preview?template={t}[&structure_version_id={id}]` | 200 preview | `TemplatePreview`; 422 message under `template` |
| Change template | `PUT /vaults/{v}/contacts/{c}/template` `{"template":t,"structure_version_id":id}` | 200 contact | header replaced; contact screen reloads its pages |

## `ApiClient` additions

```kotlin
internal suspend fun delete(path: String): ApiResult<Unit>                 // 2xx → Success(Unit), body ignored
internal suspend fun <T> deleteFor(path: String, parse: (String) -> T): ApiResult<T>  // DELETE answering a body (avatar)
internal suspend fun <T> postFile(path: String, field: String, bytes: ByteArray, mediaType: String,
                                  fileName: String, parse: (String) -> T): ApiResult<T>  // multipart/form-data
```

Both retried once after a renewal like `post` and `put`.
