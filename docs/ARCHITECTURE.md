# Architecture

**Status:** Draft for approval — Phase 0
**Last updated:** 2026-09-19

---

## 1. Environment findings

Re-verified 2026-09-19. **This supersedes an earlier draft that reported PostgreSQL as
absent** — PostgreSQL 18 was installed after that check and is simply not on `PATH`, which
is why the first scan missed it.

| Tool | Status | Version / detail |
|---|---|---|
| JDK | Installed | Temurin **25.0.2 LTS** |
| Maven | Installed | **3.9.12** (wrapper pins 3.9.16) |
| Node.js / npm | Installed | **24.21.0** / **11.19.0** |
| Git | Installed | 2.55.0 |
| **PostgreSQL** | **Installed and running** | **18.6**, service `postgresql-x64-18`, auto-start, listening on `0.0.0.0:5432` |
| Docker | Not installed | Affects Testcontainers only — see section 9 |
| MySQL | Installed | 8.0.43 — **not used** (see ADR-003) |

**PostgreSQL details**

- Install path: `C:\Program Files\PostgreSQL\18` (not on `PATH`; invoke by full path)
- Auth method: `scram-sha-256` for local and `127.0.0.1` — so a password is required
- `listen_addresses = '*'`, `port = 5432`
- Target database `school_management` — **existence not yet verified**, because the
  `postgres` password is needed to connect. Confirmed as the first step of Phase 1.

PostgreSQL 18 confirms that **Row-Level Security is available**, which the tenancy design in
section 5 depends on.

### 1.1 Existing project — inspected, kept

A Spring Boot project generated from Spring Initializr already exists at
`school-management-saas/school-management/`. It was inspected in full and **will be built
on, not replaced**:

| Aspect | Value |
|---|---|
| Spring Boot | **4.1.1** |
| Java | **25** |
| Group / artifact | `com.schoolmanagement` / `school-management` |
| Package | `com.schoolmanagement.schoolmanagement` (doubled — flattened in Phase 1) |
| Dependencies | `data-jpa`, `validation`, `webmvc`, `postgresql` (runtime), three `-test` starters |
| Source files | `SchoolManagementApplication.java`, `SchoolManagementApplicationTests.java` |
| Config | `application.properties` — only `spring.application.name` |
| Git | **Not initialised** |

**Verified by running it, not by assumption:**

- `mvn compile` → **succeeds** (exit 0). Spring Boot 4.1.1 on Java 25 builds on this machine.
- `mvn spring-boot:run` → **fails**, as expected:
  `Failed to configure a DataSource: 'url' attribute is not specified`.
  JPA is on the classpath with no datasource configured. Phase 1 resolves this.

> **Spring Boot 4 naming, worth knowing early.** The starters differ from every 3.x tutorial
> you will find: `spring-boot-starter-web` is now **`spring-boot-starter-webmvc`**, and the
> single `spring-boot-starter-test` has been split into modular per-slice test starters
> (`-data-jpa-test`, `-webmvc-test`, `-validation-test`). Your generated POM already uses
> the new names. When a tutorial's dependency does not resolve, this is usually why.

**Also present:** the same project unzipped in `Downloads/school-management/` (the source of
the copy above) and `Downloads/school-management.zip`. Both are outside the project root and
are left untouched.

**Nothing else in `C:\Users\kushn` is related** — loose Java exercises, `airbnb-clone`
(Next.js), `fanout-engine` (plain Java/Maven), and an Eclipse workspace. None is at risk.

---

## 2. Stack

Chosen versions, all verified as current and mutually compatible.

### Backend

| Component | Version | Why |
|---|---|---|
| Java | **25 (LTS)** | Already installed; LTS; supported by Spring Boot 4.1 |
| Spring Boot | **4.1.1** | Current GA. Verified: supports Java 17–26, Maven 3.6.3+ |
| Spring Framework | 7.0.x | Transitive |
| Spring Security | 7.x | Authentication, authorisation, method security |
| Spring Data JPA / Hibernate | 7.x | ORM; provides `@TenantId` |
| Bean Validation | Jakarta Validation 3.1 | Request validation |
| Flyway | latest | Versioned migrations |
| PostgreSQL driver | 42.7.x | |
| MapStruct | 1.6.x | Compile-time entity to DTO mapping (no reflection, no hand-written boilerplate) |
| springdoc-openapi | 2.x | Live API docs / Swagger UI |
| Testcontainers | 1.20.x | Integration tests against real PostgreSQL |
| JUnit 5 + AssertJ + Mockito | | Testing |

