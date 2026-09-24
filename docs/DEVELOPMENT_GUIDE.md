# Development Guide

**Status:** Phase 7 complete — everything below is built and verified
**Last updated:** 2026-09-20

> Every command in this guide has been run on this machine and works. Where something is
> not yet implemented, it says so explicitly rather than being quietly omitted.

---

## 0. Spring Boot 4 differences that cost real time

Spring Boot 4 is recent, and almost every tutorial online targets 3.x. These four
differences were each hit and fixed during Phase 1. They are listed first because they
cause confusing failures rather than clear ones.

| Change | Symptom | Fix |
|---|---|---|
| **Flyway autoconfig moved to its own module** | Migrations never run, with **no log output whatsoever** | Add `org.springframework.boot:spring-boot-flyway` alongside `flyway-core`. `flyway-core` alone wires up nothing |
| **Jackson 3** (`tools.jackson.*`) replaces Jackson 2 (`com.fasterxml.jackson.*`) for HTTP | Code compiles, but `instanceof` checks against Jackson exceptions never match — Jackson 2 is still on the classpath transitively | Import from `tools.jackson.databind.*`. Annotations stay at `com.fasterxml.jackson.annotation.*` |
| **Test slices moved package** | `package org.springframework.boot.test.autoconfigure.web.servlet does not exist` | `@WebMvcTest` is now `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` |
| **`HttpStatus.UNPROCESSABLE_ENTITY` deprecated** | Deprecation warning | Use `UNPROCESSABLE_CONTENT` (same 422, RFC 9110 naming) |
| **`@AutoConfigureTestDatabase` moved** | `cannot find symbol` | Now `org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase` |
| **`@DataJpaTest` moved** | `cannot find symbol` | Now `org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest` |
| **`@AutoConfigureMockMvc` moved** | `cannot find symbol` | Now `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc` |
| **`@MockBean` removed** | `cannot find symbol` | Use `org.springframework.test.context.bean.override.mockito.MockitoBean` |

Also: starters are renamed and split. `spring-boot-starter-web` is now
`spring-boot-starter-webmvc`, and `spring-boot-starter-test` is split into per-slice
starters (`-webmvc-test`, `-data-jpa-test`, `-validation-test`).

**General rule:** in Boot 4, adding a library is not enough. Each integration's
auto-configuration lives in its own `spring-boot-<name>` module. If something silently does
nothing, check whether its autoconfig module is on the classpath.

---

## 1. Prerequisites

Everything here is already installed and verified on this machine.

| Tool | Required | Installed | Notes |
|---|---|---|---|
| JDK | 17+ | **25.0.2 LTS** (Temurin) | Spring Boot 4.1 supports 17–26 |
| Maven | 3.6.3+ | **3.9.12** | The `mvnw` wrapper pins 3.9.16 |
| Node.js | 20+ | **24.21.0** | |
| npm | — | **11.19.0** | |
| PostgreSQL | 15+ | **18.6** | Service `postgresql-x64-18`, port 5432 |
| Git | — | **2.55.0** | |
| Docker | optional | not installed | Only needed for Testcontainers (Phase 16) |

### PostgreSQL is not on PATH

The installer did not add it. Either call it by full path:

```bash
"/c/Program Files/PostgreSQL/18/bin/psql.exe" -U postgres -h localhost
```

or add `C:\Program Files\PostgreSQL\18\bin` to your PATH, which is worth doing once:

```powershell
[Environment]::SetEnvironmentVariable(
  "Path",
  [Environment]::GetEnvironmentVariable("Path","User") + ";C:\Program Files\PostgreSQL\18\bin",
  "User")
```

Restart your terminal afterwards.

---

## 2. First-time setup

```bash
git clone <repo-url>
cd school-management-saas

cp .env.example .env      # then edit .env with your real values
```

`.env` is git-ignored and must never be committed. `.env.example` holds placeholders only.

