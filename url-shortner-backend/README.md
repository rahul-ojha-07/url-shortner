# Spring Boot API

[Project home](../README.md) · [HTTP contract](../docs/api.md) · [Source map](../docs/architecture.md) · [Transport](../docs/transport.md)

Spring Boot 3.5.16 runs on Java 25. The Gradle wrapper builds the application. Spring Data JPA persists accounts, links and clicks in MySQL 8. Redis 7 handles destination caching, request quotas and click delivery.

## Run on your machine

From `url-shortner-backend/` with JDK 25 and Docker Compose installed, start the local dependencies.

```sh
docker compose up -d
docker compose logs -f mysql
```

When MySQL is ready for connections, leave the log view with Ctrl+C. Run `./gradlew bootRun` on Linux/macOS or `.\gradlew.bat bootRun` in PowerShell. Use the same wrapper substitution for the commands below.

The [local Compose file](docker-compose.yml) publishes MySQL on 3306 and Redis on 6379 with development defaults. Use it only on a trusted development machine. It has its own `mysql_data` volume and hard-coded credentials. The root stack uses separate storage and internal database ports. Stop any other backend using 8080 first.

Try the [API examples](../docs/api.md) on `http://localhost:8080` or start [Angular](../url-shortner-frontend/README.md). Stop Spring with Ctrl+C and the dependencies with `docker compose down`.

## Configuration

Set environment variables in the shell that launches Gradle. Spring does not automatically load the repository's Compose `.env` file. For containers, explicitly pass overrides through the backend service's `environment` block in [Compose](../docker-compose.deploy.yml).

