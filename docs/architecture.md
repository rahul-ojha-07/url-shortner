# From a long URL to a recorded click

[Home](../README.md) · [API reference](api.md) · [Backend settings](../url-shortner-backend/README.md) · [Frontend routes](../url-shortner-frontend/README.md#find-a-feature)

The browser loads the Angular app from the web server and talks directly to Spring Boot. A shared link goes straight to Spring, so a visitor can follow it without loading Angular or signing in.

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
2. The service lowercases a supplied alias with `Locale.ROOT` or samples seven Base62 characters. Generated candidates also skip reserved names.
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
        A-)W: Submit key to bounded queue
        par Public response
            A-->>V: 302 with Location
        and Background transaction
            W->>D: Increment count and insert event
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

[ClickDispatcher](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/ClickDispatcher.java) runs a bounded executor and allows five seconds for orderly shutdown before requesting an immediate stop. A full queue, shutdown or worker failure can drop clicks. The queue has no durable replay. A successful redirect therefore does not guarantee a recorded event.

[ClickRecorder](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/service/ClickRecorder.java) runs in a separate Spring bean so a worker enters a fresh transaction. [UrlRepository](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/repository/UrlRepository.java) increments the count in SQL and holds the row lock. [ClickEventRepository](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/repository/ClickEventRepository.java) inserts the event with database time. A zero-row update skips insertion. If insertion fails after an increment, the transaction rolls back. The recorded time reflects processing time, which can lag the request.

## Storage and ownership

```mermaid
erDiagram
    USERS |o--o{ URL_MAPPING : owns
    URL_MAPPING ||--o{ CLICK_EVENT : receives
```

| Table | Key fields | Read behavior |
| --- | --- | --- |
| `users` | Generated ID, unique email, display name, password hash, role | [UserRepository](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/repository/UserRepository.java) looks up the caller by email. |
| `url_mapping` | Generated ID, unique short key, destination text, creation time, count, nullable owner | [UrlMapping](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/entity/UrlMapping.java) omits the owner and event collection from dashboard JSON. |
| `click_event` | Generated ID, mapping reference, timestamp | [ClickEvent](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/entity/ClickEvent.java) stores one timestamp per recorded click. |

[AnalyticsController](../url-shortner-backend/src/main/java/in/rahulojha/urlshortner/controller/AnalyticsController.java) compares owner and viewer IDs before querying events. The repository selects up to 20 timestamps using `idx_recent_clicks` on mapping ID, descending timestamp and descending event ID. The mapping supplies the lifetime counter. The event collection stays unloaded.

## What to test after a change

| Change | Regression checks |
| --- | --- |
| New route or payload | Check public access rules, quotas, alias reservations, [error cases](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/controller/ApiErrorTest.java), Angular types and the [HTTP examples](api.md). |
| Cache or transaction handling | Run [RedisFallbackTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/RedisFallbackTest.java), [ClickRecorderTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/ClickRecorderTest.java) and [ClickDispatcherTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/ClickDispatcherTest.java). Confirm redirects still work with Redis unavailable. |
| Ownership or sign-in | Check [AnalyticsControllerTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/controller/AnalyticsControllerTest.java), [JwtServiceTest](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/service/JwtServiceTest.java) and the [analytics UI spec](../url-shortner-frontend/src/app/components/analytics/analytics.component.spec.ts). Try guest, owner and second-account requests. |
| Domain or port | Verify the served JSON, CORS preflight, copied link and [production redirect](../url-shortner-backend/src/test/java/in/rahulojha/urlshortner/config/ProductionTransportTest.java). |
