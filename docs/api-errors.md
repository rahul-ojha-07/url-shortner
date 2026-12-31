# API errors

Clients should branch on the HTTP status and use the message for display. The JSON response includes a numeric `status`, a user-facing `message` and a `fields` object keyed by request field. When there are no field errors, `fields` is empty.

For example, posting an invalid destination to `/api/shorten` returns HTTP 400.

```json
{
  "status": 400,
  "message": "Check the highlighted fields.",
  "fields": {
    "url": "Enter an absolute HTTP or HTTPS URL with a host."
  }
}
```

| HTTP status | How to respond |
| --- | --- |
| 400 | Correct the indicated fields or check JSON syntax and types. |
| 401 | Sign in again or check the credentials submitted to the login endpoint. |
| 403 | Check whether the account has permission for the action. |
| 404 | Check the key. Analytics return the same error for missing links, anonymous links and links owned by another account. |
| 409 | Choose a different custom alias. |
| 429 | Wait the number of seconds in the `Retry-After` response header. |
| 500 | Try again later. The response omits exception messages and stack traces. |

Public redirects keep their existing behavior. A successful lookup returns HTTP 302 with the destination in `Location`. A missing key returns HTTP 404 with an empty body.
