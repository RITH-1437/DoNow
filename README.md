# DoNow

![CI](https://github.com/RITH-1437/DoNow/actions/workflows/ci.yml/badge.svg)

A clean, personal project and task management platform built with a **Spring Boot 3 (Java 21)** microservices backend, **Spring Cloud Gateway (WebFlux)**, **MySQL 8**, and a **Vue 3 + TypeScript + Vite** frontend.

## Features
- **Authentication & Security**: Email/password registration & login, **Sign in with Google** (Google Identity Services ID token flow — no client secret), HS256 JWT access tokens + rotating SHA-256 refresh tokens, and **Gateway Auth Rate Limiting** (`429` + `Retry-After` on `/api/auth/{login,register,google,refresh}`).
- **Personal Projects & Tasks**: Create/delete projects with accent colors, manage tasks with Kanban board & list views, drag-and-drop status updates (`TODO`, `IN_PROGRESS`, `DONE`), priorities, and due dates.
- **Live SSE Notifications**: Real-time Server-Sent Events (`GET /api/notifications/stream` via authenticated `fetch()` + `ReadableStream`) with cross-tab unread badge sync, automatic 30s polling fallback + exponential backoff, All/Unread filters, mark read / mark all read / delete, and best-effort `afterCommit` delivery from `task-service` and `project-service`.
- **Profile & Theme**: Live profile editing, password management, and smooth light/dark theme switching.

## Architecture & Ports

| Service | Dev Port | Tech | Database | Status |
|---|---|---|---|---|
| **Frontend** | `5173` (dev) / `80` (prod Nginx) | Vue 3, Pinia, Vite, TypeScript | — | Implemented |
| **API Gateway** | `1437` | Spring Cloud Gateway (WebFlux) | — | Implemented |
| **Auth Service** | `1438` | Spring Boot, JPA, JJWT, Google ID Token Verifier | `donow_auth` | Implemented |
| **User Service** | `1439` | Spring Boot, JPA | `donow_users` | Implemented |
| **Project Service** | `1440` | Spring Boot, JPA | `donow_projects` | Implemented |
| **Task Service** | `1441` | Spring Boot, JPA | `donow_tasks` | Implemented |
| **Notification Service** | `1442` | Spring Boot, JPA, SSE | `donow_notifications` | Implemented |
| **MySQL** | `3307` → `3306` | MySQL 8.0 | All schemas | Running |

## Quick Start (Development)

### 1. Configure environment
```bash
cp .env.example .env
```
Update `MYSQL_ROOT_PASSWORD`, `DB_PASSWORD`, `JWT_SECRET` (32+ chars), and `INTERNAL_SERVICE_KEY` (32+ chars) in `.env`.

### 2. Optional: Enable Sign in with Google
1. In [Google Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials), create an **OAuth 2.0 Client ID** (*Web application*).
2. Add `http://localhost:5173` and `http://localhost` to **Authorized JavaScript origins** (no client secret or redirect URI required).
3. Add the Client ID to `.env`:
   ```env
   GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
   VITE_GOOGLE_CLIENT_ID=your-client-id.apps.googleusercontent.com
   ```

### 3. Run with Docker Compose
```bash
docker compose up -d --build
```

- **Web App**: http://localhost:5173
- **Swagger UI (all services)**: http://localhost:1437/swagger-ui.html

## Production Deployment

Production uses a standalone Compose file (`docker-compose.prod.yml`) with a multi-stage **Vite → Nginx** container. All backend services and MySQL remain private inside the Docker network — only Nginx exposes `${APP_PORT:-8080}:80`, Swagger UI is disabled, `/internal/**` is blocked at both Nginx and Gateway, and `/api/notifications/stream` is proxied unbuffered for SSE.

```bash
cp .env.prod.example .env.prod
# Fill in strong random secrets and your production CORS_ALLOWED_ORIGINS
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

- Place **Caddy**, **Traefik**, or a host reverse proxy in front of `${APP_PORT:-8080}` for TLS/HTTPS termination.
- If using Google Sign-In in production, add your production HTTPS origin to **Authorized JavaScript origins** in Google Cloud Console.

## Live Deployment

- **URL:** https://donow-app.duckdns.org
- **Hosting:** AWS EC2 `t3.micro` (Amazon Linux 2023, `ap-southeast-2`, 913Mi RAM + 4.0GiB swap)
- **TLS & Reverse Proxy:** Caddy (`caddy:2-alpine`) with automatic Let's Encrypt HTTPS (`HTTP/2`), HTTP→HTTPS `308` redirect, and `flush_interval -1` for unbuffered `/api/notifications/stream` SSE delivery
- **Auth:** Google OAuth 2.0 Web Sign-In + JWT

### Production Architecture

The stack runs 8 Docker Compose services alongside `donow-caddy`:

- **Frontend:** Vue 3 + Nginx bound to `127.0.0.1:8080` (not exposed directly to the internet)
- **API Gateway:** Spring Boot gateway enforcing JWT auth (`401` on unauthenticated API/SSE routes) and blocking `/api/users/internal/*` (`403`)
- **Microservices:** `auth-service`, `user-service`, `project-service`, `task-service`, `notification-service`
- **Database:** MySQL 8.0 (`donow_auth`, `donow_users`, `donow_projects`, `donow_tasks`, `donow_notifications`)

OpenAPI and Swagger routes (`/v3/api-docs`, `/swagger-ui.html`) are not proxied through Nginx and return the SPA HTML shell instead of schema specs.

### Low-Memory Override

On a `t3.micro`, the server applies an untracked `docker-compose.lowmem.yml` override on top of `docker-compose.prod.yml` to cap each JVM (`-Xms64m -Xmx160m -XX:MaxMetaspaceSize=128m -Xss512k -XX:+UseSerialGC`), trim MySQL overhead (`--performance-schema=OFF`, `--max-connections=60`, `--innodb-log-buffer-size=8M`, `--table-open-cache=200`, `--innodb-buffer-pool-size=128M`), and restrict the frontend port binding to `127.0.0.1:8080`:

```bash
COMPOSE="docker compose --env-file .env.prod -f docker-compose.prod.yml -f docker-compose.lowmem.yml"
$COMPOSE ps
```

## Screenshots

Drop screenshots into `docs/images/` and uncomment the embeds below:

<!--
![Dashboard](docs/images/dashboard.png)
![Kanban Board](docs/images/kanban.png)
![Projects](docs/images/projects.png)
![Notifications](docs/images/notifications.png)
-->

## Roadmap
- [x] **Slice 1** — Gateway JWT auth, `auth-service` (HS256 + refresh rotation + Google Sign-In), `user-service`
- [x] **Slice 2** — `project-service` & `task-service` personal CRUD + MySQL persistence
- [x] **Slice 3** — Vue 3 Dashboard, Projects, Kanban/List Tasks, Profile & smooth light/dark theme
- [x] **Slice 4** — `notification-service`, best-effort `afterCommit` publishers, live SSE + polling fallback
- [x] **Production & CI** — Gateway auth rate limiting, Nginx multi-stage prod Compose, TLS via Caddy on AWS EC2, security audit, GitHub Actions CI
- [ ] **Future scaling** — Flyway SQL migrations, Redis Pub/Sub for multi-replica SSE & distributed rate limiting

## Documentation
- API specifications & contracts: [docs/api-contracts.md](docs/api-contracts.md)
- Security & edge-case audit: [docs/audit-report.md](docs/audit-report.md)
