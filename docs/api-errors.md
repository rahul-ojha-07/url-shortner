# API errors

[HTTP API](api.md) · [Quotas](../url-shortner-backend/README.md#request-quotas) · [Frontend error handling](../url-shortner-frontend/src/app/services/api-error.ts)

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
| 405 | Check the HTTP method for the route. |
| 409 | Choose a different custom alias. |
| 410 | The link has expired. Ask its owner for a new one. |
| 415 | Send JSON with `Content-Type: application/json`. |
| 429 | Wait the number of seconds in the `Retry-After` response header. |
| 500 | Try again later. The response omits exception messages and stack traces. |
| 503 | The link update was rolled back. Retry when the cache is available. |

Public redirects keep their existing behavior. A successful lookup returns HTTP 302 with the destination in `Location`. A missing key returns HTTP 404 with an empty body.

The API exposes `Retry-After` to browser clients through CORS. On 429, read the header before retrying. For example, `Retry-After: 12` means wait 12 seconds. A browser network error with no readable response can indicate a blocked origin or an unreachable backend. Check the [transport settings](transport.md) and the served `/assets/config.json`.