| Standalone variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | 8080 | Spring HTTP port |
| `DB_URL` | MySQL at `localhost:3306/url_shortener` | Full JDBC URL including options in [application.properties](src/main/resources/application.properties) |
| `DB_USER` / `DB_PASSWORD` | `user` / `password` | Local development account |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / 6379 | Redis address |
| `REDIS_CONNECT_TIMEOUT` / `REDIS_COMMAND_TIMEOUT` | 300ms each | Connection and command timeouts |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200` | Comma-separated browser origins |
| `SPRING_PROFILES_ACTIVE` | Default profile | `prod` or `production` activates HTTPS enforcement |
| `PUBLIC_HTTPS_ORIGIN` / `TRUSTED_PROXY_IPS` | Empty | Public API origin and optional trusted peers for [TLS termination](../docs/transport.md) |
| `APPLICATION_SECURITY_JWT_SECRETKEY` | Generated at startup | Base64 signing key |
| `APPLICATION_SECURITY_JWT_EXPIRATION` | 86400000 | Token lifetime in milliseconds |
| `APP_CLICKS_WORKERS` / `APP_CLICKS_BATCHSIZE` | 2 / 200 | Stream consumers per process and maximum events per transaction (1–1,000). Zero workers requires a separate consumer instance. |
| `APP_QUOTA_LIMIT` / `APP_QUOTA_SECONDS` | 10 / 60 | Anonymous link creation |
| `APP_QUOTA_LOGIN_LIMIT` / `APP_QUOTA_LOGIN_SECONDS` | 10 / 60 | Sign-in attempts |
| `APP_QUOTA_REGISTER_LIMIT` / `APP_QUOTA_REGISTER_SECONDS` | 5 / 600 | Registration attempts |

The root stack uses `DB_NAME` to build `DB_URL`, `DB_ROOT_PASSWORD` for MySQL initialization, and `BACKEND_PORT` and `FRONTEND_PORT` for host port mappings. Its CORS list includes the configured localhost frontend port. Review SQL logging and the local JDBC options before deployment.

## MySQL upgrades

Flyway runs [versioned migrations](src/main/resources/db/migration) before Hibernate validates the schema. Empty databases start with V1. A nonempty database without Flyway history is automatically marked as V1, so check that it contains the complete Phase 5 schema and take a backup before the first upgrade. V2 indexes recent clicks and V3 adds the redirect revision. The database user needs permission to create and alter tables and indexes. Stop older app instances before upgrading because they cannot advance revisions.

Rehearse on two isolated MySQL 8 databases, one empty and one populated from the previous schema. Start the backend twice on each. Check that the second startup reports no pending migrations and that owners, short keys, expiry, counters and event rows still match. On a mapping with a long history, verify that the plan uses `idx_recent_clicks` without a filesort.

```sql
SELECT version, type, success FROM flyway_schema_history ORDER BY installed_rank;
EXPLAIN SELECT clicked_at FROM click_event
WHERE url_mapping_id = 1 ORDER BY clicked_at DESC, id DESC LIMIT 20;
```

## Sessions

A blank key generates a new HS256 signing key per process. For persistent sessions, generate 32 random bytes with `openssl rand -base64 32` and store the result privately as `JWT_SECRET_KEY` in the root Compose `.env`, or `APPLICATION_SECURITY_JWT_SECRETKEY` for standalone Spring. Share the same key across replicas. Replacing it invalidates existing tokens.

## Click delivery

V5 adds a device category and an index for owner traffic totals. Stop previous workers before upgrading. New workers accept older queued events as UNKNOWN.

V4 adds a unique nullable delivery ID to click events. Older rows retain their original counts and timestamps. Run Redis 7 with append-only persistence, `appendfsync always`, persistent storage and a no-eviction policy. The Compose files enable synchronous append-only writes. These add latency and share disk bandwidth with cache and quota operations. A lost Redis volume can lose uncommitted clicks.

Check `redis-cli XLEN linksnap:clicks:v1` for the backlog and `redis-cli XPENDING linksnap:clicks:v1 recorders` for claimed deliveries. A sustained backlog above 1,000 triggers warnings. Investigate worker errors and database capacity before increasing workers. The stream grows while MySQL is unavailable. Monitor disk and memory, and never flush the shared Redis database or trim uncommitted entries. Drain to zero before replacing Redis storage.

Set `CLICK_TEST_REDIS_PORT` to an isolated Redis 7 port for the abandoned batch test. Use a fresh instance without the application stream. Run `./gradlew test --tests '*Click*' --rerun-tasks`.

## Request quotas

Anonymous `POST /api/shorten`, `POST /api/auth/authenticate` and `POST /api/auth/register` have independent fixed windows. The first attempt starts each window. All attempts count, including invalid input and successful requests. Signed-in users skip only the shortening quota. Public redirects are exempt.

A client can use the entire quota in a burst. Further attempts receive HTTP 429 with `Retry-After` in seconds. They do not extend the window or reach the endpoint. Authentication quotas apply before checking the submitted email, so the throttled response is identical for existing and unknown accounts. Set all limits and window lengths to positive integers.

The quota uses the servlet remote IP address. With `server.forward-headers-strategy=none`, clients behind the same proxy or NAT share a quota. The limiter ignores `X-Forwarded-For` even when the proxy is trusted for HTTPS detection. To enforce separate client limits behind a proxy, rate-limit at the proxy and adjust the backend quotas for the combined traffic.

Point all instances to the same Redis database and use identical quota settings. One atomic Lua script increments the per-IP counter for each endpoint and sets its expiry. During Redis failures the backend logs a warning and allows requests. Use an upstream rate limit if enforcement must continue during an outage.

To exercise the actual Redis window, set `QUOTA_TEST_REDIS_PORT` to the port of an isolated local Redis instance and run `./gradlew test --tests '*Quota*' --rerun-tasks`. Without that variable only the mocked quota tests run.

## Build and verify

```sh
./gradlew test
./gradlew bootJar
docker build -t url-shortner-backend .
```

- Tests use [H2 settings](src/test/resources/application.properties) and Redis test doubles for the standard suite. Open `build/reports/tests/test/index.html` for results.
- [Controller tests](src/test/java/in/rahulojha/urlshortner/controller) cover validation, errors, quotas and ownership. [Service tests](src/test/java/in/rahulojha/urlshortner/service) cover alias races, Redis failures, JWTs and background clicks. [Transport tests](src/test/java/in/rahulojha/urlshortner/config) exercise local and production profiles.
- With the API running, `bash test_api.sh` creates a guest link and prints the redirect header using curl, sed and grep. Check the printed `Location` manually.
- `bootJar` writes the executable JAR to `build/libs/`. The [Dockerfile](Dockerfile) builds with a JDK and runs the JAR on a Java 25 JRE. The image build does not run the test suite.
