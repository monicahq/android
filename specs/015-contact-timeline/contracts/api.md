# Contract: Instance API used by the timeline screen

All under `/api/v1`, bearer token, `Accept: application/json`, read only. Statuses map through
`ApiResult` as everywhere: 404 → `NotFound`, network → `Failed`, 401 → renewal once. No new endpoint,
no change to `ApiClient`.

| Call | Request | Success | App result / effect |
|---|---|---|---|
| List life events | `GET /vaults/{v}/life-events?contact={c}&page={n}&per_page=25` plus `&slice={s}` and `&life_event_type={t}` when chosen | 200 `{data:[life_event], meta:{page, per_page, total}}` | rows mapped to `LifeEventShown` and appended after the rows loaded (duplicates dropped); `nextPage = n+1` unless the list is complete or the page empty. Unfiltered: `WholeTimeline` replaced in the copy. 404 → contact parts removed, `ContactNotFound` |
| Count by slice | `GET /vaults/{v}/life-event-slices?contact={c}` plus `&life_event_type={t}` | 200 `{data:[{slice, count, total}], meta:{total, today}}` | `slices` (`slice`, `count`), `today`. Asked with page 1 and on refresh, in parallel with it. Unfiltered: kept with the rows |
| List categories | `GET /life-event-categories?page={n}&per_page=100` | 200 page `{id, attributes:{name, position}}` | every page read; for headings |
| List types | `GET /life-event-types?page={n}&per_page=100` | 200 page `{id, attributes:{life_event_category_id, name, position}}` | every page read; `eventTypeGroups`. Not kept offline. A failure leaves the Event type chip inactive |

The page 1 answer and the slices answer make one `WholeTimeline`; if either fails the whole load fails
(the copy, if any, stays shown with its date).

`slice` takes only values the slices answer listed; a 422 (a year no longer listed) reloads the slices
and falls back to All.

## Repository (`ContactTimelineRepository`, new)

```kotlin
suspend fun cached(vaultId: String, contactId: String): Cached<WholeTimeline>?
suspend fun firstPage(vaultId: String, contactId: String, filter: TimelineFilter): ApiResult<WholeTimeline>
suspend fun nextPage(vaultId: String, contactId: String, filter: TimelineFilter, loaded: WholeTimeline): ApiResult<WholeTimeline>
suspend fun eventTypes(): ApiResult<List<EventTypeGroup>>
```

Kept in the copy only when `filter` is not set, under the owner taken before the call (as
`PeopleRepository`).
