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

## 🐳 Docker Build

To build the Docker image manually:
```bash
docker build -t url-shortner-backend .
```