> **Note on Spring Boot 4.** Most tutorials online still target Spring Boot 3.x. Spring Boot
> 3.5 is the final 3.x line and its free support window has closed, so starting a *commercial*
> product there means starting on an unsupported branch. We take 4.1.1 and I explain the
> differences as we hit them — which matches how we are working anyway.

### Frontend

| Component | Version | Why |
|---|---|---|
| React | 19.x | |
| TypeScript | 5.x | Type safety across the API boundary |
| Vite | 7.x | Fast dev server and builds |
| Tailwind CSS | 4.x | Utility-first styling; a consistent design system without CSS sprawl |
| React Router | 7.x | Routing and route guards |
| Axios | 1.x | HTTP client with interceptors for auth and errors |
| TanStack Query | 5.x | Server-state: caching, refetch, loading/error states. Removes most hand-written `useEffect` data plumbing |
| React Hook Form + Zod | | Form state and schema validation mirroring backend rules |
| Recharts | 2.x | Dashboard charts |
| lucide-react | | Icon set (ISC licensed — safe to ship) |
| Vitest + React Testing Library + MSW | | Component and integration tests |

TanStack Query is the one addition beyond your listed stack. It is justified: without it we
hand-roll caching, deduplication, and loading/error state on ~25 screens. It is not a
framework, it does not replace Axios, and it is the standard choice for this job.

### Database

**PostgreSQL 18**, chosen over the installed MySQL because we depend on three things MySQL
does not offer: Row-Level Security (our second isolation layer), partial and expression
indexes, and first-class `jsonb`. Losing RLS would remove a security layer we are
explicitly designing around.

---

## 3. System context

```
                   Browser (React SPA, PWA)
                             |
                        HTTPS / JSON
                             |
                   +---------------------+
                   |   Reverse proxy     |  TLS, security headers, rate limit
                   +---------------------+
                             |
                   +---------------------+
                   | Spring Boot API     |
                   |  Security filters   |
                   |  Controllers        |
                   |  Services           |
                   |  Repositories       |
                   +---------------------+
                       |            |
                  JPA/Hibernate   Ports
                       |            |
                +--------------+  +---------------------------+
                | PostgreSQL   |  | Email / SMS / WhatsApp    |
                | (RLS on)     |  | Storage / Payment gateway |
                +--------------+  +---------------------------+
```

External providers sit behind **ports** (interfaces) defined by our domain, with adapters
per provider. In MVP the notification adapter is a no-op logger; Phase 13 swaps in real
providers with no change to calling code.

---

## 4. Request lifecycle

Worth internalising — it is the spine of every feature we build.

```
1. Browser sends  GET /api/v1/students?page=0   Authorization: Bearer <jwt>
2. Reverse proxy  TLS termination, rate limiting
3. SecurityFilterChain
     a. JwtAuthenticationFilter  - verify signature + expiry, build Authentication
     b. TenantContextFilter      - read schoolId/campusIds from the token,
                                   store in a request-scoped TenantContext
     c. Authorization            - is this endpoint permitted for these authorities?
4. Controller     - binds and validates the request DTO
5. Service        - @Transactional; business rules; the only layer that decides anything
6. Repository     - Spring Data JPA
7. Hibernate      - @TenantId silently appends  AND school_id = :current
8. DataSource     - sets  SET LOCAL app.current_school  for the connection
9. PostgreSQL     - RLS policy independently filters by app.current_school
10. Response      - entity -> DTO via MapStruct -> JSON
```

Steps 7 and 9 are the important ones: **two independent mechanisms** filter by tenant. A
developer who forgets a `WHERE` clause is still protected by the ORM; a bug in the ORM
layer is still caught by the database.

---

## 5. Multi-tenancy (ADR-002, summarised here; full record in section 12)

### The decision

**Shared database, shared schema, `school_id` discriminator — enforced at four layers.**

| Layer | Mechanism | Protects against |
|---|---|---|
| 1. Token | `schoolId` is a signed JWT claim; never taken from a header, query param, or body | Client-side tampering |
| 2. Context | `TenantContext` (request-scoped) populated by a filter; cleared in a `finally` block | Thread-pool leakage between requests |
| 3. ORM | Hibernate `@TenantId` on a mapped superclass — auto-filters every query, auto-populates every insert | A developer forgetting a filter |
| 4. Database | PostgreSQL Row-Level Security policy on every tenant table | A bug anywhere above, or raw SQL |