```
DB_URL=jdbc:postgresql://localhost:5432/school_management
DB_USERNAME=postgres
DB_PASSWORD=your_password_here
JWT_SECRET=generate_a_256_bit_secret
CORS_ORIGINS=http://localhost:5173
```

Generate a JWT secret (never reuse the example one):

```bash
openssl rand -base64 48
```

### Databases

Two are used: `school_management` for development, and `school_management_test` for
automated tests, so tests never touch your development data.

The `school_management` database is expected to exist. To check:

```bash
"/c/Program Files/PostgreSQL/18/bin/psql.exe" -U postgres -h localhost -lqt | grep school_management
```

If it is missing:

```bash
"/c/Program Files/PostgreSQL/18/bin/createdb.exe" -U postgres -h localhost school_management
"/c/Program Files/PostgreSQL/18/bin/createdb.exe" -U postgres -h localhost school_management_test
```

Repository tests run against **real PostgreSQL**, not an in-memory database. An embedded
database would not enforce our CHECK constraints, would not have `JSONB` or
`gen_random_uuid()`, and has no row-level security — so a test passing against it would
prove very little about production.

**You never create tables by hand.** Flyway owns the schema and runs automatically on
application startup.

---

## 3. Running the application

### Backend

```bash
cd backend
./mvnw spring-boot:run
```

Serves on `http://localhost:8080`.

| URL | Purpose |
|---|---|
| `http://localhost:8080/actuator/health` | Health check |
| `http://localhost:8080/swagger-ui.html` | API docs (`local` profile only) |

### Frontend

```bash
cd frontend
npm install     # first time only
npm run dev
```

Serves on `http://localhost:5173` and proxies API calls to port 8080.

Run both at once, in two terminals. The frontend needs the backend running.

---

## 4. Project layout

```
school-management-saas/
├── .env                     git-ignored, your real secrets
├── .env.example             committed, placeholders only
├── .gitignore
├── README.md
├── docker-compose.yml       PostgreSQL for CI; not needed locally
├── docs/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/schoolmanagement/
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/migration/          V1__..., V2__...
│       └── test/java/com/schoolmanagement/
└── frontend/
    ├── package.json
    └── src/
```

Full package and folder breakdown is in `ARCHITECTURE.md` sections 6 and 7.

---

## 5. Coding conventions

### Backend

**Layering is non-negotiable:**

```
Controller  ->  Service  ->  Repository  ->  Database
```

- Controllers handle HTTP only: bind, validate, delegate, map, return.
  **No business logic. No repository calls.**
- Services hold all business rules and own the `@Transactional` boundary.
- Repositories do data access only.
- A feature may call another feature's **service**, never its repository.

**Entities never leave the service layer.** DTOs in, DTOs out, always. This is the single
most common cause of accidental data exposure in Spring applications, and a DTO boundary
prevents it structurally rather than by vigilance.

**JPA relationships:** unidirectional `@ManyToOne` by default. Add a bidirectional
`@OneToMany` only with a concrete reason. Because DTOs sit at the boundary, the
Jackson infinite-recursion and lazy-initialisation problems cannot reach the client.

| Concern | Rule |
|---|---|
| Naming | `StudentController`, `StudentService`, `StudentRepository`, `StudentRequest`, `StudentResponse` |
| Money | `BigDecimal` always. **Never `double` or `float`** |
| Dates | `LocalDate` for calendar dates, `Instant`/`OffsetDateTime` for instants |
| Nulls | `Optional` for return values that may be absent; never as a parameter or field |
| Enums | Persist with `@Enumerated(EnumType.STRING)` — never `ORDINAL`, which breaks if the order changes |
| Constants | No magic numbers or strings in business logic |
| Logging | SLF4J. **Never log passwords, tokens, or full request bodies** |
| Lombok | `@Getter`, `@Setter`, `@Builder` freely. Avoid `@Data` on entities — it generates `equals`/`hashCode` over all fields, which breaks with JPA proxies |

### Frontend

