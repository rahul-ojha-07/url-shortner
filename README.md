<div align="center">

# 🔗 URL Shortener

**Turn a long URL into a shareable link. See when people use it.**

![Java 25](https://img.shields.io/badge/Java-25-334155)
![Spring Boot 3.5.16](https://img.shields.io/badge/Spring_Boot-3.5.16-387C2B?logo=springboot&logoColor=white)
![Angular 17.3](https://img.shields.io/badge/Angular-17.3-B91C49?logo=angular&logoColor=white)
![MySQL 8](https://img.shields.io/badge/MySQL-8-17678C?logo=mysql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-B52825?logo=redis&logoColor=white)

[Quick start](#quick-start) · [API examples](docs/api.md) · [Code walkthrough](docs/architecture.md) · [Troubleshooting](#troubleshooting)

</div>

> `http://localhost:8080/guide` → `https://example.org/resources/getting-started?lang=en`

Create a link with an optional expiration time. Sign in first to keep it in your dashboard, where you can search, sort, edit, pause, delete and restore links. Only the owner can see the click count and the 20 most recent click times.

| | Guest | Signed in |
| --- | --- | --- |
| Generate a seven-character link | ✓ | ✓ |
| Choose a custom alias | API only | UI and API |
| Browse saved links | — | Dashboard |
| View analytics | — | Own links only |

Guest links stay anonymous after registration. Sign in **before** creating a link you want to track.

## Quick start

Install Docker with Compose v2. The containers include the Java and Node build tools.

### 1. Get the project

```sh
git clone https://github.com/rahul-ojha-07/url-shortner.git
cd url-shortner
```

On a fresh checkout, copy [.env.example](.env.example) to `.env` with `cp .env.example .env` or PowerShell's `Copy-Item .env.example .env`. Keep an existing `.env` if you have one. Replace **both** `DB_PASSWORD` and `DB_ROOT_PASSWORD` before starting MySQL. Keep `.env` private.

### 2. Start all four services

```sh
docker compose -f docker-compose.deploy.yml config --quiet
docker compose -f docker-compose.deploy.yml up -d --build
docker compose -f docker-compose.deploy.yml ps
```

Open [the web app](http://localhost) once the backend has finished starting. The browser calls [the API](docs/api.md) on `http://localhost:8080`. MySQL and Redis are internal to this stack.

### 3. Follow your first link

1. [Register](http://localhost/register), then paste `https://example.org/resources/getting-started?lang=en` into the home page.
2. Choose `Guide` if available, or leave the alias empty. Shorten the URL and copy the result.
3. Open the copied URL in a new tab. Check that the browser follows the redirect, including the query string.
4. Find the key in [Dashboard](http://localhost/dashboard). Enter just the key, such as `guide`, in [Analytics](http://localhost/analytics). Clicks are recorded in the background, so retry the lookup if the count is still zero.

<details>
<summary><strong>Try the API from a terminal instead</strong></summary>

In Bash, create a guest link and substitute the returned `shortKey` in the second command.

```bash
curl -i http://localhost:8080/api/shorten \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.org/"}'
curl -i http://localhost:8080/aB3xY90
```

In PowerShell, pass the result directly to curl.

```powershell
$link = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/shorten -ContentType application/json -Body '{"url":"https://example.org/"}'
curl.exe -i "http://localhost:8080/$($link.shortKey)"
```

Expect `302 Found` and `Location: https://example.org/`. Use a GET request for this check. [Try the authenticated workflow](docs/api.md#try-the-full-workflow) to see analytics.

</details>

### Stop the stack

```sh
docker compose -f docker-compose.deploy.yml down
```

The named MySQL volume retains accounts, links and recorded clicks. Redis data is temporary. By default a backend restart invalidates sessions. [Configure a persistent signing key](url-shortner-backend/README.md#sessions) to keep tokens valid until expiry.

## How a short link works

```mermaid
flowchart LR
    Browser -->|Load Angular| UI[Nginx · 80]
    Browser -->|Create or follow a link| API[Spring Boot · 8080]
    API -->|Cache and quotas| Redis[(Redis)]
    API -->|Save links and resolve misses| DB[(MySQL)]
    API -->|Queue click| Worker[Click workers]
    Worker -->|Count and timestamp| DB
    API -->|302 Location| Browser
    Browser -->|Follow redirect| Site[Destination]
```

MySQL owns the link records. Redis caches destinations for up to 24 hours, capped by the link’s expiration. If Redis is down, lookups fall back to MySQL and request quotas temporarily stop being enforced. Link updates return 503 until the cache can be safely invalidated.

## Developer guides

| I want to… | Start here |
| --- | --- |
| Run the API, configure quotas or test with Redis | [Backend guide](url-shortner-backend/README.md) |
| Run Angular, change the API address or test the UI | [Frontend guide](url-shortner-frontend/README.md) |
| Integrate a client | [All six endpoints](docs/api.md) · [Error responses](docs/api-errors.md) |
| Trace a request or change the data model | [Architecture and source map](docs/architecture.md) |
| Configure TLS, proxies and browser access | [Transport guide](docs/transport.md) |

For live development, start the backend guide first and run the frontend in a second terminal. The [root Compose file](docker-compose.deploy.yml) runs the whole app locally. The [backend Compose file](url-shortner-backend/docker-compose.yml) publishes only the database and cache for a host JVM.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Backend exits on first boot | Run `docker compose -f docker-compose.deploy.yml logs --tail=100 mysql backend`. Compose starts dependencies without waiting for MySQL readiness. Once MySQL is ready, run `docker compose -f docker-compose.deploy.yml up -d backend`. |
| MySQL rejects a changed password | MySQL initializes credentials only on an empty volume. Restore the matching credentials or rotate them in MySQL. Removing the volume erases saved data. |
| Port 80 is busy | Set `FRONTEND_PORT=8081` in `.env`, rerun the start commands and open `http://localhost:8081`. |
| Browser calls the wrong server | If you change `BACKEND_PORT`, also [update the frontend configuration](url-shortner-frontend/README.md#change-the-api-address). |
| Dashboard returns 401 | Log out and sign in again. The stored token may have expired or the signing key may have changed. |
| Analytics returns 404 | Use the returned key and the account that created it. Anonymous links have no owner. |

> [!IMPORTANT]
> The supplied stack uses local HTTP and development defaults. Before exposing it publicly, configure [production transport](docs/transport.md), private credentials, a shared signing key and a browser-accessible HTTPS API address.
