# 🚀 Scalable URL Shortener

A full-stack URL shortener application built with **Spring Boot** (Backend) and **Angular** (Frontend), designed for scalability using **Redis** for caching and **MySQL** for persistence.

## 🏗 Architecture
The application consists of:
- **Frontend**: Angular 17+ (Standalone Components) served via Nginx.
- **Backend**: Spring Boot 3.x REST API.
- **Database**: MySQL 8.0.
- **Cache**: Redis 7.0 (for fast URL redirection).
- **Deployment**: Docker Compose orchestration.

## 🛠 Prerequisites
- [Docker](https://www.docker.com/) & Docker Compose
- **Optional (for local dev)**:
    - Java 17+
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

## 🧪 Verification
1.  Open [http://localhost](http://localhost).
2.  Enter a long URL (e.g., `https://www.google.com`).
3.  Click **Shorten**.
4.  Copy the generated short URL (e.g., `http://localhost:8080/xyz123`).
5.  Paste it in a new tab; it should redirect you to the original URL.
