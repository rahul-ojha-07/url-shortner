# HTTP API

[Home](../README.md) · [Errors](api-errors.md) · [Browser origins](transport.md)

Use `http://localhost:8080` locally. Send JSON with `Content-Type: application/json` on POST. For an authenticated request include `Authorization: Bearer <token>`. The redirect path lives at the server root.

| Method | Path | Access | Success |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | 200 with a token |
| POST | `/api/auth/authenticate` | Public | 200 with a token |
| POST | `/api/shorten` | Optional token | 200 with a key |
| GET | `/{shortKey}` | Public | 302 with a `Location` header |
| GET | `/api/my-urls` | Signed in | 200 with a page of links |
| PATCH | `/api/my-urls/{shortKey}` | Owner | 204 with an empty body |
| GET | `/api/analytics/{shortKey}` | Owner | 200 with counts and timestamps |

## Generated reference

For local development, start MySQL and Redis as described in the [backend guide](../url-shortner-backend/README.md). From the backend directory run `./gradlew bootRun --args='--spring.profiles.active=docs'` (use `.\gradlew.bat` in PowerShell). Keep port 8080 free for that process.

Open [Swagger UI](http://localhost:8080/swagger-ui/index.html) or download [OpenAPI JSON](http://localhost:8080/v3/api-docs). Use **Authorize** with just the JWT for owner requests. Interactive requests change the running database. Use disposable data. The default stack disables documentation and the production profiles block it even when combined with `docs`.

## Try the full workflow

Run these commands together in Bash with curl and jq. Use a fresh local account and replace the sample password. For an existing account, start with the login command after setting `base`.

```bash
set -e
base=http://localhost:8080

# Registration already returns a usable token.
token=$(curl -fsS "$base/api/auth/register" -H 'Content-Type: application/json' \
  -d '{"username":"Ada","email":"ada@example.org","password":"local-demo-only"}' | jq -er .token)

# On a later visit, sign in with email and password.
token=$(curl -fsS "$base/api/auth/authenticate" -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.org","password":"local-demo-only"}' | jq -er .token)

auth="Authorization: Bearer $token"
key=$(curl -fsS "$base/api/shorten" -H "$auth" -H 'Content-Type: application/json' \
  -d '{"url":"https://example.org/docs"}' | jq -er .shortKey)

# Inspect the public redirect without following it or sending credentials.
curl -i "$base/$key"
curl -fsS "$base/api/my-urls" -H "$auth" | jq .
curl -fsS "$base/api/analytics/$key" -H "$auth" | jq .
```

Owner analytics includes `deviceCounts`, a list of `{device, total}` pairs across all recorded visits. Missing categories have zero visits. MOBILE, DESKTOP and TABLET are estimates from the User-Agent header. Unrecognized clients and historical visits count as UNKNOWN. The click pipeline discards the raw header after classification.

Repeat the last command if the worker has yet to record the click. Each redirect lookup records a visit, including automated clients. If Redis cannot confirm a queued click, the API writes it directly to MySQL. If neither write can be confirmed, the redirect returns 503. A timed-out write may still complete.

## Register and sign in

Registration requires nonblank `username`, `email` and `password`. The username is a display name. Email is unique and serves as the sign-in identifier. Authentication requires just `email` and `password`. Both endpoints return the same shape.

```json
{"token":"<signed JWT>"}
```

Invalid credentials return 401. Duplicate registration has no dedicated conflict handler and can produce a generic 500. There is no token refresh or server-side logout endpoint.

> [!WARNING]
> An expired or invalid JWT can leave a public request anonymous. A successful shortening response alone does not prove ownership. If ownership matters, sign in with a fresh token and check `/api/my-urls`.

## Create a link

```json
{"url":"https://example.org/docs","customAlias":"Docs_24"}
```

```json
{"shortKey":"docs_24"}
```

- `url` must parse as an absolute HTTP or HTTPS URI with a host. The server does not check destination availability.
- Both guests and account holders can set `expiresAt` to a future ISO 8601 timestamp such as `2035-06-10T09:00:00Z`. The UI converts local time to UTC. Omit it for a link with no expiration.
- Omit `customAlias`, send `null` or use `""` for a generated seven-character key. Generated keys use digits and upper- and lowercase ASCII letters. Always preserve the returned spelling.
- A custom alias must match `[A-Za-z0-9_-]{1,10}`. Whitespace is invalid. The server lowercases aliases and returns 409 for a taken alias.
- Reserved names are `api`, `analytics`, `dashboard`, `login`, `register`, `assets`, `error`, `actuator`, `auth`, `shorten`, `my-urls` and `swagger-ui`, in any case.

## Follow a link

Append the key to the API origin. `GET /docs_24` returns an empty response with these headers on success.

```http
HTTP/1.1 302 Found
Location: https://example.org/docs
```

A missing, paused or deleted key returns 404 with an empty body. An active link returns 410 at or after its expiration time. Neither response records a click. In production an insecure request can first receive a [308 HTTPS redirect](transport.md).

## Manage a link

Use the bearer header and key from the workflow above. Send one change per request.

```bash
curl -i -X PATCH "$base/api/my-urls/$key" -H "$auth" -H 'Content-Type: application/json' \
  -d '{"url":"https://example.org/revised"}'
```

| JSON body | Result |
| --- | --- |
| `{"url":"https://example.org/revised"}` | Change the destination while retaining the key and history. |
| `{"active":false}` or `{"active":true}` | Pause or resume. The original expiry still applies. |
| `{"deleted":true}` or `{"deleted":false}` | Delete or restore. The key remains reserved and the prior pause state is preserved. |

Only the owner can make changes. Other accounts receive 404. Restore a deleted link before editing it. If cache eviction fails, the API returns 503 and rolls back the change. Retry when Redis recovers.

## List my links

`GET /api/my-urls?page=0&size=10&sort=createdAt&direction=desc&search=docs` returns a page scoped to the caller, including deleted links. Clients that previously read an array should read `content`. An empty page has `content: []`.

The example uses the default zero-based page, size and ordering. Sizes range from 1 to 100. Sort by `createdAt`, `shortKey`, `clickCount` or `destinationUrl` in `asc` or `desc` order. The ID breaks ties. The optional search matches a literal substring of the key or destination, ignoring case.

```json
{
  "content": [{
    "id": 7,
    "shortKey": "docs_24",
    "destinationUrl": "https://example.org/docs",
    "createdAt": "2026-06-10T08:00:00Z",
    "clickCount": 2,
    "active": true,
    "deleted": false,
    "expiresAt": null
  }],
  "totalPages": 1,
  "totalElements": 1
}
```

## Read analytics

`GET /api/analytics/docs_24` returns the total recorded clicks and up to 20 timestamps, newest first. These are events, not unique visitors. A new link starts at zero with `recentClicks: []`.

```json
{
  "shortKey": "docs_24",
  "destinationUrl": "https://example.org/docs",
  "createdAt": "2026-06-10T08:00:00Z",
  "clickCount": 2,
  "recentClicks": ["2026-06-10T09:15:00Z", "2026-06-10T08:12:00Z"]
}
```

Missing authentication returns 401. For signed-in callers, unknown keys, guest links and links owned by someone else all return 404. See [error handling](api-errors.md) for field validation and [quotas](../url-shortner-backend/README.md#request-quotas) for 429 responses.
