# URL Shortener - Backend

Spring Boot application providing REST APIs for shortening URLs and handling redirections.

## 🛠 Tech Stack
- **Languages**: Java 25 (LTS)
- **Framework**: Spring Boot 3.5.16
- **Data**: Spring Data JPA (MySQL), Spring Data Redis
- **Build Tool**: Gradle

## 🚀 Running Locally

### Prerequisites
- JDK 25 (LTS)
- MySQL Server (running on localhost:3306)
- Redis Server (running on localhost:6379)

> **Note**: You can use the `docker-compose.yml` in the `url-shortner-backend` folder (if created) or the root `docker-compose.deploy.yml` to spin up just the DB and Redis deps.

### Steps
1.  **Navigate to backend directory**:
    ```bash
    cd url-shortner-backend
    ```

2.  **Run the application**:
    ```bash
    ./gradlew bootRun
    ```
    The application will start on `http://localhost:8080`.

### Configuration
Configuration is managed via `src/main/resources/application.properties` and can be overridden by environment variables:

| Variable | Default | Description |
|----------|---------|-------------|
| `DB_URL` | `jdbc:mysql://localhost:3306/...` | MySQL JDBC URL |
| `DB_USER` | `user` | Database user |
| `DB_PASSWORD` | `password` | Database password |
| `REDIS_HOST` | `localhost` | Redis hostname |
| `REDIS_PORT` | `6379` | Redis port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200` | Allowed CORS origins |
| `APP_QUOTA_LIMIT` | `10` | Anonymous shortening attempts allowed per client per window |
| `APP_QUOTA_SECONDS` | `60` | Anonymous shortening window in seconds |
| `APP_QUOTA_LOGIN_LIMIT` | `10` | Login attempts allowed per client per window |
| `APP_QUOTA_LOGIN_SECONDS` | `60` | Login window in seconds |
| `APP_QUOTA_REGISTER_LIMIT` | `5` | Registration attempts allowed per client per window |
| `APP_QUOTA_REGISTER_SECONDS` | `600` | Registration window in seconds |

### Request quotas

Anonymous `POST /api/shorten`, `POST /api/auth/authenticate` and `POST /api/auth/register` have independent fixed windows. The first attempt starts each window. All attempts count, including invalid input and successful requests. Signed-in users skip only the shortening quota. Public redirects are exempt.

A client can use the entire quota in a burst. Further attempts receive HTTP 429 with `Retry-After` in seconds. They do not extend the window or reach the endpoint. Authentication quotas apply before checking the submitted email, so the throttled response is identical for existing and unknown accounts. Set all limits and window lengths to positive integers.

The quota uses the servlet remote IP address. With `server.forward-headers-strategy=none`, clients behind the same proxy or NAT share a quota. The limiter ignores `X-Forwarded-For` even when the proxy is trusted for HTTPS detection. To enforce separate client limits behind a proxy, rate-limit at the proxy and adjust the backend quotas for the combined traffic.

Point all instances to the same Redis database and use identical quota settings. One atomic Lua script increments the per-IP counter for each endpoint and sets its expiry. During Redis failures the backend logs a warning and allows requests. Use an upstream rate limit if enforcement must continue during an outage.

To exercise the actual Redis window, set `QUOTA_TEST_REDIS_PORT` to the port of an isolated local Redis instance and run `./gradlew test --tests '*Quota*' --rerun-tasks`. Without that variable only the mocked quota tests run.

## 🐳 Docker Build

To build the Docker image manually:
```bash
docker build -t url-shortner-backend .
```
