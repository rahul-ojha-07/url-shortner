# URL Shortener - Backend

Spring Boot application providing REST APIs for shortening URLs and handling redirections.

## 🛠 Tech Stack
- **Languages**: Java 17
- **Framework**: Spring Boot 3
- **Data**: Spring Data JPA (MySQL), Spring Data Redis
- **Build Tool**: Gradle

## 🚀 Running Locally

### Prerequisites
- Java 17+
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
| `APP_QUOTA_SECONDS` | `60` | Fixed window length in seconds |

### Anonymous creation quota

The first anonymous `POST /api/shorten` starts a fixed window. All attempts count, including invalid input. A client can use the entire quota in a burst. Further requests receive HTTP 429 with `Retry-After` in seconds, without creating a link or extending the window. Both settings must be positive integers. Signed-in users and public redirects are exempt.

The client identity is the servlet remote IP address. Clients behind the same NAT share a quota. The interceptor ignores forwarded headers. Behind a reverse proxy, restrict direct backend access to trusted proxies, have them overwrite incoming forwarding headers and configure the servlet container to accept client IPs only from those proxies. Otherwise all clients behind the proxy may share its quota.

Point all instances to the same Redis database and use identical quota settings. One atomic Lua script increments the per-IP counter and sets its expiry. During Redis failures the backend logs a warning and allows creation to keep links available. Use an upstream rate limit if enforcement must continue during an outage.

To exercise the actual Redis window, set `QUOTA_TEST_REDIS_PORT` to the port of an isolated local Redis instance and run `./gradlew test --tests '*Quota*' --rerun-tasks`. Without that variable only the mocked quota tests run.

## 🐳 Docker Build

To build the Docker image manually:
```bash
docker build -t url-shortner-backend .
```
