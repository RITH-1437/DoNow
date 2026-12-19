# DoNow

A clean, personal project and task management platform built with a **Spring Boot 3 (Java 21)** microservices backend, **Spring Cloud Gateway**, **MySQL 8**, and a **Vue 3 + TypeScript + Vite** frontend.

## Features
- **Authentication**: Email/password registration & login, **Sign in with Google** (Google Identity Services ID token flow), HS256 JWT access tokens + rotating refresh tokens.
- **Personal Projects & Tasks**: Create/delete projects with accent colors, manage tasks with Kanban board & list views, drag-and-drop status updates (`TODO`, `IN_PROGRESS`, `DONE`), priorities, and due dates.
- **Profile & Theme**: Live profile editing, password management, and smooth light/dark theme switching.

## Architecture & Ports

| Service | Port | Tech | Database |
|---|---|---|---|
| **Frontend** | `5173` | Vue 3, Pinia, Vite, TypeScript | — |
| **API Gateway** | `1437` | Spring Cloud Gateway (WebFlux) | — |
| **Auth Service** | `1438` | Spring Boot, JPA, JJWT, Google ID Token Verifier | `donow_auth` |
| **User Service** | `1439` | Spring Boot, JPA | `donow_users` |
| **Project Service** | `1440` | Spring Boot, JPA | `donow_projects` |
| **Task Service** | `1441` | Spring Boot, JPA | `donow_tasks` |
| **Notification Service** | `1442` | Spring Boot, JPA | `donow_notifications` |
| **MySQL** | `3307` → `3306` | MySQL 8.0 | All schemas |

## Quick Start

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

## Useful Commands
```bash
# Check running services
docker compose ps

# Restart specific services after editing .env
docker compose up -d --no-deps auth-service frontend

# Stop stack (keep database)
docker compose down

# Reset stack and wipe database
docker compose down -v
```

## Documentation
- API specifications & contracts: [docs/api-contracts.md](docs/api-contracts.md)
