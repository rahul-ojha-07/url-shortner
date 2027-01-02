# From a long URL to a recorded click

[Home](../README.md) · [API reference](api.md) · [Backend settings](../url-shortner-backend/README.md) · [Frontend routes](../url-shortner-frontend/README.md#find-a-feature)

The browser loads the Angular app from the web server and talks directly to Spring Boot. A shared link goes straight to Spring, so a visitor can follow it without loading Angular or signing in.

## Why this design

| Decision | Constraint and cost | When to revisit |
| --- | --- | --- |
| MySQL with InnoDB | Concurrent creators need one winner per alias. Unique indexes and transactions also keep a click and its counter together. Popular links serialize counter updates on one row. | Measure lock waits. Tune batch size and worker count if workers fall behind on hot keys. |
| Redis beside MySQL | Guest redirects can avoid a database round trip and quota windows can span instances. Cache invalidation adds a failure mode, and owner links still check MySQL. | Compare hit rate and tail latency by link type before expanding caching. Revisit quota fallback if uninterrupted enforcement becomes mandatory. |
| Angular and one Spring Boot service | The UI can ship as static files. One API keeps authorization and transactions together. The browser needs a reachable API origin, and click workers share process resources with redirects. | Consider a same-origin proxy for deployment complexity or separate workers if click processing slows redirects. |

## Request boundaries

| Stage | Start reading here | Responsibility |
| --- | --- | --- |
| Browser | [Bootstrap](../url-shortner-frontend/src/main.ts) and [HTTP service](../url-shortner-frontend/src/app/services/url-shortener.service.ts) | Load runtime settings, send JSON, combine the API origin and returned key. |
| Transport | [SecurityConfig](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/SecurityConfig.java) and [HttpsRedirectFilter](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/HttpsRedirectFilter.java) | Enforce the production origin, handle CORS and define public routes. |
| Identity | [JwtAuthenticationFilter](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/JwtAuthenticationFilter.java) and [ApplicationConfig](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/ApplicationConfig.java) | Resolve the token subject by email and populate the request security context. |
| Quotas | [QuotaConfig](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/QuotaConfig.java) and [QuotaInterceptor](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/config/QuotaInterceptor.java) | Charge attempts before controller validation. Redis keys follow `quota:<scope>:<remote address>`. |
| HTTP handlers | [Controllers](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/controller) and [DTOs](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/dto) | Validate fields, identify the caller and shape responses. |
| Failures | [ApiSecurityErrors](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/exception/ApiSecurityErrors.java) and [ApiExceptionHandler](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/exception/ApiExceptionHandler.java) | Write [structured errors](api-errors.md) for authentication failures and MVC exceptions respectively. |

[AuthenticationService](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/AuthenticationService.java) hashes passwords with BCrypt on registration and assigns `USER`. Login delegates credential checking to the authentication manager. [JwtService](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/JwtService.java) signs the email as the JWT subject. [User.getUsername()](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/entity/User.java) returns the email for Spring Security even though registration accepts a separate display name.

## Creation and concurrent requests

1. [UrlController](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/controller/UrlController.java) validates [ShortenRequest](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/dto/ShortenRequest.java) and passes either the authenticated user or a null owner to [UrlShorteningService](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/UrlShorteningService.java).
2. The service lowercases a supplied alias with `Locale.ROOT` or samples seven Base62 characters (0-9, A-Z, a-z). Custom aliases allow 1 to 10 ASCII letters, digits, hyphens or underscores. The [API guide](api.md#create-a-link) lists reserved names. Generated candidates also skip reserved names.
3. The database unique constraint settles simultaneous claims. Each save runs in its own repository transaction so a duplicate can roll back before retrying. The service checks the database error and confirms the key exists before treating it as a collision.
4. A custom collision returns 409. Generation gets five attempts in total, including skipped reserved candidates. Exhaustion or an unrelated integrity failure reaches the generic error handler.
5. Guest links enter the cache after commit. Owner-managed links populate it on the first successful redirect. A failed cache write leaves the database mapping usable.

Keep the retry boundary intact when changing transaction annotations. [AliasRaceTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/AliasRaceTest.java) exercises concurrent claims. If adding a new top-level route, review the reserved set and [validation tests](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/controller/UrlValidationTest.java).

## Redirect and click recording

```mermaid
sequenceDiagram
    participant V as Visitor
    participant A as Spring API
    participant R as Redis
    participant D as MySQL
    participant W as Click worker
    V->>A: GET /guide
    A->>R: GET redirect:v2:guide
    alt Cache hit
        R-->>A: Destination
        opt Owner link
            A->>D: Check active revision, retry as miss on mismatch
        end
    else Miss or Redis read failure
        A->>D: Find mapping by key
        D-->>A: Mapping or empty
        opt Active, unexpired mapping
            A->>R: Cache up to 24 hours or until expiration
        end
    end
    alt Destination found
        A->>R: Append click to stream
        alt Redis acknowledged
            A-->>V: 302 with Location
            W->>R: Claim batch
            W->>D: Commit new events and grouped increments
            W->>R: Acknowledge and remove committed entries
        else Redis unavailable or timeout
            A->>D: Record same delivery ID directly
            A-->>V: 302 on commit or 503 if unconfirmed
        end
    else Expired link
        A-->>V: 410
    else Missing, paused or deleted link
        A-->>V: 404 with empty body
    end
```

Redis stores a destination under `redirect:v2:<stored key>`. An optional UTC deadline precedes the URL, separated by a newline. The service checks that deadline even on a hit. Legacy keys expire naturally. Guest links are immutable and need no database read on a hit.

Owner entries begin with an `owner:<revision>` line. Each edit, pause, resume, deletion or restore advances the revision in MySQL. A hit costs one indexed lookup for the current active, undeleted revision. A missing or mismatched revision forces a locked reload, so restoring an old Redis snapshot cannot undo an owner change. Click recording leaves the revision unchanged.

On a miss, [RedirectCache](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/RedirectCache.java) holds a shared database row lock while checking the link and publishing the destination. Owner updates acquire an exclusive lock and evict the stored key before commit. This prevents a concurrent cache fill from restoring the old destination after an edit. A failed eviction rolls back the update. A failed database commit leaves the cache cold so the next lookup reads the unchanged link.

[ClickDispatcher](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/ClickDispatcher.java) appends a UUID, request timestamp and canonical key to the Redis stream `linksnap:clicks:v1`. The API waits for an acknowledgement before returning 302. On Redis errors it submits the same UUID directly to MySQL. An ambiguous timeout can result in both paths running. A client retry creates a new visit.

[ClickRecorder](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/ClickRecorder.java) locks the affected mappings, skips committed delivery IDs, inserts the remaining events in one statement and increments each counter by its batch total in the same transaction. A unique index enforces delivery identity. Workers acknowledge and delete entries only after commit. [Stream reads](../url-shortner-backend/src/main/resources/click-read.lua) reclaim deliveries idle for three seconds, including those left by a crash between commit and acknowledgement.

## Storage and ownership

```mermaid
erDiagram
    USERS |o--o{ URL_MAPPING : owns
    URL_MAPPING |o--o{ CLICK_EVENT : receives
    USERS {
        bigint id PK
        varchar email UK "nullable"
        varchar username "nullable"
        varchar password "nullable"
        enum role "nullable"
    }
    URL_MAPPING {
        bigint id PK
        varchar short_key UK
        bigint user_id FK "nullable"
        text destination_url
        datetime created_at "nullable"
        datetime expires_at "nullable"
        boolean active
        boolean deleted
        bigint click_count
        bigint redirect_revision
    }
    CLICK_EVENT {
        bigint id PK
        bigint url_mapping_id FK "nullable"
        datetime clicked_at
        varchar delivery_id UK
        varchar device
    }
```

The [Flyway migrations](../url-shortner-backend/src/main/resources/db/migration) define the diagram. Unmarked columns are required. Guest mappings have no owner. The schema permits an unassigned event, although the recorder always supplies a mapping. Registration requires the nullable credential fields and assigns a role.

InnoDB indexes the primary keys and foreign keys. Email and `idx_short_key` enforce uniqueness under the case-insensitive `utf8mb4_0900_ai_ci` collation. Two generated keys differing only in case compete for the same database entry. Redis uses the stored spelling, so preserve the returned key to avoid extra misses.

| Table | Key fields | Read behavior |
| --- | --- | --- |
| `users` | Generated ID, unique email, display name, password hash, role | [UserRepository](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/repository/UserRepository.java) looks up the caller by email. |
| `url_mapping` | Generated ID, unique short key, destination text, creation time, count, nullable owner | [UrlMapping](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/entity/UrlMapping.java) is projected into a dashboard record without the owner or event collection. |
| `click_event` | Generated ID, mapping reference, timestamp, delivery ID, device category | [ClickEvent](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/entity/ClickEvent.java) stores one timestamp per recorded click. |

[AnalyticsController](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/controller/AnalyticsController.java) compares owner and viewer IDs before querying events. The repository selects up to 20 timestamps using `idx_recent_clicks` on mapping ID, descending timestamp and descending event ID. The mapping supplies the lifetime counter. A grouped query uses the mapping and device index to count visits by category. The event collection stays unloaded.

## What to test after a change

| Change | Regression checks |
| --- | --- |
| New route or payload | Check public access rules, quotas, alias reservations, [error cases](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/controller/ApiErrorTest.java), Angular types and the [HTTP examples](api.md). |
| Cache or transaction handling | Run [RedisFallbackTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/RedisFallbackTest.java), [ClickRecorderTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/ClickRecorderTest.java) and [ClickDispatcherTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/ClickDispatcherTest.java). Confirm redirects still work with Redis unavailable. |
| Ownership or sign-in | Check [AnalyticsControllerTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/controller/AnalyticsControllerTest.java), [JwtServiceTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/JwtServiceTest.java) and the [analytics UI spec](../url-shortner-frontend/src/app/components/analytics/analytics.component.spec.ts). Try guest, owner and second-account requests. |
| Domain or port | Verify the served JSON, CORS preflight, copied link and [production redirect](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/config/ProductionTransportTest.java). |