| Concern | Rule |
|---|---|
| Components | PascalCase files, one component per file |
| Hooks | `useSomething`, in `hooks/` or the feature folder |
| Server state | **TanStack Query.** Do not hand-roll `useEffect` + `useState` fetching |
| Client state | `useState` / context. No global store unless one is genuinely needed |
| Forms | React Hook Form + Zod, with the Zod schema mirroring the backend rules. **Not yet installed** — added in Phase 3 with the first real form (login) |
| Styling | Tailwind utilities + the shared primitives. No ad-hoc CSS files |
| Types | No `any`. Derive API types from the shared `api/types.ts` |
| Reuse | Before writing a component, check `components/ui`. Do not duplicate |

**Every data screen implements four states:** loading (skeleton), empty (with a call to
action), error (with retry), and populated. A screen missing one of these is incomplete.

**Confirming and reporting (Phase 15).** `window.confirm` and `window.alert` are not used.
They cannot be styled or translated, they block the main thread, and a component test cannot
see them.

| Need | Use |
|---|---|
| Ask before something destructive | `useConfirm()` — `if (!(await confirm({ title, tone: 'danger' }))) return` |
| Report a failure with no obvious home | `useToast().error(...)` |
| Acknowledge something that worked | `useToast().success(...)` |
| Report a failure about one thing on screen | An inline banner, next to that thing |

The last row is a real distinction: an error tied to a specific row or form belongs beside it,
where it stays until dealt with. A toast disappears before someone has finished reading it.

**Focus rings are global.** `index.css` rings every `:focus-visible` element in the base
layer. Do not add `focus-visible:` utilities to individual controls — utilities sit above the
base layer, so you get a second indicator drawn around the first. To change the ring's colour
for a state, override the ring (`focus-visible:ring-danger-500`), as `Input` does for an
invalid field.

**Bare controls use `fieldStyles`.** `Input` covers a labelled field with hint and error text.
For a control without that scaffolding — a month picker in a filter bar — import `fieldStyles`
rather than writing the class string again. Fourteen screens had their own copy before
Phase 15 collapsed them.

**Routes are lazy.** Pages are loaded on demand through the `page()` helper in `router.tsx`.
A new route needs no Suspense of its own: `AppShell` supplies one boundary for all of them,
along with the error boundary. Anything rendered *outside* the shell needs its own.

---

## 6. Database migrations

Flyway owns the schema. Hibernate never alters it — `ddl-auto` is `validate` in every profile.

**Adding a change:**

1. Create `backend/src/main/resources/db/migration/V<next>__short_description.sql`.
2. Write forward-only SQL.
3. Add or update the matching JPA entity.
4. Restart the application — Flyway applies it, then Hibernate `validate` proves the entity
   and schema agree. A mismatch fails startup loudly, which is exactly what you want.

**Rules:**

- **Never edit a migration that has already been applied.** Flyway checksums them; editing
  one breaks every environment that ran it. Write a new migration instead.
- Every table carrying `school_id` needs an index on it **and** an RLS policy.
- Every foreign key used in a filter needs an index — PostgreSQL does not create one for you.

```sql
-- V7__attendance.sql
CREATE TABLE attendance_records (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    school_id   BIGINT NOT NULL REFERENCES schools(id),
    student_id  BIGINT NOT NULL REFERENCES students(id),
    ...
    CONSTRAINT uq_attendance_student_date UNIQUE (school_id, student_id, attendance_date)
);

CREATE INDEX idx_attendance_school ON attendance_records(school_id);

ALTER TABLE attendance_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE attendance_records FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON attendance_records
  USING      (school_id = current_setting('app.current_school')::BIGINT)
  WITH CHECK (school_id = current_setting('app.current_school')::BIGINT);
```

---

## 7. Adding a feature — the checklist

Using "Students" as the worked example. Every module follows this order.

