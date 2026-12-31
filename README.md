# 🚀 Scalable URL Shortener

A full-stack URL shortener application built with **Spring Boot** (Backend) and **Angular** (Frontend), designed for scalability using **Redis** for caching and **MySQL** for persistence.

## 🏗 Architecture
The application consists of:
- **Frontend**: Angular 17+ (Standalone Components) served via Nginx.
- **Backend**: Spring Boot 3.5.16 REST API.
- **Database**: MySQL 8.0.
- **Cache**: Redis 7.0 (for fast URL redirection).
- **Deployment**: Docker Compose orchestration.

## 🛠 Prerequisites
- [Docker](https://www.docker.com/) & Docker Compose
- **Optional (for local dev)**:
    - JDK 25 (LTS)
    - Node.js 20+
    - Angular CLI (`npm i -g @angular/cli`)

## ⚡ Quick Start (Docker)
The easiest way to run the application is using Docker Compose.

1.  **Clone the repository**:
    ```bash
    git clone https://github.com/rahul-ojha-07/url-shortner.git
    cd url-shortner
    ```

2.  **Configure the local environment**
    On a fresh checkout, copy the example and replace both password placeholders
    in `.env` before the first start. Keep this file private. MySQL initializes
    credentials only when its data volume is empty.
    ```bash
    cp .env.example .env
    ```

3.  **Start the Stack**:
    ```bash
    docker compose -f docker-compose.deploy.yml config --quiet
    docker compose -f docker-compose.deploy.yml up -d --build
    ```

4.  **Access the Application**:
    - **Frontend**: [http://localhost](http://localhost) (or configured `FRONTEND_PORT`)
    - **Backend API**: [http://localhost:8080](http://localhost:8080) (or configured `BACKEND_PORT`)

5.  **Stop the Stack**:
    ```bash
    docker compose -f docker-compose.deploy.yml down
    ```

## Custom aliases

Omit the alias or send an empty string for a generated key. Custom aliases accept
1–10 ASCII letters, digits, hyphens or underscores. Whitespace is invalid.
The server stores and returns custom aliases in lowercase. Use the returned key
when sharing a link. Generated keys retain their original case.
Reserved names are `api`, `analytics`, `dashboard`, `login`, `register`, `assets`,
`error`, `actuator`, `auth`, `shorten`, `my-urls` and `swagger-ui` in any case.

## Sessions and analytics

Only the signed-in owner can read a link's analytics. Anonymous links have no
analytics viewer. Redirects remain public.

By default each backend generates a fresh JWT signing key at startup. Restarting
signs users out. For persistent sessions or multiple replicas, generate 32 random
bytes with `openssl rand -base64 32` and store the result as `JWT_SECRET_KEY`
in the private Compose environment. For standalone Spring Boot use
`APPLICATION_SECURITY_JWT_SECRETKEY`. Keep this key private and consistent
across replicas. Replacing it invalidates all existing sessions.

## 🧪 Verification
1.  Open [http://localhost](http://localhost).
2.  Enter a long URL (e.g., `https://www.google.com`).
3.  Click **Shorten**.
4.  Copy the generated short URL (e.g., `http://localhost:8080/xyz123`).
5.  Paste it in a new tab; it should redirect you to the original URL.
