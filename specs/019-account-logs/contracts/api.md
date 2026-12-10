# Contract: Monica API used by Account Logs

No change to Monica. Source: `resources/docs/api/08-logs.php`, `09-emails-sent.php`,
`app/Http/Resources/LogResource.php`, `EmailSentResource.php`. All calls carry the session's bearer
token through `ApiClient`; 60 requests a minute per user, shared with the web.

## GET /api/v1/logs?page={n}&per_page=25

```json
{
  "data": [
    {
      "type": "log",
      "id": "12",
      "attributes": {
        "author": "Michael Scott",
        "action": "api_key_created",
        "parameters": {"name": "Dundie awards bot"},
        "description": "Created the API key called Dundie awards bot",
        "source": "web",
        "integration_call": null,
        "ip_address": "192.168.1.24",
        "created_at": 1756339200
      }
    }
  ],
  "meta": {"page": 1, "per_page": 25, "total": 2}
}
```

Read: `id`, `author`, `action`, `description`, `ip_address`, `created_at`. Ignored: `parameters`,
`source`, `integration_call`, `links`. Order: newest first (`id` desc).

## GET /api/v1/emails-sent?page={n}&per_page={5|25}

```json
{
  "data": [
    {
      "type": "email_sent",
      "id": "42",
      "attributes": {
        "email_type": "new_login",
        "subject": "A sign-in from a new place",
        "email_address": "michael.scott@dundermifflin.com",
        "delivery_status": "delivered",
        "sent_at": 1756339200,
        "delivered_at": 1756339260,
        "bounced_at": null,
        "complained_at": null,
        "created_at": 1756339200
      }
    }
  ],
  "meta": {"page": 1, "per_page": 25, "total": 2}
}
```

Read: `id`, `subject`, `email_address`, `delivery_status` (`delivered`, `sent`, `bounced`,
`complained`), `sent_at`. No `body` in a list. Order: `sent_at` desc, then `id` desc. An account
without email answers an empty `data`.

## GET /api/v1/emails-sent/{id}

Same object with `attributes.body`: HTML cleaned by the instance, links and web addresses removed;
null for an email recorded before copies were kept.

## Answers and how the app treats them

| Answer | App |
|---|---|
| 200 | parsed; a row missing a required field is dropped |
| 401 / renewal refused | session ends, as everywhere (`ApiResult.SessionEnded`) |
| 404 on `/emails-sent/{id}` | the opened email shows the load error (emails are never deleted, so this only happens after an instance switch, which erases the copy anyway) |
| 429, 5xx, no network | `ApiResult.Failed`: the kept copy stays shown, or the error with Retry |