| # | Step | File |
|---|---|---|
| 1 | Migration | `db/migration/V6__people.sql` |
| 2 | Entity | `people/student/Student.java` — extends `TenantAware` |
| 3 | Repository | `people/student/StudentRepository.java` |
| 4 | DTOs | `StudentRequest.java`, `StudentResponse.java` with Bean Validation |
| 5 | Mapper | `StudentMapper.java` (MapStruct) |
| 6 | Service | `StudentService.java` — business rules, `@Transactional` |
| 7 | Controller | `StudentController.java` — `@PreAuthorize` on every method |
| 8 | Tests | Service unit test, repository test, controller test, **tenant-isolation test** |
| 9 | Run and verify | `mvn test`, then real HTTP calls |
| 10 | API client | `frontend/src/api/endpoints/students.ts` |
| 11 | Screens | `frontend/src/features/students/` |
| 12 | Verify in browser | All four states, responsive, permissions |
| 13 | Docs | Update `API_DESIGN.md` and `DATABASE_DESIGN.md` |
| 14 | Commit | |

**Never skip step 8.** A new endpoint without a tenant-isolation test is how a leak ships.

---

## 8. Testing

```bash
cd backend
./mvnw test                                   # everything
./mvnw test -Dtest=StudentServiceTest         # one class
./mvnw test -Dtest=StudentServiceTest#shouldRejectDuplicateAdmissionNumber
```

```bash
cd frontend
npm test
npm run test:coverage
```

| Type | Annotation | Tests |
|---|---|---|
| Unit | none | Business logic, mocked dependencies |
| Repository | `@DataJpaTest` | Queries and database constraints |
| Controller | `@WebMvcTest` | Status codes, validation, serialisation |
| Integration | `@SpringBootTest` | Full flow including security |
| Isolation | `@SpringBootTest` | School A attempting to reach School B |

We aim for meaningful coverage of services and security, **not a coverage percentage**.
A high percentage with no tenant-isolation test is worse than useless — it is misleading.

---

## 9. Troubleshooting

### `Failed to configure a DataSource: 'url' attribute is not specified`

The current state of the untouched Initializr project. JPA is on the classpath with no
datasource configured. Fixed in Phase 1 by adding `application.yml` and `.env`.

### `FATAL: password authentication failed for user "postgres"`

`pg_hba.conf` uses `scram-sha-256`, so a correct password is required. Check `DB_PASSWORD`
in `.env`. Verify independently:

```bash
"/c/Program Files/PostgreSQL/18/bin/psql.exe" -U postgres -h localhost -c "SELECT 1"
```

### `Connection refused` on port 5432

```powershell
Get-Service postgresql-x64-18
Start-Service postgresql-x64-18
```

### `Schema-validation: missing table [x]`

Hibernate `validate` found a mismatch. Either the migration did not run or the entity and
schema disagree. Check `flyway_schema_history` and the startup log. **Do not "fix" this by
setting `ddl-auto: update`** — that hides the problem and will corrupt the schema later.

### `Migration checksum mismatch`

An already-applied migration was edited. Revert the edit and write a new migration. If it is
a local-only database you can drop and recreate it, but never do that anywhere shared.

### Frontend gets CORS errors

Check `CORS_ORIGINS` in `.env` includes `http://localhost:5173`, and that the backend
restarted after the change.

### `401` on every request after some minutes

Access tokens live 15 minutes. The Axios interceptor should refresh automatically; if it is
not, check that the refresh token is stored and the refresh endpoint is reachable.

### Tests fail with "no Docker"

Testcontainers needs Docker, which is not installed. Phase 16 defaults to a local
`school_management_test` database instead.

---

## 9b. Tenancy rules — read before adding any table

Every business table from Phase 6 onwards belongs to a school, and there are four
non-negotiable steps. Miss any one and the isolation is weaker than it looks.

1. The entity extends **`TenantAware`**, not `BaseEntity`.
2. The migration gives it `school_id BIGINT NOT NULL REFERENCES schools(id)`.
3. The migration adds `CREATE INDEX ... (school_id)` — it appears in every query.
4. The migration enables RLS, **`FORCE`** RLS, and creates the `tenant_isolation` policy.

