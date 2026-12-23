# DoNow - API Contracts

**Status:** implementation-ready · **Contract version:** 1.0 · **Last updated:** 2026-12-19

This document is the single source of truth for the HTTP contract between the Vue 3 + Vite frontend, the
Spring Cloud Gateway, and the five Spring Boot microservices. It reflects the repository configuration in
`gateway/src/main/resources/application.yml`, `docker-compose.yml`, and each service's `application.yml`.

> **Rule of precedence:** while the services are being implemented, this document wins. Any change to a path,
> payload, or header must be made here first, then in code.

---

## Table of contents

1. [Overview & Gateway Routing](#1-overview--gateway-routing)
2. [Authentication, Security & Headers](#2-authentication-security--headers)
3. [Response, Pagination & Error Formats](#3-response-pagination--error-formats)
4. [Endpoints by Service](#4-endpoints-by-service)
5. [Cross-Service Flows](#5-cross-service-flows)
6. [Frontend Integration Notes](#6-frontend-integration-notes)
7. [Shared Models (TypeScript & Java)](#7-shared-models-typescript--java)
8. [Contract Decisions](#8-contract-decisions)

---

## 1. Overview & Gateway Routing

### 1.1 Services, ports, databases, packages

| Service | Host port | Internal Docker URL | Database | Java base package | JPA entity package |
|---|---|---|---|---|---|
| `gateway` | `1437` | `http://gateway:1437` | - | `com.donow.gateway` | - |
| `auth-service` | `1438` | `http://auth-service:1438` | `donow_auth` | `com.donow.auth` | `com.donow.auth.entity` |
| `user-service` | `1439` | `http://user-service:1439` | `donow_users` | `com.donow.user` | `com.donow.user.entity` |
| `project-service` | `1440` | `http://project-service:1440` | `donow_projects` | `com.donow.project` | `com.donow.project.entity` |
| `task-service` | `1441` | `http://task-service:1441` | `donow_tasks` | `com.donow.task` | `com.donow.task.entity` |
| `notification-service` | `1442` | `http://notification-service:1442` | `donow_notifications` | `com.donow.notification` | `com.donow.notification.entity` |
| `frontend` (Vue 3 + Vite) | `5173` | `http://frontend:5173` | - | - | - |

* Public API base URL (through the gateway): **`http://localhost:1437/api`**
* Allowed browser origin (CORS): **`http://localhost:5173`** - configurable via `CORS_ALLOWED_ORIGINS`.
* Service ports are published in `docker-compose.yml` for local debugging only. In production they must be
  internal-only; only `1437` (gateway) and `5173` (frontend) are public.
* The gateway is **reactive WebFlux** (`spring-cloud-starter-gateway`), services are **Spring MVC** (`spring-boot-starter-web`).

### 1.2 Gateway routing table

| Route id | Public prefix | Downstream target (env var, default) | Owner / DB |
|---|---|---|---|
| `auth-service` | `/api/auth/**` | `${AUTH_SERVICE_URL:http://localhost:1438}` → `http://auth-service:1438` | auth-service · `donow_auth` |
| `user-service` | `/api/users/**` | `${USER_SERVICE_URL:http://localhost:1439}` → `http://user-service:1439` | user-service · `donow_users` |
| `project-service` | `/api/projects/**` | `${PROJECT_SERVICE_URL:http://localhost:1440}` → `http://project-service:1440` | project-service · `donow_projects` |
| `task-service` | `/api/tasks/**` | `${TASK_SERVICE_URL:http://localhost:1441}` → `http://task-service:1441` | task-service · `donow_tasks` |
| `notification-service` | `/api/notifications/**` | `${NOTIFICATION_SERVICE_URL:http://localhost:1442}` → `http://notification-service:1442` | notification-service · `donow_notifications` |

**No `StripPrefix` filter is configured.** The downstream service receives the full path, therefore every
controller must be mapped with its public prefix:

| Service | Controller prefix |
|---|---|
| auth-service | `@RequestMapping("/api/auth")` |
| user-service | `@RequestMapping("/api/users")` |
| project-service | `@RequestMapping("/api/projects")` |
| task-service | `@RequestMapping("/api/tasks")` |
| notification-service | `@RequestMapping("/api/notifications")` |

Internal endpoints live outside the gateway prefixes (`/internal/**`) and are reached only service-to-service
on the `donow-net` Docker network.

### 1.3 Shared conventions

| Convention | Rule |
|---|---|
| Content type | Requests and responses are `application/json; charset=utf-8`. Empty bodies are allowed only for `204` responses. |
| IDs | **UUID v4 as lowercase canonical string**, e.g. `9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d`. Every service generates its own IDs (`UUID.randomUUID()`); no numeric/auto-increment IDs are exposed. |
| Cross-service references | Stores the UUID of the referenced aggregate (`userId`, `projectId`, `taskId`). **No cross-database foreign keys** - referential integrity is enforced by application checks over REST. |
| Timestamps | ISO-8601 instant in UTC with `Z`, e.g. `2026-02-14T09:30:00Z`. Java `Instant`, Jackson `WRITE_DATES_AS_TIMESTAMPS=false`. Never send local times or offsets. |
| Dates in filters | `dueBefore` / `dueAfter` accept ISO-8601 instants; comparisons are inclusive (`<=` / `>=`). |
| Enums | Uppercase `SCREAMING_SNAKE_CASE` (e.g. `IN_PROGRESS`). Unknown values are rejected with `400`, never silently coerced. |
| Nullability | Optional fields are omitted when null (not sent as `null`) in responses. In `PUT` request bodies, absent = unchanged; see per-endpoint rules for clearing. |
| Language / errors | English error messages, stable machine-readable `status` + HTTP code. |
| Versioning | Implicit **v1**; no `/v1` segment. Breaking changes require a new prefix and a new section in this document. |
| Correlation | Optional `X-Request-Id`; the gateway generates a UUID when absent and forwards it. Responses echo it. |

### 1.4 Database ownership

Each service is the only writer of its schema. Tables (Hibernate entities, `ddl-auto: none` in this phase -
schema is managed by migrations added later):

| Database | Owned tables |
|---|---|
| `donow_auth` | `auth_users`, `refresh_tokens` |
| `donow_users` | `user_profiles` |
| `donow_projects` | `projects`, `project_members` |
| `donow_tasks` | `tasks` |
| `donow_notifications` | `notifications` |

Known retained IDs (never a DB-level FK): `tasks.project_id`, `tasks.assignee_id`, `tasks.created_by`,
`notifications.recipient_id`, `project_members.user_id`, `projects.owner_id`.
Deletion of an owning record is handled by application rules described in §4.

---

## 2. Authentication, Security & Headers

### 2.1 Public vs. protected routes

| Route | Access | Notes |
|---|---|---|
| `POST /api/auth/register` | Public | Rate-limit recommended (e.g. 5/min/IP). |
| `POST /api/auth/login` | Public | Generic failure message (no account enumeration). |
| `POST /api/auth/refresh` | Public | Requires a valid refresh token in the body. |
| `POST /api/auth/google` | Public | Google Identity Services ID token exchange. Requires `GOOGLE_CLIENT_ID` on auth-service. |
| `GET /actuator/health` (gateway `:1437`) | Public | Liveness/readiness probes. |
| `OPTIONS /**` | Public | CORS preflight handled by the gateway (`globalcors`). |
| `POST /api/auth/logout` | JWT | Optionally revokes one or all refresh tokens. |
| `GET /api/auth/me` | JWT | Identity from gateway headers. |
| `PUT /api/auth/change-password` | JWT | Revokes all refresh tokens on success. |
| `/api/users/**` | JWT | All endpoints. |
| `/api/projects/**` | JWT | Membership/ownership rules apply. |
| `/api/tasks/**` | JWT | Membership rules apply. |
| `/api/notifications/**` | JWT | Recipient-scoped. |
| `/internal/**` (any service) | Blocked at gateway | Only reachable with `X-Internal-Service-Key` from inside `donow-net`. |

All other paths (including unknown `/api/*` resources) return `404` with the standard error envelope.

### 2.2 Gateway filter contract

The gateway owns authentication. Services must **never** parse the JWT themselves; they read verified
identity from headers.

Filter chain (ordered):

1. **CORS** - `globalcors` with `allowedOrigins=${CORS_ALLOWED_ORIGINS:http://localhost:5173}`,
   methods `GET, POST, PUT, PATCH, DELETE, OPTIONS`, all request headers, credentials allowed,
   `maxAge: 3600`, exposed header `Authorization`. `DedupeResponseHeader` removes duplicate CORS headers.
2. **Internal path block** - any request whose path starts with `/internal` is rejected by the gateway with
   `404 Not Found` (not routed, not proxied). Response body uses the standard error envelope.
3. **Auth rate limiting** - `AuthRateLimitFilter` enforces a bounded in-memory fixed-window limit on `POST`
   requests to `/api/auth/login`, `/api/auth/register`, `/api/auth/google`, and `/api/auth/refresh`
   (`RATE_LIMIT_AUTH_MAX_REQUESTS=20` per `RATE_LIMIT_AUTH_WINDOW_SECONDS=60` by default; `OPTIONS` and
   non-auth routes are unaffected). Exceeding the limit returns `429 Too Many Requests` with the standard
   error envelope, `Retry-After`, `X-RateLimit-Limit`, and `X-RateLimit-Remaining`.
4. **Public allowlist** - requests matching `POST /api/auth/register`, `POST /api/auth/login`,
   `POST /api/auth/refresh`, `POST /api/auth/google`, `GET /actuator/health`, `GET /actuator/info`, or `OPTIONS` bypass JWT validation.
4. **JWT validation** - for every other route:
   * Require `Authorization: Bearer <accessToken>`; missing → `401` with `WWW-Authenticate: Bearer`.
   * Verify HS256 signature with `JWT_SECRET`, `exp`, and `typ == "access"`. Failure/expiry → `401`
     (`WWW-Authenticate: Bearer error="invalid_token"`).
5. **Identity injection** - after successful validation the gateway **removes** `Authorization` and all
   client-supplied `X-User-*` / `X-Internal-*` headers, then adds:
   * `X-User-Id: <sub>`
   * `X-User-Email: <email>`
   * `X-User-Role: <role>`
6. **Downstream error mapping** - connect failure/timeout → `502`; no available instance → `503`;
   downstream `5xx` is passed through unchanged.

Header matrix:

| Header | Direction | Forwarded downstream? | Rule |
|---|---|---|---|
| `Authorization: Bearer <jwt>` | client → gateway | **No** (stripped after validation) | Required on protected routes. |
| `X-User-Id` | gateway → service | Yes | Always overwritten. Client-supplied values are discarded. |
| `X-User-Email` | gateway → service | Yes | Always overwritten. |
| `X-User-Role` | gateway → service | Yes | Always `USER` (personal task management). Always overwritten. |
| `X-Internal-Service-Key` | service → service | Yes | Shared secret; stripped from all inbound external requests. |
| `X-Request-Id` | client/gateway → service | Yes | UUID; generated by the gateway when absent. |
| `X-Forwarded-For`, `X-Forwarded-Proto` | gateway → service | Yes | Set by the gateway. |
| `X-User-*` (client-supplied) | client → gateway | No | Stripped unconditionally (spoofing protection). |

**Trust boundary:** services trust `X-User-*` **only** because they are network-isolated behind the gateway.
Do not expose `1438-1442` publicly in production. If direct access is ever required, a second gateway shared
secret (e.g. `X-Gateway-Key`) must be introduced and documented here first.

### 2.3 JWT access token

* Algorithm: **HS256**, shared secret `JWT_SECRET` (minimum 32 bytes), identical in gateway and auth-service.
* Transport: `Authorization: Bearer <token>`.
* Claims:

| Claim | Type | Description |
|---|---|---|
| `sub` | string (UUID) | Auth user ID. Becomes `X-User-Id`. |
| `email` | string | Normalized lowercase email. Becomes `X-User-Email`. |
| `role` | string | Account role: always `USER` (personal task management). Becomes `X-User-Role`. |
| `iat` | number (epoch s) | Issued at. |
| `exp` | number (epoch s) | Expiry = `iat + JWT_EXPIRATION_MS / 1000`. |
| `jti` | string (UUID) | Token ID (logging/tracing); not used for revocation of access tokens. |
| `typ` | string | `access` for access tokens. The gateway rejects anything else. |

Example payload (not a real token):

```json
{
  "sub": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "email": "ada@example.com",
  "role": "USER",
  "iat": 1771061400,
  "exp": 1771147800,
  "jti": "b3d9d7a1-2f88-4bc1-9e4a-3a7f5c6d8e90",
  "typ": "access"
}
```

### 2.4 Refresh tokens & expiry policy

Refresh tokens are **opaque** 256-bit URL-safe random strings (not JWTs), stored only as SHA-256 hashes in
`donow_auth.refresh_tokens` (columns: `token_hash`, `user_id`, `expires_at`, `revoked_at`, `created_at`,
`replaced_by_hash`). This keeps refresh tokens revocable while access tokens stay stateless.

| Policy | Value / env var |
|---|---|
| Access token TTL | `${JWT_EXPIRATION_MS:86400000}` ms = **24 h** (`expiresIn` = `86400` s) |
| Refresh token TTL | `${JWT_REFRESH_EXPIRATION_MS:604800000}` ms = **7 days** (`refreshExpiresIn` = `604800` s) |
| Rotation | Every successful `POST /api/auth/refresh` revokes the presented token and returns a new pair. |
| Reuse detection | Presenting an already-rotated/revoked refresh token → `401` **and revoke the whole token family** for that user. |
| Logout | Revokes the supplied refresh token, or all refresh tokens for the user when none is supplied. |
| Password change | Revokes all refresh tokens for the user. |
| Clock skew | 60 s leeway on `exp` validation (gateway and auth-service). |
| Storage (client) | Access token in memory (Pinia); refresh token in `localStorage` (`donow.refreshToken`). |

Access tokens cannot be revoked before `exp`; therefore logout invalidates refresh capability, and clients
must discard the access token immediately.

### 2.5 Internal service-to-service calls

* Protocol: **plain synchronous REST over `donow-net`** (no broker, no queue, no event bus assumptions).
* Every `/internal/**` request must carry `X-Internal-Service-Key: <INTERNAL_SERVICE_KEY>`
  (new required env var, ≥ 32 chars, shared by all services; compare in constant time).
  Missing/wrong key → `401`; the gateway additionally returns `404` for `/internal/**` from outside.
* Internal endpoints are **never** reachable through `1437` and must not be called by the frontend.
* Timeouts: connect **1 s**, read **2 s**. One retry only for idempotent calls (internal user creation,
  membership lookups). Notification calls are never retried.
* Service URLs (Docker): `http://user-service:1439`, `http://project-service:1440`,
  `http://notification-service:1442`. Local (non-Docker) defaults use `localhost` with the same ports.

| Caller | Callee | Endpoint | Purpose |
|---|---|---|---|
| auth-service | user-service | `POST /internal/users` | Create the user profile during registration. |
| project-service | user-service | `GET /internal/users/{userId}` | Validate a user exists before adding a member. |
| task-service | project-service | `GET /internal/projects/{projectId}/members/{userId}` | Membership/role check. |
| task-service | project-service | `GET /internal/projects/memberships/{userId}` | List project memberships for cross-project task lists. |
| task-service | notification-service | `POST /internal/notifications` | Best-effort assignment notification. |
| project-service | notification-service | `POST /internal/notifications` | Best-effort "member added" notification. |

---

## 3. Response, Pagination & Error Formats

### 3.1 Envelopes

Single resources are returned **as the raw JSON object** (no `{ "data": ... }` wrapper). Lists that can grow
use the paginated envelope; short, bounded lists (e.g. project members) return a plain JSON array.

Paginated envelope - exactly these fields:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

| Query param | Default | Constraints |
|---|---|---|
| `page` | `0` | `>= 0`, zero-based |
| `size` | `20` | `1..100` (values above 100 are clamped to 100) |
| `sort` | resource-specific | `field,asc` or `field,desc`; repeatable (`?sort=status,asc&sort=dueDate,asc`). Only whitelisted fields are accepted; anything else → `400`. |

Default sorts: projects `updatedAt,desc`; tasks `createdAt,desc`; notifications `createdAt,desc`;
user search `displayName,asc`.

### 3.2 Error envelope

Every non-2xx response from the gateway or a service uses:

```json
{
  "timestamp": "2026-02-14T09:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/tasks",
  "fieldErrors": [
    { "field": "title", "message": "must not be blank" }
  ]
}
```

| Field | Type | Notes |
|---|---|---|
| `timestamp` | string | ISO-8601 UTC. |
| `status` | number | Mirrors the HTTP status code. |
| `error` | string | HTTP reason phrase (`Unauthorized`, `Forbidden`, `Not Found`, …). |
| `message` | string | Human-readable, safe to display. Never leak stack traces, SQL, or secrets. |
| `path` | string | Request path without query string. |
| `fieldErrors` | array? | Present only for validation failures: `{ field, message }[]`; `field` is the JSON path (e.g. `assigneeId`). |

### 3.3 HTTP status mapping

| Code | Meaning in DoNow |
|---|---|
| `200 OK` | Successful read/update, login/refresh, mark-as-read. |
| `201 Created` | `register`, create project, create task, add member, internal create user/notification. |
| `204 No Content` | delete project/task/notification/member, logout, change password. |
| `400 Bad Request` | Malformed JSON, failed validation, unknown enum, bad pagination/sort/filter params. |
| `401 Unauthorized` | Missing/expired/invalid access token; wrong credentials; invalid/rotated/revoked refresh token; bad internal key. |
| `403 Forbidden` | Authenticated but not permitted (e.g. `MEMBER` editing project settings). |
| `404 Not Found` | Unknown ID, resource outside the caller's visibility (hides existence), blocked `/internal/**`. |
| `409 Conflict` | Duplicate email, duplicate project membership, removing the last `OWNER`. |
| `415 Unsupported Media Type` | Non-JSON body on JSON endpoints. |
| `500 Internal Server Error` | Unexpected server fault. |
| `502 Bad Gateway` | Gateway could not reach a downstream service, or a required synchronous dependency failed (e.g. registration while user-service is down). |
| `503 Service Unavailable` | Dependency/database unavailable, or no service instance registered. |

`403` vs `404` rule: use `403` only when the caller already has visibility of the resource (e.g. is a project
member but lacks the role). Use `404` when the resource belongs to another tenant/project the caller cannot see.

---

## 4. Endpoints by Service

### 4.0 Common rules

* Every endpoint below is called through the gateway unless explicitly marked **internal**.
* Authenticated endpoints require a valid access token; identity comes from `X-User-Id` / `X-User-Role`.
* Single account role (`USER`): each user manages their own personal projects and tasks.
* Request bodies are validated with Jakarta Validation; violations → `400` + `fieldErrors`.

### 4.1 Auth Service - `/api/auth` (DB `donow_auth`)

Controller: `com.donow.auth.controller.AuthController` · `@RequestMapping("/api/auth")`.

#### `POST /api/auth/register` - public

Creates credentials **and** the user profile (synchronously via user-service).

Request:

```json
{
  "email": "ada@example.com",
  "password": "S3cure-passphrase",
  "displayName": "Ada Lovelace"
}
```

| Field | Rules |
|---|---|
| `email` | RFC 5322, ≤ 254 chars, stored lowercase; unique → `409` |
| `password` | 8-72 chars (BCrypt limit), must not equal the email |
| `displayName` | 1-80 chars after trim |

Response `201 Created`:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "6GZk...q1s",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "refreshExpiresIn": 604800,
  "user": {
    "id": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
    "email": "ada@example.com",
    "displayName": "Ada Lovelace",
    "role": "USER"
  }
}
```

Statuses: `201`, `400`, `409` (email exists), `502`/`503` (profile creation failed - local transaction rolled
back, no orphan credentials), `500`.

Transaction/compensation rule: insert `auth_users` → `POST /internal/users` (idempotent) → store hashed refresh
token → commit → issue tokens. Any profile-creation failure aborts the local transaction and returns
`502 Bad Gateway`.

#### `POST /api/auth/login` - public

Request: `{ "email": "ada@example.com", "password": "S3cure-passphrase" }`

Response `200 OK`: same `TokenPair + user` object as `register`.

Statuses: `200`, `400`, `401` (`"Invalid email or password"` - identical for unknown email and bad password;
`"This account uses Google Sign-In. Please continue with Google."` for Google-only accounts without a local
password), `423` is **not** used (no lockout in v1), `500`.

#### `POST /api/auth/google` - public

Google Identity Services ("Sign in with Google") **ID token flow**. The browser obtains a Google ID token (JWT
`credential`) from `https://accounts.google.com/gsi/client`; auth-service verifies it and issues a normal DoNow
session. No OAuth redirect, no server session, no cookies, and **no client secret**.

Request:

```json
{ "idToken": "eyJhbGciOiJSUzI1NiIsImtpZCI6..." }
```

`idToken`: required, non-blank (max 8192 chars).

Verification (`GoogleIdTokenVerifier`): RSA signature against Google's public certs, `exp`, `aud == GOOGLE_CLIENT_ID`,
`iss` in `accounts.google.com` / `https://accounts.google.com`, and `email_verified == true`.

Account resolution:

1. Find by stored `google_sub` (Google `sub` claim).
2. Else find by normalized (trimmed, lower-cased) email → if enabled, **link** `google_sub` to it (existing UUID,
   role, projects and tasks are kept; a local password, if any, keeps working).
3. Else create `auth_users` row: `password_hash = NULL`, `auth_provider = GOOGLE`, `role = USER`,
   `display_name = name` (fallback: email local part), then best-effort `POST /internal/users` with
   `displayName` and `avatarUrl = picture`.

Response `200 OK`: same `TokenPair + user` object as `login`.

Statuses: `200`, `400` (missing/blank `idToken`), `401` (invalid, expired, wrong-audience token, unverified Google
email, or email already linked to a different Google account), `403` (account disabled), `503`
(`GOOGLE_CLIENT_ID` not configured on auth-service, or Google certs unreachable), `500`.

Configuration: auth-service reads `google.client-id: ${GOOGLE_CLIENT_ID:}`; the frontend reads the same public
value from `VITE_GOOGLE_CLIENT_ID`. The Google Cloud OAuth **Web** client must list `http://localhost:5173` (and
`http://localhost`) under *Authorized JavaScript origins*. A blank value never prevents startup.

Schema: `auth_users.password_hash` is nullable, plus `auth_provider` (`LOCAL`|`GOOGLE`, default `LOCAL`) and
`google_sub` (`VARCHAR(255)`, unique, nullable).

#### `POST /api/auth/refresh` - public

Request:

```json
{ "refreshToken": "6GZk...q1s" }
```

Response `200 OK`: a new `TokenPair` (rotated). `user` is not re-sent.

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "Xk19...c0a",
  "tokenType": "Bearer",
  "expiresIn": 86400,
  "refreshExpiresIn": 604800
}
```

Statuses: `200`, `400` (missing token), `401` (unknown/expired/revoked/reused → revoke family), `500`.

#### `POST /api/auth/logout` - JWT

Request (body optional):

```json
{ "refreshToken": "6GZk...q1s" }
```

* With body: revoke that refresh token only.
* Without body: revoke **all** refresh tokens for `X-User-Id`.

Response `204 No Content`. Idempotent (revoking an already-revoked token still returns `204`).
Statuses: `204`, `401`.

#### `GET /api/auth/me` - JWT

Response `200 OK`:

```json
{
  "id": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "email": "ada@example.com",
  "role": "USER",
  "createdAt": "2026-01-02T10:00:00Z",
  "lastLoginAt": "2026-02-14T09:30:00Z"
}
```

Statuses: `200`, `401`, `404` (auth row missing), `500`.

#### `PUT /api/auth/change-password` - JWT

Request:

```json
{ "currentPassword": "S3cure-passphrase", "newPassword": "N3w-passphrase" }
```

Rules: `newPassword` 8-72 chars and different from the current one. On success revoke all refresh tokens;
the current access token remains valid until `exp` and clients must re-login.

Response `204 No Content`. Statuses: `204`, `400` (validation, or `"Google-only accounts do not have a local
password."`), `401` (wrong current password → `401`, `"Current password is incorrect"`), `500`.

---

### 4.2 User Service - `/api/users` (DB `donow_users`)

Controller: `com.donow.user.controller.UserController` · `@RequestMapping("/api/users")`.

Profile model:

```json
{
  "id": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "email": "ada@example.com",
  "displayName": "Ada Lovelace",
  "avatarUrl": null,
  "bio": "Mathematician",
  "timezone": "Europe/London",
  "role": "USER",
  "createdAt": "2026-01-02T10:00:00Z",
  "updatedAt": "2026-02-14T09:30:00Z"
}
```

**Profile-creation strategy (decided):** synchronous creation by auth-service during registration via
`POST /internal/users`, idempotent on `userId`. There is no lazy creation on read: if registration succeeded,
the profile exists. `GET /api/users/me` returns `404` if the row is unexpectedly missing (treated as a data
integrity incident, logged with `X-Request-Id`).

#### `GET /api/users/me` - JWT

Response `200 OK`: full profile (above) for `X-User-Id`.
Statuses: `200`, `401`, `404`.

#### `PUT /api/users/me` - JWT

Request (partial update; absent = unchanged):

```json
{
  "displayName": "Ada L.",
  "avatarUrl": "https://cdn.example.com/avatars/ada.png",
  "bio": "First programmer",
  "timezone": "Europe/London"
}
```

| Field | Rules |
|---|---|
| `displayName` | optional; 1-80 chars; blank → `400` |
| `avatarUrl` | optional; absolute `https://` URL, ≤ 500 chars; `""` clears it |
| `bio` | optional; ≤ 500 chars; `""` clears it |
| `timezone` | optional; valid IANA zone (e.g. `Europe/London`), ≤ 64 chars |
| `email`, `role`, `id` | not editable here (ignored if present) |

Response `200 OK`: updated profile. Statuses: `200`, `400`, `401`, `404`.

#### `GET /api/users/{userId}` - JWT

Safe public summary; used to resolve assignees/members.

Response `200 OK`:

```json
{
  "id": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "displayName": "Ada Lovelace",
  "avatarUrl": null,
  "bio": "Mathematician"
}
```

Email is **never** exposed here (only `/me`). Statuses: `200`, `401`, `404`.

#### `GET /api/users/search?q=...&page=&size=` - JWT

Search for invites and task assignment. `q` required, trimmed, min 2 / max 80 chars; case-insensitive
substring match on `displayName` or exact-prefix on `email`. Self may appear in results; every active
profile is searchable.

Response `200 OK`: `Page<UserSummary>` from §3.1.

```json
{
  "content": [
    { "id": "9f1b2c3d-...", "displayName": "Ada Lovelace", "avatarUrl": null, "bio": "Mathematician" }
  ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
}
```

Statuses: `200`, `400` (`q` too short), `401`, `500`.

#### `POST /internal/users` - internal only

Called by auth-service during registration. Requires `X-Internal-Service-Key`; user-service re-validates the
key (defense in depth) and is reachable only on `donow-net`.

Request:

```json
{
  "userId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "email": "ada@example.com",
  "displayName": "Ada Lovelace",
  "role": "USER"
}
```

Behaviour: idempotent on `userId`. If the profile already exists, return it unchanged with `200`; otherwise
create with defaults (`timezone = UTC`, `avatarUrl = null`, `bio = null`) and return `201`.

Statuses: `201`, `200`, `400`, `401` (bad/missing internal key), `409` (same email bound to another userId), `500`.

#### `GET /internal/users/{userId}` - internal only

Response `200 OK`: `{ "id": "...", "email": "...", "displayName": "...", "role": "USER" }`
(used by project-service to validate member invites). Statuses: `200`, `401`, `404`.

---

### 4.3 Project Service - `/api/projects` (DB `donow_projects`)

Controller: `com.donow.project.controller.ProjectController` · `@RequestMapping("/api/projects")`.

Project model:

```json
{
  "id": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "name": "Website Redesign",
  "description": "Q2 marketing site",
  "color": "#4F46E5",
  "ownerId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "memberCount": 3,
  "createdAt": "2026-01-10T08:00:00Z",
  "updatedAt": "2026-02-14T09:30:00Z"
}
```

Member model: `{ "projectId": "...", "userId": "...", "role": "OWNER", "joinedAt": "2026-01-10T08:00:00Z" }`.

**Access model** (personal task management — single `USER` role; users manage their own projects):

| Action | OWNER | MEMBER |
|---|---|---|
| View project and members | ✅ | ✅ |
| Update project settings | ✅ | ❌ (`403`) |
| Delete project | ✅ | ❌ (`403`) |
| Add member / change member role | ✅ | ❌ (`403`) |
| Remove member | ✅ anyone | ✅ self only (leave) |
| Create/update task, change status | ✅ | ✅ |
| Delete task | ✅ any task | ✅ own created task only |

#### `GET /api/projects` - JWT

Lists projects where the caller is a member. Query: `page`, `size`, `sort` (`name|createdAt|updatedAt`, default
`updatedAt,desc`). Optional filter `q` (case-insensitive name substring, ≤ 80 chars).

Response `200 OK`: `Page<ProjectSummary>` (`id`, `name`, `description`, `color`, `ownerId`, `memberCount`,
`createdAt`, `updatedAt`). Statuses: `200`, `400`, `401`, `500`.

#### `POST /api/projects` - JWT

Request:

```json
{ "name": "Website Redesign", "description": "Q2 marketing site", "color": "#4F46E5" }
```

| Field | Rules |
|---|---|
| `name` | required, 1-120 chars; unique per owner (case-insensitive) → `409` |
| `description` | optional, ≤ 2000 chars |
| `color` | optional, `^#[0-9A-Fa-f]{6}$` |

Effect: creator becomes `OWNER` (`project_members` row inserted in the same transaction). Response
`201 Created`: `ProjectDetail` in the caller's context (`role = "OWNER"`; members are fetched separately via
`GET /api/projects/{projectId}/members`).

Statuses: `201`, `400`, `401`, `409`, `500`.

#### `GET /api/projects/{projectId}` - JWT (member)

Response `200 OK`:

```json
{
  "id": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "name": "Website Redesign",
  "description": "Q2 marketing site",
  "color": "#4F46E5",
  "ownerId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "memberCount": 2,
  "role": "MEMBER",
  "createdAt": "2026-01-10T08:00:00Z",
  "updatedAt": "2026-02-14T09:30:00Z"
}
```

Statuses: `200`, `401`, `404` (unknown or not a member - hides existence), `500`.

#### `PUT /api/projects/{projectId}` - JWT (OWNER)

Request (partial; absent = unchanged):

```json
{ "name": "Website Redesign v2", "description": "Q3 launch", "color": "#0EA5E9" }
```

Rules: new `name` must stay unique per owner (case-insensitive) → `409`.

Response `200 OK`: updated `ProjectDetail`. Statuses: `200`, `400`, `401`, `403`, `404`, `409`, `500`.

#### `DELETE /api/projects/{projectId}` - JWT (OWNER)

Soft delete: sets `deleted_at = now()`; excluded from all reads; membership checks return `404`.
Tasks are **not** deleted (different database, no cascade); they become inaccessible because task-service's
membership lookups fail. A cleanup job may purge them later.

Response `204 No Content`. Statuses: `204`, `401`, `403`, `404`, `500`.

#### `GET /api/projects/{projectId}/members` - JWT (member)

Bounded list (≤ 200 members per project), plain array (not paginated), ordered by `joinedAt` ascending:

```json
[
  {
    "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
    "userId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
    "role": "OWNER",
    "joinedAt": "2026-01-10T08:00:00Z"
  }
]
```

Display names/avatars are resolved by the frontend from `/api/users/{userId}` (avoids a per-request fan-out).
Statuses: `200`, `401`, `404`, `500`.

#### `POST /api/projects/{projectId}/members` - JWT (OWNER)

Request:

```json
{ "userId": "a7b8c9d0-e1f2-4a5b-8c9d-0e1f2a3b4c5d", "role": "MEMBER" }
```

Rules: `role` ∈ `OWNER|MEMBER`, default `MEMBER`; the target user must exist (verified via
`GET /internal/users/{userId}`); duplicate membership → `409`; adding an `OWNER` requires the caller to be
`OWNER`.

Side effect (best-effort, after commit): `POST /internal/notifications` with `type = PROJECT_MEMBER_ADDED` to
the new member. Notification failure never fails this request.

Response `201 Created`: the created member object. Statuses: `201`, `400`, `401`, `403`, `404`
(project/user missing), `409`, `500`.

#### `DELETE /api/projects/{projectId}/members/{userId}` - JWT (OWNER, or self)

Rules:
* `OWNER` may remove any member except the **last** `OWNER` → `409`.
* `MEMBER` may remove only themselves (leave) → `204`.
* Removing a non-member → `404`.

Response `204 No Content`. Statuses: `204`, `401`, `403`, `404`, `409`, `500`.

#### `GET /internal/projects/{projectId}/members/{userId}` - internal only

Authorization probe used by task-service.

```json
{ "projectId": "c1a2b3c4-...", "userId": "9f1b2c3d-...", "member": true, "role": "MEMBER" }
```

Not a member or unknown project → `404`. Bad key → `401`.

#### `GET /internal/projects/memberships/{userId}` - internal only

Returns all non-deleted projects the user belongs to (for cross-project task lists):

```json
{
  "userId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "memberships": [
    { "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8", "role": "OWNER" },
    { "projectId": "d2e3f4a5-b6c7-4890-8a1b-2c3d4e5f6a7b", "role": "MEMBER" }
  ]
}
```

Statuses: `200`, `401`, `500`.

---

### 4.4 Task Service - `/api/tasks` (DB `donow_tasks`)

Controller: `com.donow.task.controller.TaskController` · `@RequestMapping("/api/tasks")`.

Enums:

```text
TaskStatus   = TODO | IN_PROGRESS | DONE
TaskPriority = LOW | MEDIUM | HIGH | URGENT
```

Task model:

```json
{
  "id": "e4f5a6b7-c8d9-4e0f-8123-456789abcdef",
  "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "title": "Draft landing page copy",
  "description": "Hero + features section",
  "status": "TODO",
  "priority": "HIGH",
  "assigneeId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "createdBy": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "dueDate": "2026-02-20T17:00:00Z",
  "completedAt": null,
  "createdAt": "2026-02-10T11:00:00Z",
  "updatedAt": "2026-02-14T09:30:00Z"
}
```

Rules: all reads/writes require visibility of `projectId` (member via project-service, cached at most 30 s).
`assigneeId`, when present, must be a member of the project. `completedAt` is set to `now` on transition to
`DONE` and cleared when leaving `DONE`.

#### `GET /api/tasks` - JWT

Query params:

| Param | Type | Rules |
|---|---|---|
| `projectId` | UUID | optional; when present caller must be a member (`404` otherwise) |
| `status` | enum | optional, `TODO\|IN_PROGRESS\|DONE` |
| `priority` | enum | optional, `LOW\|MEDIUM\|HIGH\|URGENT` |
| `assigneeId` | UUID | optional; `me` is **not** supported (send the real UUID) |
| `search` | string | optional, 1-200 chars; case-insensitive substring on `title`/`description` |
| `dueBefore` | instant | optional, inclusive upper bound |
| `dueAfter` | instant | optional, inclusive lower bound |
| `page`, `size`, `sort` | - | see §3.1; sortable: `createdAt`, `updatedAt`, `dueDate`, `status`, `priority`, `title` (default `createdAt,desc`) |

Without `projectId`, results span every project the caller belongs to (memberships fetched via
`GET /internal/projects/memberships/{userId}`; must return `200` or the request fails `503`).

Response `200 OK`: `Page<TaskResponse>`.

```json
{
  "content": [ { "id": "e4f5a6b7-...", "title": "Draft landing page copy", "status": "TODO" } ],
  "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
}
```

Statuses: `200`, `400`, `401`, `404` (project not visible), `503` (project-service down), `500`.

#### `POST /api/tasks` - JWT (project member)

Request:

```json
{
  "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "title": "Draft landing page copy",
  "description": "Hero + features section",
  "status": "TODO",
  "priority": "HIGH",
  "assigneeId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "dueDate": "2026-02-20T17:00:00Z"
}
```

| Field | Rules |
|---|---|
| `projectId` | required UUID; caller must be a member (`404` if invisible) |
| `title` | required, 1-200 chars |
| `description` | optional, ≤ 5000 chars |
| `status` | optional, default `TODO` |
| `priority` | optional, default `MEDIUM` |
| `assigneeId` | optional UUID; must be a project member (`400` otherwise) |
| `dueDate` | optional instant |

Response `201 Created`: `TaskResponse`.

Side effect (best-effort, after commit): if `assigneeId` is set and ≠ creator, `POST
/internal/notifications` with `type = TASK_ASSIGNED` to the assignee. Failure/timeout is logged and ignored;
the task remains created.

Statuses: `201`, `400`, `401`, `404`, `503` (membership check unavailable), `500`.

#### `GET /api/tasks/{taskId}` - JWT (project member)

Response `200 OK`: `TaskResponse`. Statuses: `200`, `401`, `404` (unknown or invisible), `500`.

#### `PUT /api/tasks/{taskId}` - JWT (project member)

Partial update (absent = unchanged). Settable: `title`, `description`, `status`, `priority`, `assigneeId`,
`dueDate`. `projectId` is immutable (`400` if supplied and different); `id`, `createdBy`, timestamps are
read-only (`400` if supplied).

```json
{
  "title": "Draft landing page copy (v2)",
  "priority": "URGENT",
  "assigneeId": "a7b8c9d0-e1f2-4a5b-8c9d-0e1f2a3b4c5d",
  "dueDate": "2026-02-22T17:00:00Z"
}
```

Response `200 OK`: `TaskResponse`.

Side effects (best-effort, after commit): changed assignee → `TASK_ASSIGNED` to the new assignee; other
changes by someone other than the assignee → `TASK_UPDATED` to the assignee. Never fails the update.

Statuses: `200`, `400`, `401`, `404`, `503`, `500`.

#### `PATCH /api/tasks/{taskId}/status` - JWT (project member)

Request:

```json
{ "status": "IN_PROGRESS" }
```

Any transition is allowed (`TODO ↔ IN_PROGRESS ↔ DONE`); setting the current status is a no-op `200`.
`DONE` sets `completedAt`, other statuses clear it. Side effect: `TASK_UPDATED` to the assignee if different
from the actor (best-effort).

Response `200 OK`: `TaskResponse`. Statuses: `200`, `400` (missing/unknown status), `401`, `404`, `500`.

#### `DELETE /api/tasks/{taskId}` - JWT (project OWNER or task creator)

Response `204 No Content`. Statuses: `204`, `401`, `403` (member, not creator/owner), `404`, `500`.

---

### 4.5 Notification Service - `/api/notifications` (DB `donow_notifications`)

Controller: `com.donow.notification.controller.NotificationController` · `@RequestMapping("/api/notifications")`.

Type enum: `TASK_ASSIGNED | TASK_UPDATED | TASK_DUE_SOON | PROJECT_MEMBER_ADDED`
(`TASK_DUE_SOON` is reserved for a future scheduler; it is accepted by the internal API but not emitted in v1).

Notification model:

```json
{
  "id": "f1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "recipientId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "actorId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "type": "TASK_ASSIGNED",
  "title": "Task assigned to you",
  "message": "You were assigned to \"Draft landing page copy\"",
  "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "taskId": "e4f5a6b7-c8d9-4e0f-8123-456789abcdef",
  "read": false,
  "readAt": null,
  "createdAt": "2026-02-14T09:30:00Z"
}
```

All endpoints are recipient-scoped: `recipientId` must equal `X-User-Id`; anything else is `404` (no
enumeration). Notifications are immutable except `read` / `readAt`.

#### `GET /api/notifications?unreadOnly=true&type=&page=&size=` - JWT

Query: `unreadOnly` boolean (default `false`), optional `type`, `page` (default `0`), `size` (default `20`, max `100`), sorted `createdAt DESC`.

Response `200 OK`: `Page<NotificationResponse>`. Statuses: `200`, `400`, `401`, `500`.

#### `GET /api/notifications/unread-count` - JWT

Response `200 OK`: `{ "unreadCount": 3 }`. Statuses: `200`, `401`, `500`.

#### `GET /api/notifications/stream` - JWT (SSE)

Server-Sent Events (`text/event-stream`) stream for real-time notifications across open tabs.
Requires `Authorization: Bearer <accessToken>` (never pass tokens in query parameters). Response headers include `Cache-Control: no-cache`, `Connection: keep-alive`, and `X-Accel-Buffering: no`.

Events emitted:
- `connected` — `{ "unreadCount": 3 }` (sent immediately on connect)
- `notification` — `{ "notification": <NotificationResponse>, "unreadCount": 4 }` (pushed after `POST /internal/notifications` commits)
- `unread-count` — `{ "unreadCount": 0 }` (pushed after `PATCH /{id}/read`, `PATCH /read-all`, or deleting an unread notification)
- Heartbeat comment (`: ping`) every 25 seconds.

*Note:* Emitters are held in-memory per instance (`spring.jpa.open-in-view: false`, 5 min timeout); horizontal scaling beyond 1 replica requires Redis Pub/Sub.

Statuses: `200`, `401`, `500`.

#### `PATCH /api/notifications/{notificationId}/read` - JWT

Marks one notification read. Idempotent: already read → `200` with the existing `readAt`.

Response `200 OK`: updated `NotificationResponse`. Statuses: `200`, `401`, `404`, `500`.

#### `PATCH /api/notifications/read-all` - JWT

Marks every unread notification of the caller as read.

Response `200 OK`: `{ "updatedCount": 12 }` (`0` when nothing was unread). Statuses: `200`, `401`, `500`.

#### `DELETE /api/notifications/{notificationId}` - JWT

Hard delete of the caller's notification. Response `204 No Content`. Statuses: `204`, `401`, `404`, `500`.

#### `POST /internal/notifications` - internal only

Protected by `X-Internal-Service-Key` (`403` when missing or mismatched). Called by `task-service` and `project-service` after commit (best-effort).

Request:

```json
{
  "recipientId": "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "actorId": "7a1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d",
  "type": "TASK_ASSIGNED",
  "title": "Task assigned to you",
  "message": "You were assigned to \"Draft landing page copy\"",
  "projectId": "c1a2b3c4-d5e6-4f70-8192-a3b4c5d6e7f8",
  "taskId": "e4f5a6b7-c8d9-4e0f-8123-456789abcdef",
  "dedupeKey": "due-soon:e4f5a6b7-c8d9-4e0f-8123-456789abcdef:2026-02-14"
}
```

Rules: `title` ≤ 160 chars, `message` ≤ 500 chars, optional `dedupeKey` ≤ 160 chars (unique; duplicates return `200 OK` with the existing record idempotently). Self-notifications (`actorId == recipientId`) are skipped cleanly (`204 No Content`) except when `type == TASK_DUE_SOON`.

Every notification created here, of any type, also alerts the Telegram group in `TELEGRAM_CHAT_ID` (when the bot is configured). Alerts are queued in memory after commit and sent in the background: network errors, `5xx` and `429` are retried up to 5 attempts, other Telegram `4xx` are logged and not retried. Idempotent hits and skipped self-notifications do not alert.

Response: `201 Created` (`NotificationResponse`), `200 OK` (idempotent `dedupeKey` hit), or `204 No Content` (skipped self-notification). Statuses: `201`, `200`, `204`, `400`, `403`, `500`.

---

## 5. Cross-Service Flows

### 5.1 Registration and login (profile creation)

Registration (synchronous profile creation, rollback on failure):

```mermaid
sequenceDiagram
    autonumber
    participant FE as Vue app :5173
    participant GW as Gateway :1437
    participant AUTH as auth-service :1438
    participant USR as user-service :1439
    participant DB as donow_auth

    FE->>GW: POST /api/auth/register
    GW->>AUTH: POST /api/auth/register (public route)
    AUTH->>DB: INSERT auth_users (transaction open)
    AUTH->>USR: POST /internal/users (X-Internal-Service-Key)
    alt profile created
        USR-->>AUTH: 201 UserProfile
        AUTH->>DB: INSERT refresh_tokens (hashed) + COMMIT
        AUTH-->>GW: 201 TokenPair + user
        GW-->>FE: 201 TokenPair
    else profile creation fails / timeout
        USR-->>AUTH: 5xx / timeout
        AUTH->>DB: ROLLBACK
        AUTH-->>GW: 502 (or 503 if user-service unavailable)
        GW-->>FE: 502/503 error envelope
    end
```

Login: `POST /api/auth/login` → auth-service verifies BCrypt hash, issues access JWT + opaque refresh token,
updates `last_login_at`, returns `TokenPair + user`. No call to user-service; the frontend then loads the
profile with `GET /api/users/me`.

### 5.2 Task creation/assignment → notification (best-effort)

```mermaid
sequenceDiagram
    autonumber
    participant FE as Vue app :5173
    participant GW as Gateway :1437
    participant TASK as task-service :1441
    participant PROJ as project-service :1440
    participant NOTIF as notification-service :1442

    FE->>GW: POST /api/tasks (Bearer)
    GW->>TASK: POST /api/tasks + X-User-Id/Email/Role
    TASK->>PROJ: GET /internal/projects/{projectId}/members/{userId}
    PROJ-->>TASK: 200 {member:true, role}
    TASK->>TASK: INSERT task + COMMIT
    TASK-->>GW: 201 TaskResponse
    GW-->>FE: 201 TaskResponse
    Note over TASK,NOTIF: after commit, bounded async executor
    TASK-)NOTIF: POST /internal/notifications (TASK_ASSIGNED, 1s/2s timeouts)
    alt notification succeeds
        NOTIF-->>TASK: 201 (logged)
    else notification fails/times out
        Note over TASK: log warning, no retry, no rollback
    end
```

Guarantees: task creation never depends on notification success; notifications are at-most-once from the
caller's perspective (a retry may duplicate, acceptable in v1). No message broker is involved.

### 5.3 Protected frontend request through the gateway (and 401 refresh)

```mermaid
sequenceDiagram
    autonumber
    participant FE as Vue app :5173
    participant GW as Gateway :1437
    participant SVC as any service :1438-1442
    participant AUTH as auth-service :1438

    FE->>GW: GET /api/tasks (Authorization: Bearer access)
    GW->>GW: verify HS256, exp, typ=access
    GW->>GW: strip Authorization + client X-User-*
    GW->>SVC: GET /api/tasks + X-User-Id/Email/Role
    SVC-->>GW: 200 Page<TaskResponse>
    GW-->>FE: 200 (CORS headers)

    Note over FE,GW: access token expired
    FE->>GW: GET /api/tasks (expired token)
    GW-->>FE: 401 + WWW-Authenticate: Bearer
    FE->>GW: POST /api/auth/refresh (single-flight)
    GW->>AUTH: POST /api/auth/refresh (public)
    AUTH-->>GW: 200 TokenPair (rotated)
    GW-->>FE: 200 TokenPair
    FE->>GW: retry original request once with new token
```

---

## 6. Frontend Integration Notes

### 6.1 Configuration

* `VITE_API_BASE_URL` = `http://localhost:1437/api` (Docker/compose) - no trailing slash.
* Local dev without Docker: either set `VITE_API_BASE_URL` or rely on the Vite proxy `/api → http://localhost:1437`
  and use `/api` as base URL. Never point the frontend at service ports `1438-1442`.
* `src/api/http.ts` creates the Axios instance with `baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api'`.
* Endpoint paths used in code are **relative to `/api`**: `http.post('/auth/login', ...)`,
  `http.get('/tasks')`, `http.get('/users/me')`.
* `withCredentials` is **not required** (tokens travel in headers, not cookies).

### 6.2 Attaching the access token

```ts
// src/api/http.ts
import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { useAuthStore } from '@/stores/auth'
import router from '@/router'

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL ?? '/api',
  headers: { 'Content-Type': 'application/json' },
})

http.interceptors.request.use((config) => {
  const auth = useAuthStore()
  const isAuthEndpoint = config.url?.startsWith('/auth/') ?? false
  if (auth.accessToken && !isAuthEndpoint) {
    config.headers.Authorization = `Bearer ${auth.accessToken}`
  }
  return config
})
```

Never attach `X-User-*` or `X-Internal-Service-Key` from the browser; the gateway strips them.

### 6.3 Single-flight refresh on `401`

Rules:

1. Only `401` responses trigger refresh; all `/auth/**` requests are excluded (prevents loops).
2. Concurrent `401`s share **one** refresh promise (`refreshPromise`); every queued request is retried once
   after the new access token arrives.
3. Each original request is marked `_retry = true`; a second `401` for the same request fails immediately.
4. Refresh failure clears tokens, shows "Session expired", and redirects to `/login?redirect=<currentPath>`.
5. A refresh call uses the **bare** Axios instance (no interceptors) to avoid recursion.

```ts
// src/api/http.ts (continued)
type RetryConfig = InternalAxiosRequestConfig & { _retry?: boolean }
let refreshPromise: Promise<string> | null = null

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetryConfig | undefined
    const auth = useAuthStore()
    const isAuthEndpoint = original?.url?.startsWith('/auth/') ?? false

    if (error.response?.status !== 401 || !original || original._retry || isAuthEndpoint) {
      return Promise.reject(error)
    }

    original._retry = true
    try {
      refreshPromise ??= auth.refreshAccessToken().finally(() => {
        refreshPromise = null
      })
      const accessToken = await refreshPromise
      original.headers.Authorization = `Bearer ${accessToken}`
      return http(original)
    } catch (refreshError) {
      auth.clearSession()
      await router.replace({
        name: 'login',
        query: { redirect: router.currentRoute.value.fullPath },
      })
      return Promise.reject(refreshError)
    }
  },
)
```

Store contract (`src/stores/auth.ts`):

| Member | Behaviour |
|---|---|
| `accessToken` | In-memory only; hydrated to `null` on page reload. |
| `refreshToken` | Persisted in `localStorage` under `donow.refreshToken`. |
| `user` | `{ id, email, displayName, role }` from login/register/`/auth/me`. |
| `refreshAccessToken()` | `POST /auth/refresh` with `{ refreshToken }`; stores the rotated pair; rejects on `401` and clears the session. |
| `clearSession()` | Clears memory + `localStorage`; called on logout and refresh failure. |
| Bootstrap | On app start, if `donow.refreshToken` exists, call `POST /auth/refresh` once, then `GET /users/me` to hydrate the profile; on failure clear the session silently. |

### 6.4 Logout and route guards

* Logout: `POST /api/auth/logout` with `{ refreshToken }` (best-effort), then `clearSession()` and
  `router.replace({ name: 'login' })`. Redirect even if the API call fails.
* Multi-tab: listen for `storage` events on `donow.refreshToken`; when removed in another tab, clear the
  in-memory session and redirect to `/login`.
* Router guard: routes with `meta.requiresAuth` redirect unauthenticated users to
  `/login?redirect=<to.fullPath>`; after a successful login, redirect back to the `redirect` query (same-origin
  paths only).
* Session expiry while idle: any API `401` follows the refresh flow in §6.3.

### 6.5 Rendering API errors

* Use the error envelope: show `message` in a toast; map `fieldErrors[]` to form fields by `field`.
* `401` handled globally (refresh/redirect); `403` → "You don't have permission"; `404` → "Not found";
  `502`/`503` → "Service temporarily unavailable, try again".
* Never display raw `error` or stack traces.

---

## 7. Shared Models (TypeScript & Java)

### 7.1 TypeScript (`src/types/`)

```ts
export type UUID = string
export type IsoInstant = string
export type UserRole = 'USER'
export type ProjectRole = 'OWNER' | 'MEMBER'
export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'DONE'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
export type NotificationType =
  | 'TASK_ASSIGNED'
  | 'TASK_UPDATED'
  | 'TASK_DUE_SOON'
  | 'PROJECT_MEMBER_ADDED'

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface ApiError {
  timestamp: IsoInstant
  status: number
  error: string
  message: string
  path: string
  fieldErrors?: { field: string; message: string }[]
}

export interface TokenPair {
  accessToken: string
  refreshToken: string
  tokenType: 'Bearer'
  expiresIn: number
  refreshExpiresIn: number
}

export interface AuthUser {
  id: UUID
  email: string
  displayName: string
  role: UserRole
}

export interface AuthResponse extends TokenPair {
  user: AuthUser
}

export interface AuthAccount {
  id: UUID
  email: string
  role: UserRole
  createdAt: IsoInstant
  lastLoginAt: IsoInstant | null
}

export interface UserProfile {
  id: UUID
  email: string
  displayName: string
  avatarUrl: string | null
  bio: string | null
  timezone: string
  role: UserRole
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface UserSummary {
  id: UUID
  displayName: string
  avatarUrl: string | null
  bio: string | null
}

export interface ProjectSummary {
  id: UUID
  name: string
  description: string | null
  color: string | null
  ownerId: UUID
  memberCount: number
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface ProjectDetail extends ProjectSummary {
  role: ProjectRole
}

export interface ProjectMember {
  projectId: UUID
  userId: UUID
  role: ProjectRole
  joinedAt: IsoInstant
}

export interface Task {
  id: UUID
  projectId: UUID
  title: string
  description: string | null
  status: TaskStatus
  priority: TaskPriority
  assigneeId: UUID | null
  createdBy: UUID
  dueDate: IsoInstant | null
  completedAt: IsoInstant | null
  createdAt: IsoInstant
  updatedAt: IsoInstant
}

export interface Notification {
  id: UUID
  recipientId: UUID
  type: NotificationType
  title: string
  message: string
  data: Record<string, unknown>
  read: boolean
  readAt: IsoInstant | null
  createdAt: IsoInstant
}

export interface UnreadCount {
  count: number
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface RefreshRequest {
  refreshToken: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}

export interface UpdateProfileRequest {
  displayName?: string
  avatarUrl?: string
  bio?: string
  timezone?: string
}

export interface CreateProjectRequest {
  name: string
  description?: string
  color?: string
}

export interface UpdateProjectRequest {
  name?: string
  description?: string
  color?: string
}

export interface AddMemberRequest {
  userId: UUID
  role?: ProjectRole
}

export interface CreateTaskRequest {
  projectId: UUID
  title: string
  description?: string
  status?: TaskStatus
  priority?: TaskPriority
  assigneeId?: UUID
  dueDate?: IsoInstant
}

export interface UpdateTaskRequest {
  title?: string
  description?: string
  status?: TaskStatus
  priority?: TaskPriority
  assigneeId?: UUID
  dueDate?: IsoInstant
}
```

### 7.2 Java records (backend DTOs)

Package per service: `com.donow.<service>.dto`. Use `java.time.Instant` and `java.util.UUID` directly.

```java
// Shared shapes (duplicated per service to keep services independent)

public record FieldError(String field, String message) {}

public record ApiErrorResponse(
        Instant timestamp, int status, String error,
        String message, String path, List<FieldError> fieldErrors) {}

public record PageResponse<T>(
        List<T> content, int page, int size, long totalElements, int totalPages) {}

// auth-service
public record RegisterRequest(
        @Email @NotBlank String email,
        @Size(min = 8, max = 72) String password,
        @Size(min = 1, max = 80) String displayName) {}

public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}
public record RefreshRequest(@NotBlank String refreshToken) {}
public record ChangePasswordRequest(@NotBlank String currentPassword,
                                    @Size(min = 8, max = 72) String newPassword) {}

public record TokenPair(String accessToken, String refreshToken, String tokenType,
                        long expiresIn, long refreshExpiresIn) {}

public record AuthUserView(UUID id, String email, String displayName, String role) {}

public record AuthResponse(String accessToken, String refreshToken, String tokenType,
                           long expiresIn, long refreshExpiresIn, AuthUserView user) {}

public record AuthAccountView(UUID id, String email, String role,
                              Instant createdAt, Instant lastLoginAt) {}

// user-service
public record UserProfileView(UUID id, String email, String displayName, String avatarUrl,
                              String bio, String timezone, String role,
                              Instant createdAt, Instant updatedAt) {}

public record UserSummaryView(UUID id, String displayName, String avatarUrl, String bio) {}

public record UpdateProfileRequest(
        @Size(min = 1, max = 80) String displayName,
        @Size(max = 500) String avatarUrl,
        @Size(max = 500) String bio,
        @Size(max = 64) String timezone) {}

public record CreateUserProfileRequest(UUID userId, @Email String email,
                                       String displayName, String role) {}

// project-service
public record CreateProjectRequest(@Size(min = 1, max = 120) String name,
                                   @Size(max = 2000) String description,
                                   @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color) {}

public record UpdateProjectRequest(String name, String description, String color) {}

public record ProjectSummaryView(UUID id, String name, String description, String color,
                                 UUID ownerId, long memberCount,
                                 Instant createdAt, Instant updatedAt) {}

public record ProjectDetailView(UUID id, String name, String description, String color,
                                UUID ownerId, long memberCount, String role,
                                Instant createdAt, Instant updatedAt) {}

public record ProjectMemberView(UUID projectId, UUID userId, String role, Instant joinedAt) {}

public record AddMemberRequest(@NotNull UUID userId, String role) {}

public record MembershipView(UUID projectId, String role) {}

public record MembershipsResponse(UUID userId, List<MembershipView> memberships) {}

// task-service
public record TaskView(UUID id, UUID projectId, String title, String description,
                       String status, String priority, UUID assigneeId, UUID createdBy,
                       Instant dueDate, Instant completedAt,
                       Instant createdAt, Instant updatedAt) {}

public record CreateTaskRequest(@NotNull UUID projectId,
                                @Size(min = 1, max = 200) String title,
                                @Size(max = 5000) String description,
                                String status, String priority,
                                UUID assigneeId, Instant dueDate) {}

public record UpdateTaskRequest(String title, String description, String status, String priority,
                                UUID assigneeId, Instant dueDate) {}

public record UpdateTaskStatusRequest(@NotNull String status) {}

// notification-service
public record NotificationView(UUID id, UUID recipientId, String type, String title,
                               String message, Map<String, Object> data,
                               boolean read, Instant readAt, Instant createdAt) {}

public record CreateNotificationRequest(@NotNull UUID recipientId, @NotNull String type,
                                        @Size(max = 200) String title,
                                        @Size(max = 1000) String message,
                                        Map<String, Object> data) {}
```

> JSON field names are the record component names (camelCase). Java enums must serialize with
> `@JsonValue`/default `name()` - never `toString()`.

---

## 8. Contract Decisions

Quick review checklist for the upcoming `auth-service` and gateway JWT filter:

| Decision | Choice | Rationale |
|---|---|---|
| **ID type** | UUID v4, lowercase string, generated per service | No coordination, safe in URLs, no enumeration; cross-service references by UUID only, no DB FKs. |
| **Profile creation** | Synchronous `POST /internal/users` from auth-service during registration; idempotent; rollback + `502` on failure | Guarantees no account without profile; no lazy/eventual states; no broker needed. |
| **Internal auth** | `X-Internal-Service-Key` shared secret (new `INTERNAL_SERVICE_KEY` env var, ≥ 32 chars) on every `/internal/**` call; gateway strips it and returns `404` for `/internal/**` | Simple synchronous trust boundary inside `donow-net` without a second token system. |
| **Gateway trust** | Gateway validates HS256 access JWT, strips `Authorization` and client `X-User-*`, injects verified `X-User-Id/Email/Role` | Services stay JWT-agnostic; spoofing impossible through the gateway. |
| **Refresh tokens** | Opaque random 256-bit values, SHA-256 hashed at rest, rotated on use, reuse revokes family | Revocable sessions while access tokens stay stateless. |
| **Expiry** | Access `${JWT_EXPIRATION_MS:86400000}` = 24 h; refresh `${JWT_REFRESH_EXPIRATION_MS:604800000}` = 7 d; 60 s leeway | Matches existing `auth-service` config keys exactly. |
| **Path handling** | Gateway does **not** strip prefixes; services map `/api/<resource>` and `/internal/...` | Matches the repo's current `application.yml` route predicates. |
| **List envelope** | `content/page/size/totalElements/totalPages`; page 0-based, size max 100 | Explicit, frontend-friendly, no nested `data`. |
| **Errors** | `{ timestamp, status, error, message, path, fieldErrors? }` | One shape for gateway and all services. |
| **Permissions** | Single `USER` role (personal task management); users access their own resources, invisible resources return `404` | Simple personal-workspace ownership model. |
| **Cross-service calls** | Plain synchronous REST with 1 s connect / 2 s read timeouts; notifications fire-and-forget after commit | No Kafka/RabbitMQ assumptions; task creation is never blocked by notifications. |
| **Ports** | Gateway `1437`, auth `1438`, users `1439`, projects `1440`, tasks `1441`, notifications `1442`, frontend `5173`, MySQL host `3307` | Matches `docker-compose.yml` and service configs. |

### Open items before implementation

1. Add `INTERNAL_SERVICE_KEY` to `.env`/`.env.example` and to every service's `application.yml`
   (documented here; no env files were modified).
2. Add Flyway/Liquibase migrations for the tables listed in §1.4 (`ddl-auto` is currently `none`).
3. Implement the gateway `/internal` block + JWT filter and the downstream error mapping (`502`/`503`).
4. Confirm notification fan-out uses a bounded executor so a slow notification-service cannot exhaust
   task-service threads.
