# HTTP API

[Home](../README.md) · [Errors](api-errors.md) · [Browser origins](transport.md)

Use `http://localhost:8080` locally. Send JSON with `Content-Type: application/json` on POST. For an authenticated request include `Authorization: Bearer <token>`. The redirect path lives at the server root.

| Method | Path | Access | Success |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | Public | 200 with a token |
| POST | `/api/auth/authenticate` | Public | 200 with a token |
| POST | `/api/shorten` | Optional token | 200 with a key |
| GET | `/{shortKey}` | Public | 302 with a `Location` header |
| GET | `/api/my-urls` | Signed in | 200 with an array of links |
| GET | `/api/analytics/{shortKey}` | Owner | 200 with counts and timestamps |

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

Repeat the last command if the worker has yet to record the click. Each successful redirect lookup queues another click, including requests from automated clients.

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
- Omit `customAlias`, send `null` or use `""` for a generated seven-character key. Generated keys use digits and upper- and lowercase ASCII letters. Always preserve the returned spelling.
- A custom alias must match `[A-Za-z0-9_-]{1,10}`. Whitespace is invalid. The server lowercases aliases and returns 409 for a taken alias.
- Reserved names are `api`, `analytics`, `dashboard`, `login`, `register`, `assets`, `error`, `actuator`, `auth`, `shorten`, `my-urls` and `swagger-ui`, in any case.

## Follow a link

Append the key to the API origin. `GET /docs_24` returns an empty response with these headers on success.

```http
HTTP/1.1 302 Found
Location: https://example.org/docs
```

A missing key returns 404 with an empty body. In production an insecure request can first receive a [308 HTTPS redirect](transport.md).

## List my links

`GET /api/my-urls` returns all links owned by the caller, or `[]`. There is no pagination or guaranteed ordering. The user record and event collection are excluded.

```json
[
  {
    "id": 7,
    "shortKey": "docs_24",
    "destinationUrl": "https://example.org/docs",
    "createdAt": "2026-06-10T08:00:00Z",
    "clickCount": 2
  }
]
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
