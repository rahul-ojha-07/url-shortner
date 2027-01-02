<div align="center">

# 🔗 URL Shortener

**Turn a long URL into a shareable link. See when people use it.**

[![Tests on main](https://github.com/rahul-ojha-07/url-shortner/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/rahul-ojha-07/url-shortner/actions/workflows/tests.yml)
[![Backend line coverage at f6ca12e](https://img.shields.io/badge/JaCoCo_at_f6ca12e-90.1%25-387C2B)](docs/coverage.md)

![Java 25](https://img.shields.io/badge/Java-25-334155)
![Spring Boot 3.5.16](https://img.shields.io/badge/Spring_Boot-3.5.16-387C2B?logo=springboot&logoColor=white)
![Angular 17.3](https://img.shields.io/badge/Angular-17.3-B91C49?logo=angular&logoColor=white)
![MySQL 8](https://img.shields.io/badge/MySQL-8-17678C?logo=mysql&logoColor=white)
![Redis 7](https://img.shields.io/badge/Redis-7-B52825?logo=redis&logoColor=white)

[Quick start](#quick-start) \u00b7 [Roadmap](#roadmap) · [API examples](docs/api.md) · [Code walkthrough](docs/architecture.md) · [Troubleshooting](#troubleshooting)

</div>

> `http://localhost:8080/guide` → `https://example.org/resources/getting-started?lang=en`

Paste a long address on the [local home page](http://localhost), choose **Shorten URL** and share the result. Anyone can follow it. To track clicks or change the destination later, sign in before shortening.

[Run the local demo](#quick-start) \u00b7 [See the workflow](#a-link-in-three-steps) \u00b7 [Public demo deployment is planned in #88](https://github.com/rahul-ojha-07/url-shortner/issues/88)

## Who can do what?

| Task | Guest | Signed-in owner |
| --- | --- | --- |
| Follow an active link | Yes | Yes |
| Generate a seven-character key or set an expiry | Yes | Yes |
| Choose a custom alias | API only | UI and API |
| Search, sort and page through saved links | No | Own links |
| Edit the destination, pause, resume, delete or restore | No | Own links |
| See total clicks and the 20 most recent click times | No | Own links |

Guest links stay anonymous after registration. Sign in **before** creating a link you want to track.

## A link in three steps

| 1. Shorten and copy | 2. Manage the link | 3. Choose Analyze |
| --- | --- | --- |
| ![Creation form showing a new field3771 link for a field notes guide](docs/images/create.png) | ![Owner dashboard showing the active field3771 link and three clicks](docs/images/dashboard.png) | ![Analytics for field3771 with three recent click timestamps](docs/images/analytics.png) |

## Local load testing

With the Docker backend image built, run `docker compose -f stress/compose.yaml up -d` and open [the dashboard](http://127.0.0.1:9091). The [load testing guide](stress/README.md) covers presets, isolation, report interpretation and cleanup.

## Quick start

Install Git and Docker with Compose v2. Leave ports 80 and 8080 free. The containers include the Java and Node build tools.

### 1. Get the project

```sh
git clone https://github.com/rahul-ojha-07/url-shortner.git
cd url-shortner
```

On a fresh checkout, copy [.env.example](.env.example) to `.env` with `cp .env.example .env` or PowerShell's `Copy-Item .env.example .env`. Keep an existing `.env` if you have one. Replace **both** `DB_PASSWORD` and `DB_ROOT_PASSWORD` before starting MySQL. Keep `.env` private.

### 2. Start all four services

```sh
docker compose -f docker-compose.deploy.yml up -d --build
```

Check readiness with `docker compose -f docker-compose.deploy.yml logs -f backend`. Once you see `Started UrlShortnerApplication`, press Ctrl+C to leave the log viewer. Open [the web app](http://localhost) once the backend has finished starting. The browser calls [the API](docs/api.md) on `http://localhost:8080`. MySQL and Redis are internal to this stack. For a different host or port, see [runtime configuration](url-shortner-frontend/README.md#change-the-api-address) and set `API_URL` and `CORS_ALLOWED_ORIGINS` in `.env`.

### 3. Follow your first link

1. [Register](http://localhost/register), then paste `https://example.org/resources/getting-started?lang=en` into the home page.
2. Choose `Guide` if available, or leave the alias empty. Shorten the URL and copy the result.
3. Open the copied URL in a new tab. Check that the browser follows the redirect, including the query string.
4. Find the key in [Dashboard](http://localhost/dashboard). Choose **Analyze** beside it or enter the key in [Analytics](http://localhost/analytics). Clicks are recorded in the background, so retry the lookup if the count is still zero.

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

The named MySQL volume retains accounts, links and recorded clicks. A separate Redis volume retains pending clicks, cached destinations and quota data. By default a backend restart invalidates sessions. [Configure a persistent signing key](url-shortner-backend/README.md#sessions) to keep tokens valid until expiry.

## How a short link works

```mermaid
flowchart LR
    Browser -->|Load Angular| UI[Nginx · 80]
    Browser -->|Create or follow a link| API[Spring Boot · 8080]
    API -->|Cache, quotas and click stream| Redis[(Redis)]
    API -->|Write links, check revisions and resolve misses| DB[(MySQL)]
    Redis -->|Deliver click batches| Worker[Click workers]
    Worker -->|Count and timestamp| DB
    API -->|302 Location| Browser
    Browser -->|Follow redirect| Site[Destination]
```

MySQL owns the link records. Redis caches destinations for up to 24 hours, capped by the link’s expiration. If Redis is down, lookups fall back to MySQL and request quotas temporarily stop being enforced. Link updates return 503 until the cache can be safely invalidated.

## Operational limits

- **Availability** depends on one instance of each service in Compose. MySQL downtime affects creation, owner links and cache misses. A cached guest link may keep working. During a Redis outage, requests can slow down, quotas can fail open and edits can fail. See [dependency resilience #54](https://github.com/rahul-ojha-07/url-shortner/issues/54) and [backup testing #90](https://github.com/rahul-ojha-07/url-shortner/issues/90).
- **Consistency** depends on the operation. Owner redirects check the current MySQL revision even on cache hits. Analytics can lag while workers retry pending clicks. If Redis cannot confirm a write, the API tries MySQL directly and returns 503 if that also fails. Bots and repeated requests also count. See [bot filtering #45](https://github.com/rahul-ojha-07/url-shortner/issues/45).
- **Capacity** depends on traffic and database write speed. By default, two workers process up to 200 clicks per batch. Monitor Redis memory and disk as pending clicks accumulate. See the [previous queue benchmark](docs/performance.md), [broader benchmark plan #86](https://github.com/rahul-ojha-07/url-shortner/issues/86) and [monitoring #89](https://github.com/rahul-ojha-07/url-shortner/issues/89).

## Tests and coverage

| Suite | Prerequisites and command |
| --- | --- |
| Unit and Spring integration | JDK 25 in `url-shortner-backend`. Run `./gradlew test` for the full default suite with H2. On Windows use `.\gradlew.bat`. |
| Redis quotas | Start a disposable Redis 7 on loopback. Set `QUOTA_TEST_REDIS_PORT` to its published port and run `./gradlew test --tests '*Quota*' --rerun-tasks`. The real Redis tests skip when unset. |
| Backend coverage | Run `./gradlew jacocoTestReport` and open `build/reports/jacoco/test/html/index.html`. |
| Angular in Chrome | Node 20, npm and Chrome in `url-shortner-frontend`. Run `npm ci` then `npm test -- --watch=false --browsers=ChromeHeadless`. |

Open a [Tests run](https://github.com/rahul-ojha-07/url-shortner/actions/workflows/tests.yml) and download **backend-reports** for the test results and JaCoCo HTML and XML. The browser suite exercises Angular components and services. [Full browser lifecycle automation #84](https://github.com/rahul-ojha-07/url-shortner/issues/84) is planned.

## Roadmap

| Milestone | Goals and epics |
| --- | --- |
| [v1.0 Foundation](https://github.com/rahul-ojha-07/url-shortner/milestone/1) | Account protection and abuse prevention \u00b7 [Security](https://github.com/rahul-ojha-07/url-shortner/issues/19) |
| [v1.1 Link Management](https://github.com/rahul-ojha-07/url-shortner/milestone/2) | QR codes, access rules and organization \u00b7 [Link management](https://github.com/rahul-ojha-07/url-shortner/issues/15) |
| [v1.2 Analytics](https://github.com/rahul-ojha-07/url-shortner/milestone/3) | Time series, filters and exports \u00b7 [Analytics](https://github.com/rahul-ojha-07/url-shortner/issues/16) |
| [v1.3 Engineering Excellence](https://github.com/rahul-ojha-07/url-shortner/milestone/4) | API evolution, maintenance and resilience \u00b7 [Engineering](https://github.com/rahul-ojha-07/url-shortner/issues/18) |
| [v1.4 Production Readiness](https://github.com/rahul-ojha-07/url-shortner/milestone/5) | Integration coverage, deployment and observability \u00b7 [Testing](https://github.com/rahul-ojha-07/url-shortner/issues/20) \u00b7 [Deployment](https://github.com/rahul-ojha-07/url-shortner/issues/21) |
| [v1.5 Product Experience](https://github.com/rahul-ojha-07/url-shortner/milestone/6) | Dashboard usability and contributor guides \u00b7 [User experience](https://github.com/rahul-ojha-07/url-shortner/issues/17) \u00b7 [Documentation](https://github.com/rahul-ojha-07/url-shortner/issues/22) |
| [v2.0 Advanced Platform](https://github.com/rahul-ojha-07/url-shortner/milestone/7) | Team workspaces, routing and integrations \u00b7 [Platform](https://github.com/rahul-ojha-07/url-shortner/issues/23) |

## Developer guides

| I want to… | Start here |
| --- | --- |
| Run the API, configure quotas or test with Redis | [Backend guide](url-shortner-backend/README.md) |
| Run Angular, change the API address or test the UI | [Frontend guide](url-shortner-frontend/README.md) |
| Integrate a client | [All seven endpoints](docs/api.md) · [Error responses](docs/api-errors.md) |
| Trace a request or change the data model | [Architecture and source map](docs/architecture.md) |
| Configure TLS, proxies and browser access | [Transport guide](docs/transport.md) |

For live development, start the backend guide first and run the frontend in a second terminal. The [root Compose file](docker-compose.deploy.yml) runs the whole app locally. The [backend Compose file](url-shortner-backend/docker-compose.yml) publishes only the database and cache for a host JVM.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| Backend exits on first boot | Run `docker compose -f docker-compose.deploy.yml logs --tail=100 mysql backend`. Compose waits for the MySQL health check. Once the database is healthy, run `docker compose -f docker-compose.deploy.yml up -d backend`. |
| MySQL rejects a changed password | MySQL initializes credentials only on an empty volume. Restore the matching credentials or rotate them in MySQL. Removing the volume erases saved data. |
| Port 80 is busy | Set `FRONTEND_PORT=8081` in `.env`, rerun the start commands and open `http://localhost:8081`. |
| Browser calls the wrong server | Recreate the frontend after changing `BACKEND_PORT`. Check whether [`API_URL`](url-shortner-frontend/README.md#change-the-api-address) overrides the default. |
| Dashboard returns 401 | Log out and sign in again. The stored token may have expired or the signing key may have changed. |
| Analytics returns 404 | Use the returned key and the account that created it. Anonymous links have no owner. |

> [!IMPORTANT]
> The supplied stack uses local HTTP and development defaults. Before exposing it publicly, configure [production transport](docs/transport.md), private credentials, a shared signing key and a browser-accessible HTTPS API address.

## License

Copyright (c) 2027 Rahul Ojha. This project is licensed under the [MIT License](LICENSE). See [third-party notices](docs/third-party-notices.md) for the Gradle Wrapper, Angular favicon and Heroicons.
