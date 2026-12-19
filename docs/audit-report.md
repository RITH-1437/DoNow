# DoNow Security & Edge-Case Audit Report

**Scope:** `gateway`, `services/auth-service`, `services/user-service`, `services/project-service`, `services/task-service`, `services/notification-service`, `frontend`, `docker-compose.yml`, `docker-compose.prod.yml`, and CI workflows.

---

## Summary

| Severity | Open | Fixed / Mitigated |
|---|---|---|
| **Critical** | 0 | 0 |
| **High** | 0 | 0 |
| **Medium** | 0 | 3 (mitigated in-repo) |
| **Low** | 0 | 2 (mitigated in-repo) |
| **Informational** | 4 | — (documented production roadmap) |

---

## Verified Controls

### 1. Auth & JWT
- **HS256 key strength & encoding:** Both `auth-service` (`JwtService`) and `gateway` (`JwtAuthenticationFilter`) decode `JWT_SECRET` using `StandardCharsets.UTF_8` and fail fast on startup if `< 32` UTF-8 bytes.
- **Token type & expiry:** Access tokens require `typ == "access"` and valid `exp`. Refresh tokens are opaque, SHA-256 hashed at rest, rotated on every refresh, and whole-family revoked on reuse detection.
- **Google-only accounts (`passwordHash == null`):**
  - `POST /api/auth/login` runs dummy BCrypt timing equalization and returns clean `401` JSON (`"This account uses Google Sign-In. Please continue with Google."`) with no `NullPointerException`.
  - `PUT /api/auth/change-password` returns clean `400` JSON (`"Google-only accounts do not have a local password."`).
  - `GoogleTokenVerifierService` validates RSA signature, `exp`, `aud == GOOGLE_CLIENT_ID`, `iss`, and `email_verified == true`.

### 2. Gateway & Internal Service Boundary
- **Header spoofing protection:** `JwtAuthenticationFilter` strips `X-User-Id`, `X-User-Email`, `X-User-Role`, and `X-Internal-Service-Key` on *every* inbound request before allowlist checks.
- **Internal path blocking:** `/internal/**` is blocked externally with `403` at **both** Spring Cloud Gateway (`InternalPathBlockingWebFilter` + `JwtAuthenticationFilter`) and production Nginx (`location ^~ /internal { return 403; }`).
- **Constant-time internal auth:** `user-service`, `project-service`, `task-service`, and `notification-service` all compare `X-Internal-Service-Key` via `MessageDigest.isEqual` on UTF-8 bytes, returning JSON `403` on mismatch.
- **Auth rate limiting:** `AuthRateLimitFilter` applies strictly to `POST` on `/api/auth/{login,register,google,refresh}`, ignores `OPTIONS` and non-auth routes, uses bounded map eviction (`10,000` keys max), ignores `X-Forwarded-For` unless `RATE_LIMIT_AUTH_TRUST_PROXY=true` (enabled only behind Nginx in `docker-compose.prod.yml`), and returns `429` + `Retry-After` + `X-RateLimit-*` headers.

### 3. Authorization & IDOR Prevention
- **`project-service`:** Every `GET / PUT / DELETE / POST /members` queries `findByIdAndOwnerId(projectId, userId)` using verified `X-User-Id`.
- **`task-service`:** Every `GET / PUT / PATCH / DELETE` queries `findByIdAndOwnerId(taskId, userId)`.
- **`notification-service`:** Every `GET / PATCH / DELETE` scopes strictly to `recipientId == X-User-Id`, returning `404` for missing or foreign IDs (no enumeration).

### 4. Input Validation & XSS
- Bean Validation (`@Valid`, `@NotBlank`, `@Size`, `@Pattern`) enforced on all request DTOs.
- `avatarUrl` restricted to `^$|^https?://.+` in `UpdateProfileRequest` and `https://` (`<= 500` chars) for Google profile pictures.
- **Zero** `v-html` usages and **zero** native `EventSource` JWT-in-URL usages in `frontend/src/`. SSE uses `fetch()` + `ReadableStream` with `Authorization: Bearer` header.
- No secrets, passwords, or JWTs logged.

### 5. Reliability & Resource Hygiene
- `spring.jpa.open-in-view: false` configured on all five services (critical for async SSE connections in `notification-service`).
- `NotificationStreamService` removes `SseEmitter` instances in `onCompletion`, `onTimeout`, and `onError`, sends 25s heartbeats, and shuts down its daemon executor cleanly in `@PreDestroy`.
- Cross-service notification pushes in `task-service` and `project-service` run strictly in `afterCommit` callbacks with 1.5s connect / 2s read `RestClient` timeouts and best-effort `try/catch` logging.
- Zero leftover `mockData.ts`, `PreviewBadge.vue`, or `"Preview Data"` references.

### 6. Git & Supply Chain Hygiene
- `.gitignore` excludes `.env`, `.env.*` (including `.env.prod`), `target/`, `node_modules/`, and `dist/`, while explicitly allowing `.env.example` and `.env.prod.example`.
- `git ls-files '*env*'` confirms no real `.env` or secret files are tracked.

---

## Mitigated Findings (Medium & Low)

| ID | Severity | Finding | Status |
|---|---|---|---|
| **M-1** | Medium | Dev `docker-compose.yml` exposes internal service/DB ports on localhost; overriding it for prod would keep them exposed. | **Fixed:** Created standalone `docker-compose.prod.yml` exposing only Nginx (`${APP_PORT:-8080}:80`). |
| **M-2** | Medium | Swagger UI & `/v3/api-docs` should not be publicly exposed in production deployments. | **Fixed:** Disabled `SPRINGDOC_API_DOCS_ENABLED` and `SPRINGDOC_SWAGGER_UI_ENABLED` across all services in `docker-compose.prod.yml`. |
| **M-3** | Medium | Public auth endpoints lacked brute-force throttling. | **Fixed:** Added bounded in-memory `AuthRateLimitFilter` on `gateway` with `429` + `Retry-After`. |
| **L-1** | Low | Nginx needed explicit `Cross-Origin-Opener-Policy: same-origin-allow-popups` for Google Sign-In popups and unbuffered SSE proxy settings. | **Fixed:** Configured in `frontend/nginx.conf`. |
| **L-2** | Low | `frontend/.dockerignore` did not explicitly exclude `.env*`. | **Fixed:** Added `.env*` to `frontend/.dockerignore`. |

---

## Informational Notes (Future Production Enhancements)

1. **Database migrations:** Services currently use Hibernate `ddl-auto: update` (plus `LegacySchemaUpgrader` in `auth-service`). For multi-engineer production releases, migrate to **Flyway** or **Liquibase** versioned SQL migrations.
2. **Horizontal scaling (>1 replica):** Both `NotificationStreamService` (SSE emitters) and `AuthRateLimitFilter` (rate-limit buckets) are in-memory for lightweight single-instance Docker Compose. Scaling beyond 1 replica requires **Redis Pub/Sub** (SSE fan-out) and **Redis-backed distributed rate limiting**.
3. **TLS / HTTPS termination:** `docker-compose.prod.yml` exposes HTTP on `${APP_PORT:-8080}`. Place **Caddy**, **Traefik**, or a host TLS reverse proxy in front for automatic HTTPS certificates.
4. **Due-soon reminder scheduler:** `TaskDueSoonScheduler` in `task-service` is disabled by default (`NOTIFICATIONS_DUE_SOON_ENABLED=false`) and uses deterministic `dedupeKey` values when enabled.