Plus **layer 5, verification**: an automated test suite that, for every tenant-scoped
endpoint, authenticates as school A and attempts to read and write school B's records,
asserting 404/403. This runs in CI on every commit. Requirement TEN-5 is not "designed" —
it is continuously proven.

### Why not schema-per-tenant (what the reference does)

The reference markets "isolated, dedicated database schemas". It is a real option with real
advantages: total isolation, easy per-tenant backup and restore, no discriminator to forget.

We are not doing it, for reasons specific to our situation:

- **Migrations.** Every Flyway migration must run across N schemas, transactionally and
  consistently. With 1,200 tenants that is an operations problem needing tooling we do not
  have and you are not yet positioned to build.
- **Connection pools.** Hibernate multi-tenancy by schema switches the schema per
  connection. Pool sizing and cache behaviour get considerably harder.
- **Cross-tenant queries.** Our own platform dashboard ("how many active schools, what is
  MRR") becomes a fan-out across N schemas.
- **Learning cost.** You are learning backend development. Schema-per-tenant adds a layer of
  operational complexity on top of everything else you are learning, and that complexity
  buys security we can obtain another way.

**Row-Level Security is the key point.** With RLS, isolation is enforced *by PostgreSQL
itself*, not by application code. Even a raw `SELECT * FROM students` with no `WHERE` clause
returns only the current tenant's rows. That is a genuinely strong guarantee — strong enough
to state to a paying customer honestly.

### Migration path

Because all tenant scoping goes through `TenantContext` and a `TenantAware` mapped
superclass, moving a premium tier to schema-per-tenant later means implementing Hibernate's
`CurrentTenantIdentifierResolver` and `MultiTenantConnectionProvider` — **business code does
not change**. We keep the option without paying for it now.

### Campus scoping

`school_id` is the security boundary; `campus_id` is a scoping dimension *within* it.
Every tenant-scoped table carries both. `CAMPUS_ADMIN` is additionally restricted by
`campus_id` in the service layer. This is a deliberate distinction: a cross-school leak is a
breach, a cross-campus leak within one chain is a permissions bug. They get different
mechanisms because they carry different severity.

---

## 6. Backend package structure

Organised **by feature**, not by technical layer. A package should tell you what the system
*does*, not what Spring annotations it uses. Each feature package holds its own controller,
service, repository, entity, and DTOs, so a feature is one directory and its boundaries are
visible.

```
backend/src/main/java/com/schoolmanagement/
│
├── SchoolManagementApplication.java
│
├── common/                          Cross-cutting, no business logic
│   ├── audit/                       BaseEntity, JPA auditing, AuditLog
│   ├── error/                       ApiError, GlobalExceptionHandler, domain exceptions
│   ├── validation/                  Custom constraint annotations
│   ├── pagination/                  PageResponse<T>, sort parsing
│   └── util/                        Small shared helpers
│
├── config/
│   ├── SecurityConfig.java          SecurityFilterChain, password encoder, CORS
│   ├── JpaConfig.java               Auditing, repositories
│   ├── OpenApiConfig.java
│   └── AsyncConfig.java
│
├── tenant/                          THE heart of the SaaS model
│   ├── TenantContext.java           Request-scoped current school/campus
│   ├── TenantContextFilter.java     Populates it from the authenticated principal
│   ├── TenantAware.java             @MappedSuperclass carrying @TenantId school_id
│   └── TenantConnectionCustomizer   Sets app.current_school for RLS
│
├── security/
│   ├── jwt/                         JwtService, JwtAuthenticationFilter, properties
│   ├── UserPrincipal.java
│   ├── CustomUserDetailsService.java
│   ├── PermissionEvaluator.java
│   └── RateLimiter.java
│
├── platform/                        Our side of the SaaS
│   ├── school/                      School (the tenant), campuses
│   ├── subscription/                Plan, limits, enforcement
│   └── admin/                       Super-admin endpoints
│
├── iam/                             Identity and access
│   ├── user/
│   ├── role/
│   ├── permission/
│   └── auth/                        Login, refresh, logout, me, password reset, invites
│
├── academics/
│   ├── session/                     Academic sessions
│   ├── schoolclass/                 Classes (grades)
│   ├── section/
│   └── subject/
│
├── people/
│   ├── student/
│   ├── guardian/
│   ├── enrollment/                  Student -> section -> session
│   └── staff/
│
├── attendance/
├── fees/
│   ├── feehead/
│   ├── structure/
│   ├── concession/
│   ├── invoice/
│   └── payment/
├── exams/
│   ├── exam/
│   ├── schedule/
│   ├── marks/
│   └── result/
├── timetable/
├── communication/
│   ├── notice/
│   ├── notification/
│   └── channel/                     Ports: EmailSender, SmsSender, WhatsAppSender
├── reports/
└── dashboard/
```

### Layering rules (non-negotiable)

```
Controller  ->  Service  ->  Repository  ->  Database
```

- Controllers: HTTP only. Bind, validate, delegate, map, return. **No business logic, no
  repository access.**
- Services: all business rules and all transaction boundaries. The only layer that decides
  anything.
- Repositories: data access only.
- Entities never cross the HTTP boundary. DTOs in, DTOs out, always.

A feature may call another feature's **service**, never its repository.

---

## 7. Frontend structure

```
frontend/src/
├── main.tsx
├── App.tsx                          Router + providers
│
├── app/
│   ├── router.tsx                   Route tree, lazy loading
│   ├── ProtectedRoute.tsx           Auth + role + permission guards
│   └── queryClient.ts
│
├── api/
│   ├── client.ts                    Axios instance, interceptors, token refresh
│   ├── types.ts                     Shared API types (mirrors backend DTOs)
│   └── endpoints/                   One module per backend feature
│
├── features/                        Mirrors backend feature packages
│   ├── auth/                        { components, hooks, pages, schemas }
│   ├── dashboard/
│   ├── students/
│   ├── staff/
│   ├── academics/
│   ├── attendance/
│   ├── fees/
│   ├── exams/
│   ├── timetable/
│   ├── notices/
│   ├── reports/
│   └── settings/
│
├── components/
│   ├── ui/                          Design-system primitives: Button, Input, Select,
│   │                                Table, Card, Modal, Badge, Toast, Skeleton,
│   │                                EmptyState, ErrorState, Pagination
│   └── layout/                      AppShell, Sidebar, Header, Breadcrumb, PageHeader
│
├── hooks/                           useAuth, usePermission, useDebounce, usePagination
├── lib/                             formatters (date, currency), constants
└── styles/                          Tailwind entry + design tokens
```

**Key principle:** `components/ui` is a small, strict design system built once in Phase 1.
Every feature screen composes those primitives. This is what prevents the "generic admin
dashboard" outcome — consistency comes from shared primitives, not from repeated effort.

---

## 8. Cross-cutting design

### 8.1 Error handling

One `@RestControllerAdvice` produces a single error shape for the entire API (full
specification in `API_DESIGN.md`). Exception to HTTP status mapping:

| Exception | Status |
|---|---|
| `MethodArgumentNotValidException` | 400 with per-field details |
| `BadCredentialsException` | 401 |
| `AccessDeniedException` | 403 |
| `ResourceNotFoundException` | 404 |
| `DuplicateResourceException` | 409 |
| `BusinessRuleException` | 422 |
| `PlanLimitExceededException` | 402 |
| `RateLimitExceededException` | 429 |
| anything else | 500, generic message, full detail logged with a correlation id |

**A 500 never exposes internals to the client.** The client gets a correlation id; the log
gets the stack trace.

### 8.2 Validation, in two tiers

1. **Syntactic** — Bean Validation annotations on request DTOs (`@NotBlank`, `@Email`,
   `@Past`, `@Size`). Rejected at the controller.
2. **Semantic** — business rules in the service (does this section exist in this school?
   is it full? does this admission number already exist?). These need the database and
   therefore cannot live on a DTO.

Frontend Zod schemas mirror tier 1 for instant feedback. **The frontend copy is a
convenience, never the enforcement.**

### 8.3 Auditing

`BaseEntity` supplies `id`, `createdAt`, `createdBy`, `updatedAt`, `updatedBy`, `version`
(optimistic locking). `TenantAware extends BaseEntity` adds `schoolId` with `@TenantId`.

A separate `audit_log` table records security- and money-relevant events: logins, permission
changes, payments, invoice voids, result publication, support-access grants.

### 8.4 Configuration and secrets

`application.yml` holds structure and non-secret defaults. **Every secret is an environment
variable with no default**, so the application fails fast at startup if one is missing —
far better than silently running with a default key.

```yaml
spring:
  datasource:
    url: ${DB_URL}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
  jpa:
    hibernate.ddl-auto: validate      # never 'update', in any profile
app:
  jwt:
    secret: ${JWT_SECRET}             # >= 256-bit, generated, never committed
    access-token-ttl: 15m
    refresh-token-ttl: 7d
  cors:
    allowed-origins: ${CORS_ORIGINS}
```

`.env` is git-ignored from the first commit. `.env.example` is committed with placeholder
values only. A pre-commit secret scan is added in Phase 17.

### 8.5 Profiles

| Profile | Database | Purpose |
|---|---|---|
| `local` | Local PostgreSQL | Development |
| `test` | Testcontainers PostgreSQL | Automated tests against the real engine |
| `prod` | Managed PostgreSQL | Production; stricter CORS, no Swagger UI, full TLS |

---

## 9. Decisions — resolved and outstanding

### 9.1 Resolved (approved 2026-09-19)

| # | Decision | Chosen |
|---|---|---|
| D1 | Frontend timing | **Vertical slices.** Each module ships backend *and* its React UI wired to the real API before the next module starts. Phase 15 becomes cross-cutting polish, not "build the whole UI". See ADR-009 |
| D2 | Project structure | Move `school-management/` to **`backend/`**; flatten the package to **`com.schoolmanagement`** |
| D3 | Tenant isolation depth | **Four layers including PostgreSQL RLS**, plus CI isolation tests. See ADR-002 |
| D4 | Database | PostgreSQL **18.6**, already installed and running |

### 9.2 Outstanding — needed at the start of Phase 1

**The PostgreSQL password.** Auth is `scram-sha-256`, so a password is required and I have
no way to discover it. At Phase 1 I will create `.env` (git-ignored) and `.env.example`
(committed, placeholders only). You put the real value in `.env`; it never enters git.

```
DB_URL=jdbc:postgresql://localhost:5432/school_management
DB_USERNAME=postgres
DB_PASSWORD=<your password>
JWT_SECRET=<generated in Phase 3>
```

I will then verify that the `school_management` database exists and create it if it does
not — you will not be asked to create tables by hand. Flyway owns the schema.

**Docker is not installed.** This affects one thing only: Testcontainers, which runs
integration tests against a real PostgreSQL in a container. Options when we reach Phase 16:
install Docker Desktop, or point integration tests at a local
`school_management_test` database. The second needs no new software and is the default
unless you say otherwise. Development itself does not need Docker at all.

---

## 10. Repository layout

```
school-management-saas/
├── .gitignore
├── .env.example
├── README.md
├── docker-compose.yml               PostgreSQL (+ pgAdmin) for those who want it
├── docs/
│   ├── REFERENCE_ANALYSIS.md
│   ├── PRODUCT_REQUIREMENTS.md
│   ├── ARCHITECTURE.md
│   ├── DATABASE_DESIGN.md
│   ├── API_DESIGN.md
│   └── IMPLEMENTATION_PLAN.md
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/schoolmanagement/...
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── application-local.yml
│       │   └── db/migration/        Flyway: V1__..., V2__...
│       └── test/java/com/schoolmanagement/...
└── frontend/
    ├── package.json
    ├── vite.config.ts
    ├── tsconfig.json
    ├── tailwind.config.ts
    └── src/...
```

Backend and frontend stay in **one repository** (a monorepo). They version together, share
API contracts, and are developed by one person — separate repositories would only add
coordination overhead.

---

## 11. Security architecture summary

| Threat | Control |
|---|---|
| Cross-tenant data access | 4 layers + CI-enforced isolation tests (section 5) |
| Broken access control | Deny-by-default; `@PreAuthorize` with explicit permissions on every endpoint |
| IDOR | Tenant-filtered lookups; a foreign id yields 404, not another school's data |
| SQL injection | JPA / parameterised queries exclusively |
| Weak passwords | BCrypt cost 12+, min length, denylist |
| Credential stuffing | Per-account and per-IP rate limiting, lockout |
| Token theft | Short-lived access tokens, rotating refresh tokens, server-side revocation |
| Secrets in code | Env vars only, no defaults, git-ignored `.env`, CI secret scanning |
| CORS misconfiguration | Explicit allowlist per environment; never `*` |
| XSS | React escaping by default; CSP header; no `dangerouslySetInnerHTML` |
| Mass assignment | Explicit DTOs; unknown JSON fields rejected |
| Info leakage via errors | Uniform error envelope; details logged, not returned |
| Vulnerable dependencies | CI scanning (Phase 17) |
| Insider access | Super-admin data access requires an explicit, time-boxed, audited grant |

---

## 12. Architecture decision records

### ADR-001 — Monorepo
**Decision:** backend and frontend in one repository.
**Rationale:** single developer, shared API contract, atomic cross-stack commits.
**Consequence:** CI must build both; paths must be scoped per job.

### ADR-002 — Shared-schema multi-tenancy with defence in depth
**Decision:** shared schema, `school_id` discriminator, enforced at token, context, ORM,
and database (RLS) layers, verified by automated isolation tests.
**Rationale:** see section 5. RLS gives database-enforced isolation without the migration
and pooling complexity of schema-per-tenant.
**Consequence:** every tenant table needs `school_id`, an index on it, and an RLS policy.
Migration to schema-per-tenant remains available without changing business code.
**Rejected:** schema-per-tenant (operational cost), database-per-tenant (worse), no
isolation beyond application filtering (unacceptable).

### ADR-003 — PostgreSQL over the installed MySQL
**Decision:** PostgreSQL 18.
**Rationale:** Row-Level Security is load-bearing in ADR-002 and MySQL has no equivalent.
Also partial indexes, expression indexes, stronger `jsonb`.
**Consequence:** PostgreSQL must be installed (section 9.1).

### ADR-004 — Spring Boot 4.1.1 on Java 25
**Decision:** current GA rather than the 3.5 line.
**Rationale:** 3.5 is the final 3.x branch and its free support has ended; shipping a
commercial product on an unsupported branch is a poor start. Verified: Boot 4.1.1 supports
Java 17–26 and Maven 3.6.3+, both satisfied here.
**Consequence:** fewer matching online tutorials; concepts are explained directly instead.

### ADR-005 — JWT with rotating refresh tokens
**Decision:** stateless 15-minute access token; opaque 7-day refresh token stored hashed in
the database, rotated on each use, revocable.
**Rationale:** stateless access tokens scale and keep the API simple; a server-side refresh
token restores the revocation that pure JWT lacks. Rotation detects token theft.
**Consequence:** a `refresh_tokens` table and a cleanup job.
**Rejected:** server-side sessions (harder to scale, awkward for a future mobile app);
long-lived JWTs (unrevocable — unacceptable when money is involved).

### ADR-006 — DTOs at the boundary, MapStruct for mapping
**Decision:** entities never serialised; MapStruct generates mappers at compile time.
**Rationale:** prevents accidental exposure of internal fields and lazy-loading surprises;
MapStruct is compile-time, so mapping errors are build errors.
**Consequence:** more classes. Worth it — this is the single most common source of
accidental data leakage in Spring applications.

### ADR-007 — Flyway, with `ddl-auto: validate` everywhere
**Decision:** all schema changes are versioned migrations. Hibernate never alters the schema.
**Rationale:** `ddl-auto: update` is unpredictable, unreviewable, and silently destructive.
A commercial product needs a reviewable, repeatable, reversible schema history.
**Consequence:** every schema change is a migration file. `validate` catches drift at startup.

### ADR-009 — Vertical slices rather than backend-first
**Decision:** each module phase delivers backend *and* its React screens against the live
API before the next phase starts. Phase 15 becomes cross-cutting frontend work, not
"build the UI".
**Rationale:** building all backend first risks an API shaped by guesses about the UI, then
reworked once screens are written. Vertical slices surface that mismatch immediately, and
guarantee no module is ever backed by mock data. There is a working, demonstrable product at
every phase boundary.
**Consequence:** context-switching between Java and TypeScript within a phase; "all backend
done" arrives later. Accepted.
**Rejected:** backend-first through Phase 14 (late UI, rework risk); hybrid (still batches
most module UIs).

### ADR-010 — Five roles now, permission-driven for the rest
**Decision:** implement `SUPER_ADMIN`, `SCHOOL_ADMIN`, `TEACHER`, `ACCOUNTANT`, `STAFF`.
`PARENT` and `STUDENT` are deferred with the portal work.
**Rationale:** these five cover the staff-facing product, which is the core. Parent and
student access is read-mostly and depends on modules that do not exist yet.
**Consequence:** because authorisation is **permission-based rather than role-enum based**,
adding a role later is a data change (a row in `roles` plus its permissions), not a code
change. `CAMPUS_ADMIN` can be added the same way if multi-campus chains need it.

### ADR-008 — TanStack Query for server state
**Decision:** adopt it, beyond the originally listed stack.
**Rationale:** ~25 data-driven screens each needing caching, deduplication, refetch, and
loading/error handling. Hand-rolling that is a large amount of repetitive, bug-prone code.
**Consequence:** one dependency and a concept to learn; substantially less code overall.