`TenantIsolationTest.everyTenantTableIsProtected` fails the build if step 4 is missed,
naming the table.

| Trap | Why it bites |
|---|---|
| Connecting as a superuser | Superusers and `BYPASSRLS` roles **ignore every policy**. The app must use `DB_APP_USERNAME`; a test asserts this |
| Forgetting `FORCE ROW LEVEL SECURITY` | Without it the table *owner* is exempt from its own policies |
| Using `SET` instead of `set_config(..., true)` | Session-scoped settings survive into the next request that borrows the pooled connection — a cross-tenant leak caused by one boolean |
| Changing tenant mid-transaction | Hibernate reads the tenant when the **Session opens**. Set the context *before* the transaction starts |
| Not clearing the ThreadLocal | Servlet threads are pooled; a leftover value is inherited by the next request |
| Treating "no tenant" as "all tenants" | Fail **closed**: `NO_TENANT` is `-1`, which matches nothing |
| `Specification.allOf(null, ...)` | Rejects a null element outright rather than skipping it. Strip nulls before combining |
| `findAll()` to build a lookup map | Loads every row in the tenant. Use an `IN (:ids)` query for a page |
| `Optional<T>` from a query that is unique **per tenant** | Throws `NonUniqueResultException` across tenants. Return a `List` when the uniqueness is scoped |
| Tests reusing fixed emails or codes | They pass once, then fail on the second run. Suffix fixtures per run |
| `BigDecimal` in a response DTO | Jackson writes a JSON number, which is a double downstream. Annotate `@JsonFormat(shape = STRING)` |

### Creating the application role

```bash
psql -U postgres -d school_management
CREATE ROLE school_app LOGIN PASSWORD '<generated>';
-- Privileges are granted by migration V5.
```

Repeat for `school_management_test`. Put the password in `.env` as `DB_APP_PASSWORD`.

---

## 9a. Traps that cost real time in Phase 3

| Symptom | Cause | Fix |
|---|---|---|
| `NullPointerException: this.logger is null` when Tomcat starts a filter | `@Transactional` on a Filter makes Spring build a CGLIB proxy, and CGLIB skips constructors, so inline-initialised superclass fields are null | Never annotate a Filter as transactional. Put the work in a service the filter calls |
| A revoked session is still usable after theft detection | The revocation ran, then an exception was thrown, and `@Transactional` rolled the revocation back | Commit it in `REQUIRES_NEW` on a **separate bean** — self-invocation bypasses the proxy and the annotation is ignored |
| JWT key shorter than the value in `.env` | `openssl rand -base64` wraps its output; a stray `
` reaches `.env`, and Java's properties parser treats `
` as end of line | Strip `
` and `
` when generating. Log the key LENGTH at startup so truncation is visible |
| `@WebMvcTest` context fails once Spring Security is added | The slice instantiates `Filter` beans but not the `@Service` beans they depend on | Add `@MockitoBean` for the collaborators and `@AutoConfigureMockMvc(addFilters = false)`; scope the slice with `@WebMvcTest(controllers = ...)` |
| Entity UUID is null right after save | A DB `DEFAULT` with `insertable = false` is not populated until the row is re-read | Generate the UUID in Java so it exists as soon as the object does |

---

## 9c. Production deployment safety

Audited 2026-09-20. Two gaps were found and closed; both are covered below.

**The production profile must be set explicitly.**

```bash
SPRING_PROFILES_ACTIVE=prod java -jar school-management.jar
```

Configuration no longer defaults to `local`. A deployment that omits the
variable falls back to `default`, which carries no bootstrap account, no
Swagger, no debug logging and no relaxed health details. Misconfiguration
fails safe rather than falling back to the most permissive setting.
`mvn spring-boot:run` still activates `local`, via the Maven plugin.

**What writes data at startup, in any environment:**

| Source | Writes | Guard |
|---|---|---|
| Flyway `V1`–`V7` | Plans, permissions, system roles — product reference data | Runs everywhere; contains no synthetic records |
| `PlatformAdminBootstrap` | One platform admin | `@Profile("local")` **and** `BOOTSTRAP_ADMIN_*` set **and** no platform user exists |
| Anything else | Nothing | There is no `data.sql`, no `import.sql`, no other runner |

**Never do these:**

- Do not put a profile config file in `src/main/resources` unless it is meant
  to ship. `application-test.yml` lived there and was packaged into the jar,
  carrying `clean-disabled: false` — Flyway clean drops every table. It now
  lives in `src/test/resources`.
- Do not set `BOOTSTRAP_ADMIN_*` in a production environment. It is inert
  under `prod`, but it should not be there to begin with.
- Do not run `mvn package` without `clean` when checking what ships: stale
  files in `target/classes` are packaged even after the source is removed.

**Synthetic data lives only in the local databases** (`school_management`,
`school_management_test`) on a developer machine. A production instance gets
schools only when a real person completes the public signup form.

---

## 10. Security rules — non-negotiable

1. **Never commit secrets.** `.env` is git-ignored. Check `git status` before committing.
2. **Never hard-code** a database password, JWT secret, or API key — not even temporarily,
   not even "just to test". It ends up in git history, which is forever.
3. **Never log** passwords, tokens, or full request bodies.
4. **Never trust a client-supplied tenant id.** The school comes from the verified JWT and
   nowhere else.
5. **Never return a JPA entity** from a controller.
6. **Never build SQL by string concatenation.**
7. **Every endpoint declares its permission** with `@PreAuthorize`. Deny by default.
8. **Every new tenant-scoped endpoint gets an isolation test** in the same commit.
9. **Never distinguish "unknown account" from "wrong password."** One message for both, or the login endpoint becomes an account-enumeration oracle.
10. **Refresh tokens are stored hashed**, never in plain text, for the same reason passwords are.

If you accidentally commit a secret: rotate it immediately. Removing it from history is not
enough — assume it is compromised the moment it is pushed.

---

## 11. Git workflow

```bash
git checkout -b feat/phase-6-students
# work
./mvnw test && (cd ../frontend && npm test)
git add -A
git status                      # confirm no .env, no target/, no node_modules/
git commit -m "feat(students): add student management module"
git checkout main && git merge feat/phase-6-students
```

Commit format:

```
feat(scope): what changed
fix(scope): what was broken
test(scope): what is now covered
docs: what was documented
chore: tooling or config
refactor(scope): restructure with no behaviour change
```

---

## 12. Useful commands

```bash
# Backend
./mvnw clean install -DskipTests    # full build
./mvnw spring-boot:run              # run
./mvnw dependency:tree              # why is this library here?
./mvnw flyway:info                  # migration status

# Frontend
npm run dev / build / preview / lint / test

# Database
psql -U postgres -h localhost -d school_management
\dt                                  # list tables
\d students                          # describe a table
\du                                  # list roles
SELECT * FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 5;
```

---

## 13. Where to look things up

| Question | Document |
|---|---|
| Why is the system built this way? | `ARCHITECTURE.md` |
| What tables and columns exist? | `DATABASE_DESIGN.md` |
| What endpoints exist, and what do they return? | `API_DESIGN.md` |
| What are we building next? | `IMPLEMENTATION_PLAN.md` |
| What should the product do? | `PRODUCT_REQUIREMENTS.md` |
| What did the reference application do? | `REFERENCE_ANALYSIS.md` |
| How do I run and extend this? | this file |

> **Spring Boot 4 caveat.** Most tutorials online target Spring Boot 3.x. The starter names
> changed: `spring-boot-starter-web` is now **`spring-boot-starter-webmvc`**, and
> `spring-boot-starter-test` has been split into modular per-slice starters. When a
> tutorial's dependency will not resolve, this is usually why.
