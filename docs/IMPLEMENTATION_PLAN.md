# Implementation Plan

**Status:** Phases 1–15 complete, plus the parent/student portal and password reset.
Now working through the India reference-parity steps (section 23): STEP 1, 2A, 2B, 2C,
2E-a (QR staff check-in), 2E-b (staff salary), 2E-c (staff loans) and 2E-d (staff attendance
report) complete; Phase 16 review pass 1 done and findings 1-5 fixed; 2D-a (admin dashboard)
2D-b (six reports, Excel and print on the hub) and 2D-c (day-end cash) complete; 2F-a (exam
printouts) and 2F-b (combined result card) complete; 2G-a (parent alerts by SMS and WhatsApp,
test mode) and 2C-b (online fee payment by UPI through Razorpay, test mode) complete; 2B-b
(bulk admission from an Excel file) complete; Round pictures (photos in the top bar, the
portal and the school's mark), Office polish (staff search, two sign-in doors, the
attendance ring), the Compact dashboard and the Principal/Office clerk roles complete.
The public landing page with its four portal doors and the book-a-demo form (V32) is
complete, and the landing and sign-in pages now carry drawn artwork (inside the app stays plain).
2B-c (admission enquiries, admitted from in one step, V33) and 2B-d (the printable
admission form) are complete. 2F-c (certificates) is on hold (owner, 2026-10-06); the super-admin panel is
specified but deliberately not built (owner, 2026-10-17).
**Last updated:** 2026-10-20


This plan follows the 17-phase structure you specified. It replaces an earlier 21-phase
draft; the phase numbers here are the ones that count, so "START PHASE 1" means
**Backend foundation**.

---

## 1. How we work

One phase at a time. No phase starts until the previous one runs and has been verified.

### Per-phase loop

| Step | Action |
|---|---|
| 1 | Inspect the existing code first |
| 2 | Explain briefly what is being implemented, and why |
| 3 | Design and write the Flyway migration |
| 4 | Implement entity, repository, service, controller |
| 5 | Add validation and error handling |
| 6 | Build and run — fix every compilation and runtime error |
| 7 | Test the APIs (JUnit + real HTTP calls) |
| 8 | Build the React UI for the module, wired to the **real** API |
| 9 | Test end to end in a browser |
| 10 | Update documentation to match what was actually built |
| 11 | Commit |
| 12 | Report what was completed and what remains |

### Standing rules

- **No mock or placeholder data as a final state.** A screen talks to a real endpoint or it is not done.
- **No broken buttons.** A control that exists, works.
- **No TODO presented as complete.** Unfinished work is reported as unfinished.
- **Nothing is claimed to work until it has been run**, with output shown — including failures.
- **Errors get diagnosed, not guessed at.** Read the error, find the cause, fix the cause, re-run, verify.
- **Existing code is read before it is changed.** The project is never wiped and recreated.
- **No duplicate classes**, no unnecessary rewrites of working code, no dependencies without a reason.
- **Secrets never enter git.**

### Vertical slices (decision D1)

Each module phase delivers backend **and** its React screens against the live API before the
next phase begins. You get a working, demonstrable product at every phase boundary, and no
module is ever backed by fake data.

Phase 15 is therefore **cross-cutting frontend work** — shared UX, responsive polish,
accessibility, performance — not "build the UI", which will already exist.

---

## 2. Phase map

| Phase | Name | Backend | Frontend | Est. |
|---|---|---|---|---|
| 0 | Project inspection and architecture | — | — | **done** |
| 1 | Backend foundation | Skeleton, config, error handling | Vite app + design system | **done** |
| 2 | Database foundation | Flyway, `School`, `Plan`, base entities | — | **done** |
| 3 | Authentication and security | JWT, Spring Security, users, roles | Login, protected routes | **done** |
| 4 | Multi-tenancy | 4-layer isolation + RLS + isolation tests | Tenant-aware API client | **done** |
| 5 | School administration | School profile, campuses, sessions, dashboard | App shell, sidebar, dashboard | **done** |
| 6 | Students | Full CRUD + search/filter/paging | Students list, form, detail | **done** |
| 7 | Teachers | Staff + teacher assignments | Teachers screens | **done** |
| 8 | Classes, sections, subjects | Academic structure | Academics screens | 1–2 |
| 9 | Attendance | Idempotent marking, register | Marking UI, register grid | 2 |
| 10 | Fees | Structures, invoices, payments | Fee screens, collection counter | 3–4 |
| 11 | Exams and results | Exams, marks, grading, publish | Marks grid, results | 2–3 |
| 12 | Notices | Notices + in-app notifications | Notices screens, bell | 1 |
| 13 | Timetable | Slots, entries, clash detection | Weekly grid | 1–2 |
| 14 | Reports | Report endpoints + CSV | Report hub | 1–2 |
| 15 | Complete React frontend integration | — | Responsive, a11y, polish, perf | 2 |
| 16 | Testing and security review | Full test suite, OWASP pass | Frontend tests | 2–3 |
| 17 | Production preparation | Deployment, backups, monitoring | Build pipeline | 2 |

Estimates are working sessions, not calendar time. Phases 8 and 10 are most likely to run
long — 8 because everything depends on it, 10 because it is money.

---

## 3. Phase 0 — Project inspection and architecture ✅

**Done.** Findings in `ARCHITECTURE.md` section 1. In summary:

- Toolchain verified by running it: JDK 25.0.2, Maven 3.9.12, Node 24.21.0, Git 2.55.0.
- **PostgreSQL 18.6 installed and running** (service `postgresql-x64-18`, port 5432,
  `scram-sha-256` auth, not on `PATH`). This corrects an earlier draft that reported it absent.
- **An existing Spring Boot project was found and inspected**, not replaced:
  Spring Boot 4.1.1, Java 25, `data-jpa` + `validation` + `webmvc` + `postgresql`.
- `mvn compile` **succeeds**. `mvn spring-boot:run` **fails** with
  `Failed to configure a DataSource` — expected, since no datasource is configured yet.
- Docker is **not** installed; this affects Testcontainers only (Phase 16).
- Decisions D1–D4 approved (see `ARCHITECTURE.md` section 9.1).

**Outstanding before Phase 1:** the PostgreSQL password, supplied via `.env`.

---

## 4. Phase 1 — Backend foundation ✅ COMPLETE

**Verified by running, not by assumption:**

| Check | Result |
|---|---|
| `mvn compile` | Clean |
| `mvn test` | **7/7 passing** (2 system, 5 error-handling) |
| `mvn spring-boot:run` | Starts in ~8 s on the `local` profile |
| `GET /actuator/health` | `UP`, including `db: PostgreSQL` |
| `GET /api/v1/system/info` | Returns live data |
| `GET` unknown endpoint | Correct 404 error envelope |
| Flyway | **V1 applied** to `school_management` on PostgreSQL 18.6 |
| `npm run build` | Clean |
| `npm test` | **4/4 passing** |
| Vite proxy → backend | `HTTP 200` with real JSON |
| `.env` git-ignored | Confirmed; `.env.example` tracked |
| No secrets staged | Confirmed by scanning staged diff |

**Four Spring Boot 4 incompatibilities were found and fixed** — Flyway autoconfig module,
Jackson 3 packages, relocated test slices, and a deprecated `HttpStatus` constant. All are
documented in `DEVELOPMENT_GUIDE.md` section 0.

**Deviation from the original plan:** Spring Security was **not** added in this phase.
Adding the dependency without an authentication design forces a permit-all security chain,
which is a foot-gun if it survives. It is added in Phase 3, where it belongs.

**Migration numbering note:** `V1__enable_extensions.sql` was needed in this phase to prove
the migration pipeline actually runs (an empty `db/migration` folder is not copied into the
build, so Flyway silently did nothing). Platform tables therefore start at `V2` in Phase 2.

### Original scope



**Goal:** a correct, running skeleton on both sides, connected to the real database.

**Concepts covered:** what Maven and the POM actually do; Spring Boot auto-configuration and
why the app failed to start without a datasource; profiles and externalised configuration;
why `ddl-auto: validate` rather than `update`; connection pooling; what Vite does.

**Restructuring (decision D2) — done first, carefully:**

- `git init` at `school-management-saas/`, with a root `.gitignore` before any commit.
- Move `school-management/` to `backend/`.
- Flatten `com.schoolmanagement.schoolmanagement` to `com.schoolmanagement`.
- Clean the Initializr leftovers in `pom.xml` (empty `<name/>`, `<licenses>`, `<developers>`,
  `<scm>` blocks, which produce build warnings).
- Convert `application.properties` to `application.yml` with `local` / `test` / `prod` profiles.

**Backend:**

- Add dependencies: Spring Security, Flyway (`flyway-core` + `flyway-database-postgresql`),
  Lombok, MapStruct, springdoc-openapi.
- Package skeleton per `ARCHITECTURE.md` section 6.
- Datasource wired to `school_management` from environment variables.
- `GlobalExceptionHandler`, `ApiError`, `PageResponse<T>`, `BaseEntity`.
- `/actuator/health`.
- CORS configured for the Vite dev server.

**Frontend:**

- Vite + React 19 + TypeScript + Tailwind, at `frontend/`.
- Design tokens (our own palette, typography, spacing, radii, shadows).
- `components/ui` primitives: Button, Input, Select, Checkbox, Table, Card, Modal, Badge,
  Toast, Skeleton, EmptyState, ErrorState, Pagination.
- Axios instance with interceptors; TanStack Query provider; router skeleton.

**Repository:** `.env.example` (committed, placeholders), `.env` (git-ignored),
`README.md`, `docker-compose.yml` (for CI later — not required to develop).

**Verification — each one run, not assumed:**

- `school_management` database reachable; created if absent.
- `mvn spring-boot:run` starts cleanly and `/actuator/health` returns `UP`.
- `npm run dev` serves a page that successfully calls that endpoint through Axios (CORS working).
- `git status` shows no `.env`, no `target/`, no `node_modules/`.

**Exit criteria:** both applications run; the frontend has made one real HTTP call to the
backend; first commit made.

> The design system built here decides whether the product looks coherent or looks like a
> generic admin template. Worth the time.

---

## 5. Phase 2 — Database foundation ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **36/36 passing** (was 7) |
| Migration `V2__platform_tables.sql` | Applied to `school_management`, schema now at **v2** |
| Tables created | `plans`, `schools`, `number_sequences` |
| Seed data | 4 plans (FREE / STARTER / STANDARD / PREMIUM) |
| Hibernate `validate` | Passes — entities and schema agree |
| Backend startup | UP in 11s, `db: UP` |

**Repository tests run against real PostgreSQL**, not an in-memory substitute
(`@AutoConfigureTestDatabase(replace = NONE)` against a dedicated
`school_management_test` database). An embedded database would not enforce our CHECK
constraints, would not have `JSONB` or `gen_random_uuid()`, and — critically for Phase 4 —
has no row-level security.

**Three problems found and fixed during the phase:**

1. `CHAR(3)` in SQL maps to `bpchar`, but Hibernate expects `varchar` for a `String`.
   `ddl-auto: validate` caught it at startup, which is exactly its job. Changed to
   `VARCHAR(3)` — also better, since `CHAR` pads with trailing spaces.
2. `@DataJpaTest` is a slice and does not load arbitrary `@Configuration` classes, so
   `@EnableJpaAuditing` never activated and every insert failed on a null `created_at`.
   Fixed with an explicit `@Import(JpaConfig.class)`.
3. A test looping over invalid values failed on the second iteration: a constraint
   violation aborts the entire PostgreSQL transaction. Converted to `@ParameterizedTest`
   so each case gets its own transaction.

### Original scope



**Concepts:** relational modelling; primary and foreign keys; constraints as the last line
of defence; indexes, and why PostgreSQL does not index foreign keys automatically;
transactions; what an ORM does and where it surprises you; why migrations beat `ddl-auto`.

**Work:** `V2__platform_tables.sql` (`plans`, `schools`, `number_sequences`);
`BaseEntity` and `TenantAware` mapped superclasses; JPA auditing; `School` and `Plan`
entities and repositories; plan seed data.

**On JPA relationships** (your explicit requirement): relationships are **unidirectional
`@ManyToOne` by default**. A bidirectional `@OneToMany` is added only where a genuine need
exists, and never serialised — DTOs sit at the API boundary, so the infinite-recursion and
lazy-loading problems that plague JPA + Jackson cannot occur.

**Verification:** Flyway runs cleanly on the real `school_management` database; Hibernate
`validate` passes, proving entities and schema agree; a repository test inserts and reads a school.

**Exit criteria:** migrations applied, schema validated, tests passing.

---

## 6. Phase 3 — Authentication and security ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **53/53 passing** (was 36) |
| Migration `V3__iam.sql` | Applied; schema at **v3** |
| Seeded | 40 permissions, 5 system roles |
| Wrong password vs unknown email | **Identical** message and status |
| Tampered / garbage token | 401 |
| No token on protected endpoint | 401 |
| Refresh | Rotates; old token revoked |
| **Replay of a revoked token** | Whole chain revoked (theft response) |
| Account lockout | After 5 failures, correct password also refused |
| Suspended user / suspended school | 403, distinct codes |
| Password change | Old password stops working; sessions revoked |
| `npm run build` / `npm test` | Clean / 4/4 |
| Login through Vite proxy | Works end to end |
| Secrets in logs, source, git history | **Zero occurrences** |

**Two real bugs were found by testing, not by review:**

1. **Token-theft detection did nothing.** On replay of a revoked refresh token the code
   revoked the chain and then threw — and `@Transactional` rolls back on a
   RuntimeException, *undoing the revocation*. The stolen token kept working. Fixed with
   `TokenRevocationService`, which commits in a `REQUIRES_NEW` transaction. It must be a
   separate bean: Spring's transaction proxy is bypassed by self-invocation.
2. **`@Transactional` on the JWT filter broke startup.** It made Spring create a CGLIB
   proxy, and CGLIB skips constructors, leaving `GenericFilterBean.logger` null. Moved the
   transactional work into `AuthenticatedUserLoader`.

**Also found:** the JWT secret was being silently truncated. `openssl rand -base64 64`
wraps its output, and the stray `
` survived into `.env`; Java's properties parser treats
`
` as a line terminator, so Spring read 384 bits instead of 512. Regenerated without
line wrapping. It was above the 256-bit minimum, so nothing errored — only the startup log
revealed it.

**Deliberately deferred:** forgot/reset password needs email delivery, which arrives in
Phase 12. `changePassword` (authenticated) is implemented; `POST /auth/forgot-password` is
not, and is not stubbed.

### Original scope



**Concepts:** authentication versus authorisation; the Spring Security filter chain and why
order matters; `UserDetailsService`; BCrypt and why it is deliberately slow; salting;
JWT structure and what a JWT *cannot* do (be revoked); why refresh tokens exist and why we
rotate them; `@PreAuthorize`; stateless sessions.

**Roles (per your brief):** `SUPER_ADMIN`, `SCHOOL_ADMIN`, `TEACHER`, `ACCOUNTANT`, `STAFF`.
`PARENT` and `STUDENT` are deliberately deferred to the later portal work — but the model is
**role-and-permission based, not role-enum based**, so adding them later is data, not a
code change.

**Work:** `V2__iam.sql`; `User`, `Role`, `Permission`, `RefreshToken`; `JwtService`,
`JwtAuthenticationFilter`, `SecurityConfig`; login, refresh with rotation, logout, me,
forgot/reset password; permission catalogue and system roles seeded; rate limiting and
account lockout; React login page, `ProtectedRoute`, `useAuth`, 401-refresh interceptor.

**Verification — every item an automated test:** valid login returns tokens · invalid login
returns 401 with an identical message for wrong-email and wrong-password · expired token 401 ·
tampered signature 401 · missing token on a protected endpoint 401 · insufficient permission
403 · refresh rotates and revokes the old token · a reused revoked token kills the family ·
lockout after N failures · **password hashes appear in no response and no log**.

**Exit criteria:** all of the above pass; you can log in through the browser and reach a
protected page.

---

## 7. Phase 4 — Multi-tenancy ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **66/66 passing** (was 53) |
| Tenant isolation suite | **13/13**, including raw-SQL bypass attempts |
| Migrations `V4`, `V5` | Applied; schema at **v5** |
| Two schools registered via API | Both `201` |
| A listing campuses | Sees only its own |
| A fetching B's campus by id | **404** (not 403) |
| Raw `SELECT * FROM campuses` as A | Returns only A's rows |
| Raw `INSERT` with B's school_id | **Rejected by policy** |
| Raw `UPDATE` with no WHERE as A | Touched 1 row, B unchanged |
| No tenant set | Returns nothing (fails closed) |
| App role is superuser / BYPASSRLS | **false / false** (asserted by a test) |
| `npm run build` / `npm test` | Clean / 4/4 |
| Registration via Vite proxy | `201` |

**The most important finding: RLS was going to be decorative.** The application connected
as `postgres`, which is a superuser, and **superusers bypass every row-level security
policy**. Every policy would have been silently inert while appearing to work. Fixed by
creating a dedicated non-superuser role (`school_app`) that the application uses, while
Flyway keeps the superuser credentials it needs for DDL. A test now asserts the runtime
role has neither `rolsuper` nor `rolbypassrls`, so this cannot regress unnoticed.

**Second finding: Hibernate resolves the tenant when the Session opens, not per
operation.** School registration is the one flow where the tenant does not exist yet when
the transaction begins, so setting the context part-way through had no effect — the campus
insert was stamped `NO_TENANT` and PostgreSQL rejected it, which is the machinery working
correctly. Registration is therefore two transactions with a compensating delete
(`TenantBootstrap`), so a failure never leaves a half-built tenant.

**Third finding:** `@PreAuthorize` denials were returning **500 instead of 403**, because
method security throws inside the controller and the catch-all `Exception` handler caught
it before Spring Security could. Fixed with explicit handlers.

**Deliberate exemptions from RLS**, documented in `V5__tenant_isolation.sql`: `users`,
`roles`, `permissions` and the join tables. Authentication must find an account *before* a
tenant is known, so a policy keyed on `app.current_school` would make login impossible, and
one with an escape hatch for the auth path would be a hole. These are scoped explicitly in
the service layer instead. This is the weakest point in the tenancy design and is revisited
in Phase 16, when login can be scoped by subdomain.

### Original scope



The phase that makes this a SaaS rather than an application. It gets disproportionate care.

**Concepts:** what a tenant is; isolation strategies and their trade-offs; the discriminator
column; Hibernate `@TenantId`; request-scoped context and why a `ThreadLocal` must be cleared
in a `finally` block; PostgreSQL Row-Level Security; `SET LOCAL` versus `SET` — a distinction
that is a security boundary, not a style choice; defence in depth.

**The four layers (decision D3):**

| Layer | Mechanism | Protects against |
|---|---|---|
| 1 | `schoolId` as a signed JWT claim — never a header, query param, or body field | Client tampering |
| 2 | `TenantContext`, request-scoped, cleared in `finally` | Thread-pool leakage between requests |
| 3 | Hibernate `@TenantId` — auto-filters every query, auto-populates every insert | A developer forgetting a filter |
| 4 | PostgreSQL RLS policy on every tenant table | A bug anywhere above, or raw SQL |

**Work:** `TenantContext`, `TenantContextFilter`, `@TenantId` on `TenantAware`, a connection
customiser issuing `SET LOCAL app.current_school`; `V3__rls_policies.sql` and
`V4__campuses_sessions.sql`; school registration creating school + campus + admin + roles +
defaults in one transaction; plan-limit enforcement.

**Verification — the isolation suite.** Create schools A and B with data in each. Then,
authenticated as A:

- list → sees only A's rows
- fetch B's record by id → **404**
- update B's record → **404**
- delete B's record → **404**
- create a record with B's `schoolId` in the body → ignored or rejected
- **raw SQL with no `WHERE` clause** → returns only A's rows, proving RLS works independently
- a test asserting **every table with a `school_id` column has an RLS policy**

**Exit criteria:** the suite passes and runs on every commit. Requirement TEN-5 is not
"designed" — it is continuously proven.

---

## 8. Phase 5 — School administration ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **83/83 passing** (was 66) |
| `settings` JSONB round-trip | Works with Hibernate 7 + Jackson 3 |
| `PUT /settings/school` | 200; settings persisted |
| Campus beyond plan limit | **402 PLAN_LIMIT_EXCEEDED** |
| Session with end before start | **422 BUSINESS_RULE_VIOLATION** |
| Overlapping sessions | Refused, naming the clash |
| Primary campus / current session | Exactly one, enforced by partial unique indexes |
| Dashboard after profile update | `profileComplete` flips to true |
| `npm run build` / `npm test` | Clean / 4/4 |
| All six routes served | 200 |

**DSH-1 satisfied honestly.** Every dashboard figure is a `COUNT` query scoped to the
caller's tenant. Students and staff do not exist yet, so the dashboard does **not** report
"0 students" — a zero is indistinguishable from real data. Those modules appear as
unavailable setup tasks instead, and a test asserts that.

**The `settings` JSONB column, pending since Phase 2, is now mapped** to a typed
`SchoolSettings` record whose compact constructor applies defaults on read as well as
write, so a document written by an older version gains sensible values rather than handing
the code nulls.

**Also fixed:** `TenantAwareTransactionManager` extends `JpaTransactionManager`, which logs
every begin/commit/close at DEBUG. Since it lives under `com.schoolmanagement`, it
inherited the package DEBUG level and buried real log messages under several lines per
request. Pinned to INFO.

### Original scope



**Concepts:** aggregation queries; projections, and why we do not load entities to count
them; avoiding N+1; designing an endpoint around a screen rather than around a table.

**Work:** school profile and logo; campus CRUD; academic sessions and switching the current
one; `DashboardService` with real aggregate queries; `/dashboard/admin`.
Frontend: `AppShell`, role-filtered `Sidebar`, `Header` with campus and session switchers,
breadcrumbs, KPI cards, charts, loading skeletons, onboarding empty states.

**Verification:** every dashboard number traced to its SQL and checked by hand against seeded
data; two schools show different numbers; response time measured; a `grep` confirms there are
no hardcoded figures anywhere in the screen.

---

## 9. Phase 6 — Students ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **107/107 passing** (was 83) |
| Tenant isolation suite | **17/17**, now covering students and number sequences |
| Migration `V6` | Applied; schema at **v6** |
| Admission numbers | `ALP-2026-000001`, `...000002` — sequential, prefix from school settings |
| Guardian reuse across siblings | Same guardian UUID for both children |
| Cross-tenant student fetch | **404**; School B's list is empty |
| Raw SQL read/write of students across tenants | Blocked by policy |
| Admission before date of birth | **422** |
| Missing required fields | **400** with 5 per-field errors |
| `size=100000` | Capped at 100 |
| Dashboard | `activeStudents: 2`, STUDENTS task now `done` |
| `npm run build` / `npm test` | Clean / 4/4 |

**MapStruct's first real use.** The `unmappedTargetPolicy=ERROR` compiler argument
configured back in Phase 1 is now active, so a forgotten field is a build error. The
"options not recognized by any processor" warning that has appeared since Phase 1
disappeared, exactly as predicted — it was only ever because no `@Mapper` existed yet.

**Enrolment is deliberately absent.** Linking a student to a class and section needs the
academics tables, which arrive in Phase 8. Creating an enrolments table now would mean a
foreign key to a table that does not exist. Class and section filters on the list screen
arrive with it.

**Two problems found by running the code:**

1. `Specification.allOf` **rejects** a null element rather than skipping it, so an absent
   filter threw instead of contributing no predicate. Nulls are now stripped before combining.
2. A Phase 5 test asserting "students are unavailable" correctly went red once students
   shipped. Updated to assert an actually-unbuilt module, plus a new test that students are
   now actionable — so the dashboard's honesty is still enforced.

**Also:** `number_sequences` carried `school_id` since Phase 2 but predated the policy
machinery and was exempted in the coverage test. V6 gives it a policy and the exemption is
removed, so only `users` and `roles` remain exempt (documented in V5).

### Original scope



The template every later module follows.

**Concepts:** the entity–DTO boundary and why entities never reach the client; MapStruct;
JPA relationships, cascade, orphan removal; lazy versus eager and the N+1 trap;
Specifications for dynamic filtering; pagination; soft delete; file upload;
`@Transactional` boundaries.

**Work:** `V6__people.sql`; `Student`, `Guardian`, `StudentGuardian`, `Enrollment`;
repositories with Specifications; `StudentService` (create with auto admission number, list,
search, filter, update, deactivate, guarded delete, guardian linking, enrolment, photo);
DTOs and validation; controller per `API_DESIGN.md` 5.2; students list, form and detail
screens with all four UI states.

**Verification:** full CRUD through the browser against the real API; validation errors render
per-field; pagination and search work against 100+ seeded students; a teacher sees only their
own students; cross-tenant access returns 404; no N+1 (asserted by query count).

---

## 10. Phase 7 — Teachers and staff ✅ COMPLETE

**Verified by running:**

| Check | Result |
|---|---|
| `mvn test` | **129/129 passing** (was 107) |
| Tenant isolation suite | **20/20**, now covering staff and salaries |
| Migration `V7` | Applied; schema at **v7** |
| Employee numbers | `EMP-2026-000001` — sequential |
| Hire with login | Account created atomically, `mustChangePassword` true |
| New teacher signs in | Gets `student:read`, **not** `fee:collect` |
| **Grant `SUPER_ADMIN`** | **400**, rejected at the DTO |
| Resign a teacher | Login **suspended**, sessions revoked, login now 403 |
| Teacher picker after resignation | Correctly empty |
| Cross-tenant staff fetch | **404**; School B sees 0 |
| Raw SQL read of salaries across tenants | Blocked |
| Salary serialisation | `"82500.50"` — string, precision and trailing zero intact |
| List response | Contains **zero** occurrences of `basicSalary` |
| `npm run build` / `npm test` | Clean / 4/4 |

**A real production bug surfaced.** Email is unique *per school*, not globally, so the same
address may legitimately exist at two schools. But `login` looked it up as a single result,
which throws `NonUniqueResultException` — turning a valid login into a **500 for both
people**. The lookup now returns a list and login disambiguates by testing the credential
against each candidate. A regression test covers it. The proper fix is subdomain-scoped
login, still planned for Phase 16.

It only appeared because the staff tests reused fixed email addresses across runs. Those
tests now generate a per-run suffix, so they no longer depend on a clean database.

**Salary was being sent as a JSON number** (`82500.5`), contradicting both
`API_DESIGN.md` and the frontend type. A JSON number is a double in most parsers, so
precision and the trailing zero were lost on the way to a payslip. Now annotated to
serialise as a string.

**Access ends with employment.** Resigning, terminating or suspending someone also
suspends their login and revokes every session. Leaving the account alive until somebody
remembers is precisely how former employees keep access for months.

**Privilege escalation is blocked at two layers:** the DTO pattern rejects any role
outside the grantable set, and the service checks an allow-list before looking the role
up. A school administrator cannot mint a platform operator from a request body.

**`teacher_assignments` is deliberately absent.** An assignment links a teacher to a
section and a subject, and neither exists until Phase 8. It arrives there, and Phase 9
uses it to decide which classes a teacher may mark attendance for.

### Original scope



Mirrors Phase 6: staff records, designations, teacher-to-subject/class/section assignments,
class-teacher designation, and optionally creating a linked login account.
**New concept:** creating a `User` and a `Staff` row atomically in one transaction.

---

## 11. Phase 8 — Classes, sections and subjects — **COMPLETE**

**Concepts:** hierarchical modelling; composite unique constraints; join tables carrying
attributes; referential integrity on delete.

**Delivered:** `V8__academics.sql` (not `V5` as drafted — the migration number moved as
earlier phases landed) creating `school_classes`, `sections`, `subjects`, `class_subjects`,
`enrollments` and `teacher_assignments`, each with an RLS policy. Backend: entities,
repositories, `AcademicStructureService`, `EnrollmentService`, `TeacherAssignmentService`,
three controllers. Frontend: Classes & sections, Subjects, Curriculum, Section roster.

Student enrolment and teacher assignments were both deferred here from earlier phases and are
now built, which is what makes Phase 9 possible at all.

**Why it sits here:** attendance, fees, exams and timetable all depend on it. Built after
students so enrolment is testable against real data, and before the modules that consume it.

### What the database enforces rather than the service

Three rules are constraints, because a check in Java is a race under concurrent requests:

| Rule | Mechanism |
|---|---|
| One enrolment per student per session | `uq_enrollments_student_session` |
| One roll number per section per session | partial unique index, `WHERE roll_number IS NOT NULL` |
| One teacher per subject per section per session | `uq_teacher_assignment_subject_slot` |

The services check them too, so the ordinary case gets a clear message, and translate the
constraint violation when two requests genuinely race.

**Section capacity is deliberately NOT one of these.** "No more than 40 in a section" is a
count across rows, which no unique index can express. Two simultaneous enrolments can both
pass the check and leave a section one over its limit. That is accepted: a register with 41
children is a note for the office, not corruption, and the alternative is locking the section
on every admission.

### A consequence worth remembering

`uq_enrollments_student_session` means a transfer **cannot** be modelled as "close the old
enrolment, open a new one" — the second insert would be rejected. `Enrollment.moveTo()`
mutates the row instead, updating both `section_id` and the denormalised `class_id` together
so the two cannot drift apart. The enrolment id survives a transfer, which is what attendance
and invoices in later phases need.

### Verified

37 new tests in `AcademicsServiceTest`, 4 added to `TenantIsolationTest`; 170 in the suite,
all passing. Verified over live HTTP as well: capacity refusal, duplicate roll number (409),
assigning a subject outside the curriculum (422), deletion guards, transfer keeping one row,
and a second school receiving 404 — never 403 — for every one of School A's academics
resources. A `TEACHER` login was confirmed to hold `academics:read` and to receive 403 on
class creation, teacher assignment and enrolment.

---

## 12. Phase 9 — Attendance — **COMPLETE**

**Concepts:** unique constraints as concurrency control; bulk operations in one transaction;
date handling; pivoting rows into a grid; authorisation that no static permission can express.

**Delivered:** `V9__attendance.sql` (not `V7` as drafted — the numbering moved as earlier
phases landed) creating `attendance_records`, `attendance_settings` and `holidays`, each with
an RLS policy. Backend: `AttendanceService`, `AttendanceCalendarService`,
`AttendanceAuthorizer`, two controllers. Frontend: an overview of outstanding registers, a
phone-first marking screen and the monthly grid.

### Idempotence is a constraint, not a code path

`uq_attendance_student_date (school_id, student_id, attendance_date)` is what makes ATT-3
true. The service loads the day's existing rows in one query and updates them in place, but
the guarantee comes from the database: two teachers submitting the same register at the same
instant cannot produce two rows.

The constraint is scoped to the **student and date, not the section**. A student has one
attendance state per day; including `section_id` would let a mid-year transfer produce two
contradictory rows for the same morning.

> The plan originally said "upsert (`ON CONFLICT`)". The implementation uses a load-then-branch
> through JPA instead, because it also has to report created-versus-updated counts and enforce
> the enrolment check per student. `ON CONFLICT` would have been a raw-SQL path bypassing the
> entity lifecycle for no benefit the constraint was not already providing.

### ATT-9 needed a second authorisation layer

Every teacher holds `attendance:mark`, so `@PreAuthorize` establishes only that the caller
marks attendance *somewhere*. `AttendanceAuthorizer` decides whether they may mark **this**
section: administrators (identified by `academics:manage`, not by role name, so a custom
"Head Teacher" role still works) pass; otherwise the caller must be the section's class
teacher or hold a `teacher_assignments` row for it. This is exactly what that table was built
for in Phase 8.

### The percentage is weighted, and EXCUSED is neutral

A half day counts 0.5. `EXCUSED` is excluded from **both** numerator and denominator, so
authorised leave neither rewards nor punishes — counting it in the denominator would drag down
the percentage of a child who was granted leave, which is the unfairness the status exists to
prevent.

### Working days are configuration

A Friday–Saturday weekend is normal in much of the target market, so the working week is a
`SMALLINT[]` of ISO weekday numbers per school, defaulting to Monday–Saturday. A hardcoded
Saturday–Sunday assumption would have been wrong out of the box for a large share of customers.

**Verified:** 37 new tests in `AttendanceServiceTest`, 4 added to `TenantIsolationTest`; 211
in the suite, all passing. Over live HTTP: submitting the same register three times left
exactly 3 rows for 3 students (checked directly in PostgreSQL); future dates, Sundays,
holidays and foreign students all refused; an unassigned teacher got 403 on both read and
write, became able to mark once made class teacher, and was still refused the holiday
override; a second school received 404 — never 403 — on every attendance resource.

---

## 13. Phase 10 — Fees

The most commercially important and least forgiving phase.

**Concepts:** `BigDecimal` and why `double` is disqualified for money; monetary rounding;
idempotent bulk operations; transaction isolation; optimistic versus pessimistic locking;
compensating entries instead of deletion; sequence generation under concurrency; the
allocation pattern.

**Work:** `V8__fees.sql`; fee heads, structures, concessions; idempotent bulk invoice
generation; invoice numbering via `number_sequences`; payment recording with allocations and
receipt numbering; partial payments; reversals as compensating records; defaulters with
ageing; expenses; a fee-collection screen designed for counter speed.

**Verification:** arithmetic checked to the paisa across partial payments; re-running
generation produces zero duplicates; concurrent payments produce no duplicate receipt numbers;
a reversal leaves both records and a correct balance; over-allocation rejected; every
financial mutation appears in the audit log.

> This phase gets the heaviest test coverage in the project. A fee bug is not a defect,
> it is a lost customer.

### Phase 10 — **COMPLETE**

**Delivered:** `V10__fees.sql` creating `fee_heads`, `fee_structures`, `fee_structure_items`,
`student_concessions`, `invoices`, `invoice_items`, `payments`, `payment_allocations` and
`expenses`, each with an RLS policy. Backend: `FeeSetupService`, `InvoiceService`,
`PaymentService`, `ExpenseService`, `FinanceReportService`, two controllers. Frontend: the
fee counter, the billing run, the aged defaulters report, and the ledger overview.

**Assumption A5 was confirmed at the start of this phase: a simple income/expense ledger, not
double-entry.** There is no chart of accounts and no journal. A posting layer can be added on
top later without rewriting billing, which is why this was the cheap direction to be wrong in.
Online payment stays deferred (FEE-16, assumption A9); `ONLINE` and `WALLET` exist in the
method enum as placeholders only.

#### Idempotent generation is a constraint, not a code path

`uq_invoices_student_period (school_id, student_id, session_id, billing_period)` is what makes
FEE-5 true. Generation additionally loads the set of already-invoiced students in one query and
skips them, so a re-run does almost no work — but the constraint is the guarantee, and the fast
path is only the efficient route to it.

#### Derived totals are verified by the database

`net = gross - discount + fine` and `balance = net - paid` are CHECK constraints, not
conventions. Arithmetic that drifts fails at the INSERT rather than storing a balance a parent
later disputes. Discounts are applied **per line**, so the invoice a parent reads adds up:
applying a percentage to the total would round once and leave the lines failing to reconcile
with the footer.

#### Payments are signed, and reversals are rows

A reversal (FEE-12) is a new payment carrying the negative amount with mirror-image
allocations. `SUM(amount)` over a student is therefore their true net payment. A CHECK
constraint ties the sign to `reversal_of_id`, and `uq_payments_reversal` makes a double refund
impossible even under a race.

> **A bug this design caused, and the test that caught it.** The collections query originally
> filtered `status = COMPLETED`, which dropped the original +5,000 once it was marked REVERSED
> while keeping its -5,000 twin — reporting a net loss on money that was merely refunded.
> REVERSED is now included deliberately. It also keeps cash accounting honest across periods:
> money taken in April and refunded in June shows +5,000 in April and -5,000 in June, rather
> than retroactively erasing April.

#### Permissions draw the line the roles already drew

`fee:collect` takes money all day. Reversing needs `fee:reverse` and voiding needs
`invoice:void` — neither of which the seeded ACCOUNTANT role holds. Undoing a receipt a parent
is holding is an administrator's act, and V3 already encoded that.

**Verified:** 38 tests in `FeeServiceTest`, 4 added to `TenantIsolationTest`; 253 in the suite,
all passing. Over live HTTP: three partial payments of 1500.50 + 1000.25 + 1499.25 settled a
4,000.00 invoice to exactly 0.00; generation run three times produced 2 invoices then skipped 2
twice; a pay→reverse→pay cycle left the ledger at the correct 5,000.00 with all three rows
intact; overpayment, unreferenced cheques, double reversal and voiding a paid invoice were all
refused with specific messages; an ACCOUNTANT collected (201) but was refused reversal and
voiding (403); a second school saw 404 on every finance resource and 0.00 in its own revenue
summary.

---

## 14. Phase 11 — Exams and results

**Concepts:** derived versus stored values; computing rank in SQL with window functions;
draft/publish state machines; bulk grid entry.

**Work:** `V9__exams.sql`; exams, schedules, marks grid entry with validation, computed
totals/percentage/grade/rank, configurable grade bands, publish gate, results views.

**Verification:** marks outside `0..max` rejected; absent handled distinctly from zero;
unpublished results invisible to non-staff roles; ranks correct including ties.

### Phase 11 — **COMPLETE**

**Delivered:** `V11__exams.sql` creating `exams`, `exam_schedules`, `exam_results` and
`grade_bands`, each with an RLS policy. Backend: `ExamService`, `MarksService`,
`ResultService`, `GradingService`, `MarksAuthorizer`, two controllers. Frontend: exam setup
with papers, the marks entry grid, and ranked results.

**EXM-6 was already settled** in the requirements — grade bands configurable per school — so
no decision was needed here. The grading question raised at the end of Phase 10 had been
answered in Phase 0.

#### Nothing derived is stored

Totals, percentages, grades and ranks are computed on read from `exam_results`. Storing them
would mean invalidating every dependent row on each marks edit, and a marksheet that disagrees
with the marks it came from is the worst failure this module could have. If it becomes a
performance problem, a materialised view is the honest answer because it is refreshable and
admits to being a cache.

> **Ranks are computed in Java, not with a SQL window function**, which the plan had
> suggested. The ranking set is one section — forty students at most — and the marks are
> already in memory for the marksheet. A window function would mean a second native query, and
> native SQL bypasses Hibernate's tenant filter, leaving only the PostgreSQL policy between a
> mistake and a cross-tenant leak. Not a trade worth making to sort forty numbers.

#### Absent is not zero (EXM-4)

`marks_obtained` is NULL when a student did not sit a paper, and a CHECK constraint makes
absence and a mark mutually exclusive. The absent paper is then excluded from **both** sides
of the percentage: a student who sat one paper of two and scored 30 is 30/100, not 30/200.
Counting a missed paper as zero would make an illness look like a failure.

#### Marks authorisation is stricter than attendance

Attendance lets the class teacher mark the whole register, because the form tutor owns the
morning roll call. Marks are subject expertise, so `MarksAuthorizer` checks the exact
(staff, section, subject, session) assignment. Being class teacher alone grants nothing — a
test asserts precisely that.

#### Publication is one-way (EXM-8)

`marks:publish` is a separate permission from `exam:manage`, and the generic status endpoint
refuses to publish so nobody can bypass it. Publishing is refused when no papers exist or no
marks are entered: releasing an empty result set tells every parent their child scored
nothing. Afterwards marks are read-only and the exam cannot be edited or deleted.

**Verified:** 40 tests in `ExamServiceTest`, 4 added to `TenantIsolationTest`; 297 in the
suite, all passing. Over live HTTP: a tie produced ranks 1, 1, 3; a student absent for one of
two papers scored 30.00/100.00 rather than 30/200; marks above the paper maximum, absence
carrying a mark, duplicate papers and overlapping grade bands were all refused with specific
messages; a teacher assigned Mathematics opened the Maths grid (200) but was refused Science
(403) and publication (403); publishing locked the marks; a second school saw 404 on every
exam resource and an empty grading scale.

---

## 15. Phase 12 — Notices

**Concepts:** the ports-and-adapters pattern; `@Async`; event-driven design with
`ApplicationEventPublisher`.

**Work:** `V11__communication.sql`; notices with audience targeting and a publish gate;
in-app notification inbox with unread count; a `NotificationChannel` port with an in-app
adapter; system events wired from attendance, fees and results.

Email, SMS and WhatsApp adapters are **specified but not implemented** until provider accounts
exist. Until then the port has a logging adapter, and the UI says "in-app only" rather than
implying delivery that is not happening.

### Phase 12 — **COMPLETE**

**Delivered:** `V12__communication.sql` creating `notices`, `notifications` and
`notification_deliveries`, each with an RLS policy. Backend: `NoticeService`,
`NotificationService`, `NotificationDispatcher`, `AudienceResolver`, the
`NotificationChannel` port with `InAppChannel` and three `PendingProviderChannel`s,
`SystemEventListener`, two controllers. Frontend: the notice board, the management screen,
the header bell and the inbox.

> **The migration is `V12`, not the `V11__communication.sql` the plan named.** V11 went to
> exams. `DATABASE_DESIGN.md` already had it right.

#### Three tables, because delivery is not the notification

A notice is what the school wrote. A notification is one person's copy of it. A delivery is
one attempt to get that copy to them through one channel. Collapsing the last two into a
`sent_email BOOLEAN` looks simpler for exactly as long as there is one channel, and then
needs a migration and a rewrite of every producer for the second.

The notification **copies** the title and body rather than joining to the notice. It is a
record of what somebody was told at the time. Editing a notice afterwards must not silently
rewrite forty inboxes, which is also why a published notice can no longer be edited.

#### Unimplemented channels report SKIPPED, never SENT

Email, SMS and WhatsApp are registered as `PendingProviderChannel`. They log what would have
gone and record `SKIPPED` with a reason. Recording `SENT` would make the delivery table
actively misleading — somebody would trust it, and the first they would hear otherwise is a
parent asking why nobody told them their child was absent. The `ck_notification_deliveries_sent`
constraint enforces the same thing at the database: `SENT` requires a `sent_at`.

The UI's "in-app only" banner is served from `GET /notifications/channels`, derived from the
registered adapters. When a real adapter is registered the banner disappears by itself, and
cannot keep appearing because somebody forgot a hard-coded string.

#### Audiences that reach nobody say so (ADR-010)

`PARENTS`, `STUDENTS`, `CLASS` and `SECTION` all describe families, and families cannot hold
accounts yet: `guardians` and `students` carry no `user_id`, only `staff` does. They resolve
to the empty set — **loudly**. `POST /notices/{id}/publish` returns the recipient count and a
sentence explaining it, the compose form warns before publishing rather than after, and the
notice is still genuinely published. A school believing it has told four hundred families
something when it has told nobody is the failure this design exists to prevent.

When the portal lands, `AudienceResolver` is the only file that changes. No producer, event,
controller or screen is touched.

#### `@Async` is deliberately not used

The plan suggested it. Two reasons it is absent, both worth recording.

There is nothing slow to move off the request thread: the only channel that delivers is the
in-app inbox, and that is an INSERT. Every channel with real network latency returns without
doing any I/O today.

More importantly, `TenantContext` is a plain `ThreadLocal`. Handing the fan-out to another
thread drops the tenant, Hibernate writes with no `school_id`, and the PostgreSQL policy
rejects the insert — so a careless `@Async` here silently loses every notification. Doing it
correctly needs a `TaskDecorator` that carries the tenant across, and that belongs in the
phase that introduces a provider with latency to justify it.

#### System events are `AFTER_COMMIT`, and that is not optional

`SystemEventListener` binds every handler to `TransactionPhase.AFTER_COMMIT` with
`Propagation.REQUIRES_NEW`. A plain `@EventListener` runs inside the publisher's transaction,
so a register save that hit a constraint would still have told four hundred families. You
cannot un-tell somebody something. `REQUIRES_NEW` is then required because the publisher's
transaction is already committed — without it the writes go nowhere, silently.

Handlers run on the publishing thread, so the tenant survives and RLS is satisfied. They also
swallow their own exceptions: a lost notification is a real problem, but turning a successful
marks entry into a 500 for the teacher would be a worse one.

Absence notifications fire only for students who were **not already** absent, so a teacher
re-submitting a register does not tell a guardian the same thing twice. Invoice runs announce
only when they actually raised something. Only exam *publication* announces results; entering
marks is silent, because announcing a draft is how a school ends up correcting a number a
parent has already seen.

#### Found by testing over HTTP: publishing an expired notice

The window governs the **board**, not delivery — publishing is the act of telling people, so
the fan-out is immediate even when `publish_from` is in the future. That left one case that
cannot mean anything: publishing a notice whose `publish_until` has already passed put it in
every inbox while the board would never show it. That is a mistyped date, and it is now
refused with a message naming the date.

**Verified:** 25 tests in `NoticeServiceTest`, 3 added to `TenantIsolationTest`; 325 in the
suite, all passing. Over live HTTP: a draft was invisible on the board; publishing to STAFF
reached 1 inbox with `IN_APP=SENT` and `EMAIL/SMS/WHATSAPP=SKIPPED`; publishing to PARENTS
succeeded, reached 0 and returned the portal explanation; editing, deleting and re-publishing
a published notice were each refused with specific messages; a pinned notice sorted above the
rest and an archived one left the board while the teacher's delivered copy survived; a
class notice without a class and a staff notice naming one were both refused; a teacher read
the board (200) but was refused the management list and compose (403); and a second school saw
404 on every notice of the first, an empty board, an empty list and an empty inbox.

---

## 16. Phase 13 — Timetable

**Concepts:** partial unique indexes as business-rule enforcement; conflict detection;
rendering a two-dimensional grid from a flat list.

**Work:** `V10__timetable.sql`; period slots; entry CRUD; teacher double-booking prevented by
the database, not by application checks; section and teacher grid views.

---

### Phase 13 — **COMPLETE**

**Delivered:** `V13__timetable.sql` creating `period_slots` and `timetable_entries`, both with
an RLS policy. Backend: `PeriodSlotService`, `TimetableService`, one controller. Frontend: the
bell schedule, the section grid with an inline lesson editor, and the teacher grid.

> **The migration is `V13`, not the `V10__timetable.sql` the plan named.** V10 went to fees.
> `DATABASE_DESIGN.md` already had it right.

#### TTB-3 is a unique index, not an application check

Double-booking is a **concurrency** rule. Two administrators editing two sections at the same
moment both read "Mr Khan is free at Monday period 2", both pass, and both write — because
neither transaction can see the other's uncommitted row. An `if (isTeacherFree)` would make the
bug rarer and therefore harder to find. `uq_teacher_slot` is evaluated by the one component
that sees every writer, so the second one gets an error instead of a clash.

It is partial on `staff_id IS NOT NULL`: the nulls are unstaffed periods, and any number of
those may share a slot. A school routinely lays out the week before deciding who takes what.

The service's job is to turn the violation into a 409 that names the clash — *"Ada Teacher is
already teaching Grade 5 - A (Mathematics) on MONDAY at Period 2"*. It reads the current
occupant to build that sentence, but **the read never decides anything**; the insert is
attempted regardless, and a stale read just degrades the message to "another class".

> **Found while testing: that read has to happen *before* the insert.** A failed flush leaves
> the persistence context unusable — the entity is still attached with a null identifier, so
> the next query triggers another flush and dies with `AssertionFailure`, burying the real
> cause. The catch block now only formats what it was already handed.

#### Hard delete, and both uniqueness rules are plain constraints

`DATABASE_DESIGN.md` wrote the TTB-3 index with `deleted_at IS NULL` while specifying the
section-slot rule as an ordinary `UNIQUE`. Those two cannot both be right: with soft delete, a
cleared slot would stay occupied forever by its own tombstone.

Resolved in favour of hard delete. A timetable is current state, not a ledger; clearing a slot
means the slot is free. "Who removed period 3?" belongs in the audit log (V14), not in a column
every query and both constraints would have to remember to filter.

#### A teacher must already be assigned the subject

Scheduling someone requires the same `(staff, section, subject, session)` assignment Phase 11
requires before they may enter marks. One source of truth for who teaches what: a timetable
that disagreed with `MarksAuthorizer` would mean a teacher scheduled for a lesson they cannot
record the results of. Subjects are checked against the class curriculum by the same guard
teacher assignment and exam scheduling already use.

#### Two indexes for one uniqueness rule

`period_slots` is unique on `(school_id, campus_id, period_number)`, and `campus_id` is
nullable — null meaning "the whole school", so a single-campus school never has to think about
campuses. In SQL `NULL <> NULL`, so a plain `UNIQUE` would accept period 1 twice on the
school-wide schedule. Two partial indexes, split on the null-ness of `campus_id`, actually
enforce it.

Overlapping period times are refused in the service rather than by the database. That would
need an `EXCLUDE` constraint over `btree_gist`, an extension this schema does not install and
which may need elevated privileges in a managed environment. Unlike double-booking it is not
concurrency-sensitive: two administrators racing to create overlapping periods is not a
realistic failure, and losing that race costs a tidy-up rather than a teacher in two rooms.

#### The grid is pivoted in the browser, not on the server

`GET /timetable` returns the two axes — the school's real working days, from attendance
settings, and the bell schedule — plus a **flat** list of lessons. The flat list is what the
data is; the grid is a way of looking at it. Pivoting server-side would bake one orientation
into the API, and the two views want different ones.

At 360px the component renders a different shape rather than a squeezed table: the same data
grouped by day, which is how somebody checks "what have I got on Tuesday?" anyway. Seven
columns cannot fit a phone honestly — shrinking produces a grid nobody can read, and
horizontal scrolling hides half the week.

The working week comes from `attendance_settings` rather than a second copy. A
Friday-Saturday weekend is normal in this market, and two settings that must agree but can be
edited independently will eventually disagree.

**Verified:** 26 tests in `TimetableServiceTest` and 3 added to `TenantIsolationTest`; 354 in the
suite, all passing. One of them inserts a clashing row with raw SQL, bypassing Hibernate and
the service entirely, and asserts the database still refuses it — if that ever passes, TTB-3
is gone. Over live HTTP: overlapping and duplicate periods were refused; an unstaffed lesson
scheduled; a teacher without the assignment refused (422) and accepted once assigned; breaks,
non-working days, non-curriculum subjects and an already-booked section each refused with
specific messages; a double-booking returned 409 naming where the teacher already was, while
the same teacher in a different period succeeded; the teacher grid spanned two sections; a
period in use could not be deleted; and a second school saw 404 on every timetable resource
and an empty bell schedule. At 360px: no horizontal overflow on any screen, the wide table
confirmed absent, the day-grouped layout rendering all six working days, and no console errors.

> **Found by the 360px pass:** in the phone layout the cell buttons' accessible name omitted
> the day, so every "Add a lesson, Period 1" sounded identical across the week to a screen
> reader. The day is visible in the heading above; it now appears in the name as well.

---

## 17. Phase 14 — Reports

**Concepts:** report parameterisation; streaming large result sets without exhausting memory;
CSV generation; when a materialised view is the right answer.

**Work:** report catalogue endpoint; student list, attendance summary, fee collection,
defaulters, result summary; CSV export; a parameter-driven report hub UI.

---

### Phase 14 — **COMPLETE**

**Delivered:** a `reports` module with five reports behind three endpoints, and one hub screen
that builds itself from the catalogue. Backend: `ReportService`, `ReportController`,
`CsvWriter`, and a `Report` implementation per report. Frontend: `ReportsPage`,
`ReportParameterForm`, `ReportResultTable`.

> **No migration.** Phase 14 adds no table and no column. Reports are reads over what the
> earlier phases already store, and the indexes they need were already there —
> `idx_attendance_school_date`, `idx_invoices_defaulters`, `idx_payments_date`. Writing a
> `V14` to have one would have been a migration that did nothing.

#### One interface, two consumers, so the CSV cannot drift from the screen

A report implements `produce(parameters, sink)` once. The JSON sink keeps rows in a list up to
a limit; the CSV sink writes each row to the socket and forgets it. Neither is visible to the
report, so a column added for the screen is in the export by construction — the bug this
shape exists to prevent is the one where the two slowly disagree.

The JSON form is capped at 1,000 rows and says so with `truncated`, still reporting the true
`rowCount`. The browser is not where ten thousand rows belong; the CSV has no cap.

#### The export streams, and the transaction has to stay open while it does

Two independent reasons, both of which fail *silently* if ignored — a valid CSV with a header
and no rows.

`TenantAwareTransactionManager` publishes the school with
`set_config('app.current_school', ..., true)`. That `true` is `is_local`: the setting dies
with the transaction. Stream after it commits and every RLS policy compares against NULL,
which matches nothing.

And `TenantContext` is a `ThreadLocal`. The obvious Spring answer — returning a
`StreamingResponseBody` — runs the body on another thread after the controller returns, where
the tenant is unset, so the transaction manager publishes nothing and the same empty file
arrives by a second route. The controller therefore hands its `OutputStream` to a
`@Transactional` service method and the whole export happens on the request thread.

The two genuinely unbounded reports — the student list and the collection register — select
columns rather than entities and return a `Stream` with a fetch size. Without the fetch size
the PostgreSQL driver buffers the whole result and the stream is a list wearing a disguise.
The other three are aggregates the database has already reduced; claiming they stream would
have meant reimplementing them to be able to say the word.

#### A materialised view is the wrong answer here

The phase concepts asked when one is right. Not here: a school collecting fees this morning
needs this morning's figures, and every report in this set is either already an aggregate the
database reduces cheaply or a list bounded by the size of one school. A matview would add a
refresh schedule, a staleness window on financial numbers, and an RLS problem — the policies
are per-school and a shared matview is not.

#### Permission is a property of the report, not of the endpoint

One endpoint serves five reports costing two different permissions, so an annotation could
only have expressed the union or the intersection, and both are wrong. `ReportService` checks
what the requested report declares, and `catalogue()` returns only what the caller may run —
so an accountant is offered two reports rather than five and refused the other three.

#### Reused rather than rebuilt

Defaulters and fee-collection totals come from `FinanceReportService`, which already answers
both for `/finance`. Result summary comes from `ResultService`, which carries the publication
rule with it, so the report cannot become a way to read unpublished marks. The attendance
percentage is computed from `AttendanceStatus.attendanceWeight()` and `countsTowardsTotal()`
— a half day is 0.5 and an excused absence leaves both sides of the fraction — rather than
from a `CASE` expression that would have been a second copy of a policy with one owner.

#### CSV is written here rather than taken as a dependency

Two decisions a library would have made for us. **Formula injection:** a cell beginning `=`,
`+`, `-`, `@`, tab or CR executes when opened in Excel, and student names are free text, so
such a cell is prefixed with an apostrophe. Numbers are exempt — this ledger has negative
amounts, because a reversal is a compensating entry, and guarding them would turn the money
column into text that will not sum. **The BOM:** without it Excel reads the file as the local
code page and a name in Urdu or Arabic script arrives as mojibake, in the market this product
is for. It is written lazily, on the first row: a report validates before it emits, and a BOM
flushed on the way out would commit the response and turn a 422 into a three-byte CSV.

**Verified:** 15 tests in `CsvWriterTest`, 23 in `ReportServiceTest`, 2 added to
`TenantIsolationTest`; 394 in the suite, all passing. Frontend: 5 tests in
`ReportParameterForm.test.tsx`, 9 in total, plus a clean `build` and `lint`. Over live HTTP
against the dev database: the catalogue; all five reports; the export's BOM, headers, CRLF
and dated filename; 422 for a missing, unparseable and backwards parameter and for an unknown
status, each naming the problem; 404 for an unknown report; 403 for an accountant on both the
JSON and the export path, returning JSON rather than a part-written CSV; an accountant's
catalogue listing two reports rather than five; and a second school's report returning its own
one student while the first saw three.

> **Found over live HTTP:** every unplaced student exported as `'-` in four columns. The
> formula guard was firing on the dash these reports print for "not recorded". A formula needs
> an operator *and* an operand — a bare `-` is text to a spreadsheet already — so a
> single-character cell is now exempt. The service tests had not caught it: they assert the
> rows, and the apostrophe is added by the writer underneath.

**Not done:** no browser was driven. The project has no Playwright or Puppeteer, so the hub
was verified by component tests, a clean production build and the live API behind it, not by
clicking it. A responsive pass at 360px belongs with the rest of Phase 15.

---

## 18. Phase 15 — Complete React frontend integration

Because of vertical slices, every module already has working screens. This phase is the
cross-cutting pass:

- Responsive audit at 360 px, 768 px, 1280 px. Sidebar becomes a drawer; tables become card
  lists on narrow screens; attendance and fee collection get dedicated mobile layouts, since
  those are the screens actually used on a phone.
- Accessibility pass: semantic HTML, labelled inputs, visible focus, 4.5:1 contrast, no
  colour-only status encoding, keyboard-navigable forms.
- Consistency pass: every screen uses the shared primitives; duplicated one-off components
  are collapsed.
- Performance: code splitting, lazy routes, bundle analysis, query cache tuning.
- Global UX: toasts, confirmation dialogs, error boundaries, offline handling, PWA manifest.

---

### Phase 15 — **COMPLETE**

**Delivered:** `Modal`, `ConfirmProvider`, `ToastProvider`, `ErrorBoundary`, `OfflineBanner`,
`PageSkeleton` and a shared `fieldStyles`; lazy routes; card layouts for the three tables that
had none; a PWA manifest. No backend change, and no migration.

#### `window.confirm` is gone, and that was not a cosmetic change

Ten call sites across nine screens asked for confirmation with the native dialog and reported
failure with `window.alert`. Both are unstyleable and untranslatable, both block the main
thread, and on a phone they appear as browser chrome that looks like it came from somewhere
other than the app. They are also invisible to a component test, so none of that behaviour
could be asserted.

`useConfirm` keeps the promise shape of the thing it replaces — `if (!(await confirm({…})))
return` — so each call site changed by a few lines rather than being restructured. It always
resolves: Escape, the backdrop and the close button all settle `false`, because a dialog that
resolved only on its buttons would leave the caller's `await` hanging forever.

Failures now go to a toast, except where a screen already had an inline error banner. Those
kept it: an error belongs next to the thing it is about, and a toast disappears before someone
has finished reading why a publish was refused. Those screens gained a success toast instead,
which they had never had — the action simply happened silently.

#### The dialog is where the accessibility actually is

`Modal` moves focus in and puts it back, traps Tab at both ends, closes on Escape, locks body
scroll and names itself through `aria-labelledby`. These are the parts of a dialog that get
skipped: a hand-rolled `fixed inset-0` usually has the backdrop and the close button and none
of the rest. Returning focus is the one people notice — without it a keyboard user is dropped
at the top of the document, having lost the row they were working on.

#### Lazy routes: 749 kB to 497 kB

All forty pages were eagerly imported, so a teacher signing in to mark attendance downloaded
the fee ledger, the exam marksheet and the report hub first. Splitting per route gives 62
chunks with a 497 kB entry (gzip 154 kB, from 210 kB), and Vite's 500 kB warning is gone.

The shell supplies the one `Suspense` and the one error boundary the lazy children need.
Login stays eager on purpose: it is on the critical path for every visit, and lazily loading
the screen a signed-out user is about to be redirected to would add a round trip to the first
thing they see.

The error boundary resets by `key={location.pathname}` rather than by clearing state in
`componentDidUpdate`. Remounting already covers the case, and the alternative costs a second
render on every update.

#### Fourteen copies of one class string

Ten screens each declared an `inputStyles` constant holding the same string, and four more
inlined it. They had already begun to drift — some carried `shadow-sm` and a hover border,
others did not, on controls sitting side by side. Now one `fieldStyles`.

> **A finding I got wrong, and corrected.** Those copies had no focus styles, which I read as
> "every filter control is invisible to a keyboard user" and started fixing across twenty
> elements. They are not: `index.css` already rings every `:focus-visible` element in the base
> layer. Utilities sit above base, so what I added would have painted a *second* indicator
> around the first. All of it was reverted. The same mistake had me rewrite `Input`'s error
> state from a ring to an outline — that code was right as it stood, recolouring the global
> ring red for an invalid field, and has been restored.

#### Cards where a table cannot shrink, and a tally where neither works

`DefaultersPage` and `ResultsPage` got card layouts below `sm`; the student and staff lists
already had them. Six ageing columns cannot be read at 360px, and the defaulters list is
worked through with a phone in hand — so the card leads with the amount and a `tel:` link.

The attendance register is the one layout that genuinely does not transfer: a month is 31
columns, and horizontally scrolling it on a phone means hunting for a date you cannot see.
The card shows a per-student tally and percentage instead — how a child is doing, which is
what anyone opens that screen on a phone to find out. The grid stays from `sm` up.

**Verified:** 24 frontend tests, up from 9 — `ConfirmProvider` (6, including focus return and
that a dismissed dialog still resolves), `ToastProvider` (5, including that an error is an
assertive `alert` and a success is not), `ErrorBoundary` (4), `ReportParameterForm` (5),
`Button` (4). Clean `tsc`, `build` and `lint`. The production build was served and checked:
the manifest returns 200 as `application/manifest+json`, both icons resolve, and the entry
HTML preloads only the shell, confirming the split. `theme_color` was computed from the real
`--color-brand-600` oklch value rather than guessed — the hex I first wrote was a different
indigo.

**Not done:** no browser was driven, so the breakpoints themselves were not observed at 360,
768 and 1280 px; jsdom does not evaluate media queries, so the card and table layouts are
verified as present in the DOM rather than as switching. Installing the PWA on a device was
not attempted. The five pre-existing `set-state-in-effect` lint warnings were left alone —
they are real but each needs its screen reworked, which is not this phase's remit.

---

## 19. Phase 16 — Testing and security review

**Backend:** unit tests for business logic; `@DataJpaTest` for repositories and constraints;
`@SpringBootTest` + MockMvc for controllers including failure paths; the tenant-isolation
suite; the RLS-coverage test; query-count assertions for N+1.

**Integration database:** Docker is not installed, so the default is a local
`school_management_test` database rather than Testcontainers. If you install Docker Desktop
before this phase, we use Testcontainers instead — better isolation, no local setup.

**Frontend:** Vitest + React Testing Library for primitives and forms; MSW for API-level
tests; a few end-to-end journeys (login, add student, mark attendance, collect a fee).

**Security review:** a documented pass over the OWASP Top 10 against this codebase, each item
with either a control or a stated accepted risk; security headers and CSP; CORS tightened per
environment; refresh tokens moved to `httpOnly` cookies and a CSP (review pass 2, finding 9);
a lockout that a stranger cannot keep re-arming against someone (review pass 2, finding 4); audit log completed
(`V12__audit.sql`); dependency scanning; secret scanning; Swagger disabled in production.

### Review pass 1 (2026-10-01): the STEP 2C–2E code

Scope: tenant isolation of every table added since STEP 2C, server-side permissions on every
endpoint, file uploads, and the QR check-in and its location and network checks. The owner
chose to fix 1-5 (2026-10-02); see "Fixes" below. 6-9 stay open, low priority.

| # | Severity | Finding | Fix proposed |
|---|---|---|---|
| 1 | **Medium-high** | A payroll user can act on their **own** pay: add a bonus to their own slip, issue it and mark it paid; record a "repayment by hand" on their own loan and close it with no money paid. No check compares the slip's or loan's staff member with the signed-in user (`PayrollService.addLine/issue/pay`, `LoanService.repay`, `cancel`) | Refuse those actions on your own slip or loan, for every role; someone else must do them. A school admin approving their own loan is refused the same way |
| 2 | **Medium** | Behind a reverse proxy the network check can be switched off by accident: no forwarded-address setting is configured, so every request appears to come from the proxy, and "Add this connection" on the settings card would add the proxy's address -- after which every scan passes from anywhere | Production profile sets `server.forward-headers-strategy: native` with the proxy as the only trusted source; the settings card refuses a private or loopback address as "this connection" |
| 3 | **Medium** (by design) | The location check trusts the coordinates the phone reports; a scanning phone can fake its position. Nothing records where a scan came from, so it cannot be checked afterwards | Store the address, coordinates and accuracy with each scanned attendance (visible on the register); recommend the network check where the school has fixed internet |
| 4 | **Medium** (privacy) | Photos are stored byte for byte, so camera metadata (GPS position, device, time) stays in students' and staff photos and is served to everyone who may see them | Re-encode on upload (JPEG and PNG via the image library; WebP converted or refused), which strips metadata and also bounds the image size (finding 8) |
| 5 | Low | Replacing a photo or logo deletes the old file before the change is committed; a failed save leaves the record pointing at a file that is gone, and a failed upload leaves an orphan file | Delete the old file after commit; remove a new file on rollback |
| 6 | Low | Bonus and deduction totals can exceed the `NUMERIC(12,2)` columns, giving a server error instead of a clear message | A cap per line and on the slip total, checked before saving |
| 7 | Low | No rate limit on the scan endpoint. It needs `staff_attendance:mark`, and 128-bit card codes cannot be guessed, so the risk is small | Optional: a per-user limit (e.g. 5 scans a second) |
| 8 | Info | Images are never decoded on the server, so a tiny file with huge dimensions could freeze the browser of whoever views it | Covered by finding 4's re-encode with a size limit |
| 9 | Info | Check-in card codes are stored in plain text; a database leak would let someone print copies of cards (attendance only) | Optional: store a hash of the code |

Checked and sound:
- **Tenant isolation.** Every table from V19 to V23 has `school_id`, row-level security enabled and forced, and the `tenant_isolation` policy. The app connects as `school_app` -- not a superuser, cannot bypass row-level security, owns no table. `users`/`roles` deliberately have no row-level security (login must find an account before the school is known; V5). Cross-object ids are checked (a loan on another person's slip is refused). The late-fee job switches school for each school.
- **Permissions.** All 221 endpoints listed against their checks: every new endpoint has one, and they match the decisions -- `loan:approve` for school admins only; card codes need `staff:update` and never appear on a profile or list; reports check the permission each report declares; roles cannot be edited by a school, so no one can grant themselves `loan:approve`.
- **Uploads.** Type decided by the file's own bytes (PNG, JPEG, WebP; never SVG); 2 MB per image, 3 MB per request; storage keys cannot leave the school's folder; served only through checked endpoints with `nosniff` and private caching.
- **QR check-in.** 128-bit random codes from `SecureRandom`; the location/network check runs before the card is looked up, so a refused scan reveals nothing; another school's card is unknown here; a replaced card stops working; a repeat scan is harmless on the server, not only in the browser.
- **CSV export** neutralises cells that a spreadsheet would run as a formula.

#### Fixes (2026-10-02, branch `fix/phase16-pass1`)

| # | What changed |
|---|---|
| 1 | `OwnRecord`: on your own salary slip -- the staff record linked to your login -- the server refuses adding or removing a line, skipping a loan, issuing, paying, cancelling and deleting; on your own loan, approving, rejecting and recording a repayment by hand. Every role, school admins included (owner decision: strict). Generating your slip and asking for a loan are still allowed. "Issue all" leaves your own draft. Slips and loans carry `yours`, and the screens say "someone else must…" instead of offering the buttons |
| 2 | The production profile sets `server.forward-headers-strategy: native` with `server.tomcat.remoteip.internal-proxies: ${TRUSTED_PROXIES:}`: a forwarded address is believed only from a proxy named in `TRUSTED_PROXIES`, and from nobody by default. The settings card no longer offers a private or internal address (10.x, 192.168.x, 127.x, CGNAT, IPv6 local) in one tap and says why. `.env.example` documents `TRUSTED_PROXIES` |
| 3 | V24 keeps, with each scanned day, the address it arrived from, the position and accuracy the phone gave, its distance from school and which check let it in (`SiteCheck.Via`). The register shows "Scanned from 103.21.4.7 · 40 m from school (±15 m)"; the day-by-day report has a "Scanned From" column. A repeat scan does not overwrite the first |
| 4 | `ImagePreparer`: every photo and logo is decoded and re-saved -- photos as JPEG (longest side 1200 px), logos as PNG (1000 px, transparency kept) -- which drops all camera metadata. Pixel size is checked from the header before decoding (40 MP at most). The EXIF orientation is applied first (`JpegOrientation`, bounds-checked), so phone photos stay upright. WebP is read with TwelveMonkeys `imageio-webp` 3.15.2 (BSD, read only). Photos already stored are cleaned once by `StoredImageCleanup` when `CLEAN_EXISTING_IMAGES=true`; switch it back off afterwards |
| 5 | `StoredFiles`: the old file is deleted only after the change commits; a rolled-back upload's new file is removed. Student photos, staff photos and the logo |

Tests: `OwnRecordTest` (4), `ImagePreparerTest` (9, including all eight orientations, a real
WebP, a header claiming 10,000 x 10,000 pixels), `ProductionProxySettingsTest`, check-in origin
and forged `X-Forwarded-For` (3), photo metadata and a rolled-back replacement in the staff and
student tests; frontend: own slip and own loan, the private-address warning, the "scanned from"
line; browser: the check-in journey uploads a photo carrying a location note and checks the
stored JPEG no longer has it.

Found on the way: the server writes IPv6 addresses in full (`0:0:0:0:0:0:0:1`, not `::1`), so the
first private-address check would still have offered loopback in one tap; it now expands IPv6
before judging it, and the tests use the long forms the server writes.

Deployment: behind a reverse proxy, set `TRUSTED_PROXIES` to the proxy's address (a regular
expression) or the network check sees only the proxy. Run once with `CLEAN_EXISTING_IMAGES=true`
to clean photos uploaded before this fix.

---

## 20. Phase 17 — Production preparation

Multi-stage Dockerfile; production compose or cloud deployment; managed PostgreSQL; secrets
via a platform secret store; TLS and reverse proxy; automated backups **and a restore drill**
(a backup that has never been restored is not a backup); structured JSON logging; health and
readiness probes; monitoring, alerting and error tracking; staging environment; documented
rollback; load testing with index tuning against real query plans; onboarding docs and a
support runbook; data retention and deletion policy.

---

## 21. Git strategy

`main` always deployable. `feat/phase-N-<name>` per phase, merged on completion.

```
feat: initialize school management saas backend and frontend
feat(auth): add JWT authentication with refresh token rotation
feat(tenant): enforce isolation with @TenantId and postgres RLS
feat(students): add student management module
fix(fees): correct balance calculation on partial payment
test(tenant): add cross-school isolation suite
docs: update database design for attendance module
```

Commits at stable milestones, not mid-phase. `.env` is git-ignored from the first commit;
a scanner enforces it from Phase 16.

---

## 22. Definition of done — every phase

- [ ] Existing code inspected before changes
- [ ] Concepts explained before implementation
- [ ] Migration written and applied cleanly
- [ ] Entity, repository, service, controller complete
- [ ] Validation and centralised error handling in place
- [ ] Backend starts with no errors
- [ ] Automated tests written and **passing**, output shown including failures
- [ ] APIs exercised over real HTTP
- [ ] React UI built against the **real** API — no mock data
- [ ] Loading, empty, error and populated states all present
- [ ] Tenant isolation verified for every new endpoint
- [ ] Permissions enforced and tested
- [ ] Responsive at 360 px
- [ ] Manually tested end to end in a browser
- [ ] Documentation updated to match what was actually built
- [ ] Committed with a meaningful message
- [ ] Summary written: what was built, what to understand, what is next

---

## 23. Reference parity for Indian schools (STEP 0 onwards)

Added 2026-09-28. Goal: match the reference product's features for schools in India,
extending the existing code in the existing patterns. Each step gets a short plan, the
owner's "ok", tests (backend, frontend and a browser journey), then a commit.

**Not building (owner decision):** barcode or webcam attendance, barcode scanners,
barcodes on ID cards or vouchers, the transport module, a website builder. Attendance
stays manual. *Changed 2026-09-29:* QR check-in for **staff** is approved (STEP 2E-a,
built after STEP 2C); student attendance stays manual and vouchers carry no barcode. Our own design and wording throughout — nothing copied from the reference.

### STEP 0 — **COMPLETE**

Reference analysis committed (`docs/REFERENCE_ANALYSIS.md`, `docs/School_SaaS_Reference_Screens.md`).

### STEP 1 — India defaults and the Phase 1 gaps — **COMPLETE**

| # | Item | What was built |
|---|---|---|
| 1 | Edit erased data | Student and staff edits keep the photo when the form sends none; nationality and religion are on the student form and profile |
| 2 | Fee setup screen | *Finance → Fee setup*: fee heads, class fees (one structure per class and campus), concessions per student |
| 3 | Grading scale | *Academics → Grading scale*: add/edit/remove bands; CBSE 9-point and Karnataka State Board presets that copy into the school's own scale |
| 4 | Sibling linking | `GET /students/guardian-matches` finds parents on file by phone number (last ten digits, however typed); the clerk confirms and the admission links by `existingGuardianId`. A shared phone alone no longer merges families |
| 5 | India defaults | V16: new schools default to INR, Asia/Kolkata, en-IN (existing schools unchanged). Money shows the school's symbol, rupees in lakh/crore grouping |
| 6 | Attendance "H" | Half day is "HD"; the labels live in one shared table |
| 7 | Stored but hidden data | Guardian alternate phone and address; school logo upload; late fee, discount and paid amount on invoices; teacher remarks on marks and results; who received each payment |

Rules decided in STEP 1:

- **No guardian ID number (owner decision, after STEP 1).** The field was removed from the
  forms, the profile and the API, and V17 drops `guardians.national_id` and its index.
  Parents are matched on phone number only.

- **Grade matching is by minimum.** A percentage gets the band with the highest minimum at
  or below it, so a published scale's gaps (90–91) never leave a result without a grade.
  A student with no marks gets no grade, not the bottom one.
- **Presets are copies.** Nothing links back to the preset, so a board changing its scale
  never silently changes printed grades.
- **Files** go through a `FileStorage` port. The first adapter is a local folder
  (`FILE_STORAGE_DIR`, default `./data/files`); keys always start with the school, and every
  read goes through an authenticated endpoint. Logos: PNG, JPEG or WebP by content, 2 MB.
- **Late fee:** displayed now; the rule that applies it is STEP 2C.

Verified: backend suite and 132 frontend tests passing; new isolation tests for the guardian
lookup (including native SQL naming another school's id) and grading presets; the portal
security matrix covers the new staff endpoints; a Playwright journey (`frontend/e2e/`,
`npm run e2e`, needs the backend running) registers a school, applies the Karnataka
scale, creates a class, sets fees, admits two siblings with the second linked to the first's
parent, edits a student, enrols both, generates invoices and records a payment. New screens
checked at 360 px with no horizontal scroll.

A printable receipt does not exist yet (STEP 2C). The "0 of undefined seats" defect noted
here was fixed in STEP 2A.

### STEP 2A — Common UI — **COMPLETE**

| Piece | What was built |
|---|---|
| Student search | Top bar, every staff screen: name, admission number, or a parent's phone (compared as digits). Arrow keys and Enter; an icon on phones |
| Campus | One workspace-wide campus, remembered per user in the browser, shown when the school has more than one campus and the user may read campuses (`school:read`) |
| Session | The current session in the header; `academics:manage` can switch the school's current session, after a warning that it changes it for everyone |
| Table | `DataTable`: 10/25/50/100 rows (remembered per list), phone layout, and **Export** → CSV (UTF-8, formula-safe), Excel (.xlsx via `write-excel-file`, loaded only on export) and Print / save as PDF (a clean print page) |
| Filter bar | Campus → Class → Section on Students, Invoices, Receipts and Defaulters; campus on Staff |
| Receipts | New *Finance → Receipts*: every payment by date range and class, with who received it |

Backend: `ClassScope` (people/enrollment) is the one definition of "in Class 5 A": enrolled
there now, in the current session. Students (`classId`, `sectionId`), invoices (plus
`status`), payments (plus `from`/`to`) and defaulters all filter through it. Student search
also matches a parent's phone.

Fixed along the way: "0 of undefined seats" and the edit form showing "undefined" for a
section with no capacity, and a bare "#" for an unranked student — all because the API
omits null fields; and "today" computed in UTC, which in India is yesterday until 5:30 am
(receipts, invoices, attendance and exams all defaulted to the wrong day then).

Not done: per-user browsing of past sessions; exporting lists beyond these five.

#### Students list: row menu, sorting, tablet width (2026-10-02)

| Piece | What was built |
|---|---|
| Row menu | A quiet "⋯" at the end of each row: View profile, Edit (`student:update`), Reset portal password (`portal:manage`). The reset lists the logins linked to the student -- their own and each parent's -- and uses the profile's temporary-password step; with none, it says so and links to the profile. Phones keep tap-to-open. `Menu` gained `floating`: a layer at the end of the body that follows its button and opens upwards near the bottom, because the table's scroll box (a container-query box) would otherwise clip it |
| Sorting | Student name (first then last), Admission no., Class and Age, by header; again reverses; `aria-sort` on each. On the server, over every page; the export follows the order. Age is date of birth reversed. Class is the current enrolment in the school's class order, then section, with students not in a section last either way -- ordered by the search itself (`StudentSpecifications.orderedByClass`), since class is not a column. The id breaks ties so paging never repeats a student. `dateOfBirth`, `name` and `class` joined the allow-list; anything else still falls back to the default. The list now opens in name order (it was surname) |
| Tablet width | The table switches on its own width, not the window's (Tailwind container queries): beside the sidebar a 1280 px window leaves it about 960 px, a 1024 px window about 720. Under 56rem the Status and Primary guardian columns give way and both sit under the name, cells get tighter and long lines truncate. No sideways scroll at 700, 768, 800, 1024 or 1280 px. `DataColumn.hideWhenNarrow` and the tighter cells are in `DataTable`, so other lists can use them |

Tests: `StudentSortingTest` (6: class both ways with unplaced last, paged by class, by class within
a class filter, name, admission number and age both ways, an unknown field, schools kept apart).
Frontend: sorting and `aria-sort`, the folded status and guardian, the menu per role, the reset
dialog and its empty case. Browser: `e2e/students-list.spec.ts` sorts by class and age at 768 px,
checks nothing scrolls sideways, resets a mother's password from the row (the old one stops
working, the new one signs in), and opens Edit from the menu.

*Changed 2026-10-03, then 2026-10-06:* row actions are one small square icon button (a "more"
icon, 32 px, tooltip "Actions") in its own narrow last column headed **Actions**, at every width,
shared by every list (`components/data/RowActions`, so staff and invoices will get the same). Its
accessible name is still "Actions for <name>"; there is one per row. The status sits under the
student's name (Status stays in the exports); Primary guardian keeps its column on a wide table and
moves under the name under 56rem. Cells are tighter until the table is 64rem wide, and tighter
still under 48rem, so nothing scrolls sideways at 700, 768, 800, 1024 or 1280 px with Age kept in
its own column. The menu floats on the page, opening upwards near the bottom and to the right near
the left edge. Tests: `RowActions.test.tsx`; the list test checks the Actions header last, one icon
button per row in that column with its tooltip, and the status in the name cell; the browser
journey checks the same at 768 px and that the last row's menu is wholly on screen.

*Changed 2026-10-06 (light and compact):* on a wide screen the table used to spread its spare
width over every column, leaving a wide gap between Class and Age. A column can now have its own
width (`DataColumn.width`, from 56rem up, where Primary guardian comes back): Admission no. 170 px,
Class 110 px, Age 56 px and Actions 56 px. Age and Actions stay as wide as their header word needs
(about 70 to 90 px). Student and Primary guardian take whatever is left. Age is left-aligned under
its header, beside Class, not at the column's far edge. Cells have 16 px either side instead of 20
from 64rem up (`DataTable` `compact`, on the Students list only); the row height is unchanged.
Sorting, the menu and permissions are as before. Tests: the list test checks the four widths, none
on Student or Primary guardian, Age on the left and the lighter padding; the browser journey checks
nothing scrolls sideways at 700, 768, 800, 1024, 1280 and 1600 px and, from 1280 up, the measured
widths and that Age sits right after Class.

*Changed 2026-10-06 (coloured action buttons):* the Actions column shows its actions as visible
coloured buttons when there is room: **View** (blue, brand tones), **Edit** (green, success) and
**Reset password** (amber, warning), each tinted with a coloured border and text. The table
measures its own box once (`components/data/tableWidth`, a `ResizeObserver` shared with the rows
through context), and each row draws only one set, with no hidden copies:

| Table width | Actions | Window beside the sidebar |
|---|---|---|
| 1000 px and up | the three buttons with words | about 1312 px and up (1600: yes) |
| 680 to 999 px | the same as small coloured icons, the word as tooltip | 768, 800, 1024, 1280 |
| under 680 px | the one "⋯" menu, as before | 700 |

Measured with all three actions: words need a table of about 990 px, icons about 670 px; the
thresholds leave a little to spare (`StudentRowActions`). Same permissions as the menu (View for
everyone, Edit with `student:update`, Reset with `portal:manage`); Reset opens the same dialog.
Accessible names: "View <name>", "Edit <name>", "Reset portal password for <name>"; the menu keeps
"Actions for <name>". `RowActions` now takes actions and two optional thresholds; a list that gives
none keeps the menu at every width. Tests: `RowActions.test.tsx` covers each layout and the
unmeasured case; the list test sets the measured width and checks words, icons and the menu, one
set per row, the colours, Reset opening its dialog, and View alone for a read-only role; the browser
journey checks the expected set and no sideways scrolling at 700, 768, 800, 1024, 1280 and 1600 px,
Edit from the menu at 700 px, Reset from its button at 1600 px, and Edit from its button.

Found and fixed on the way: a report's applied parameters were copied with `Map.copyOf`, which
loses their order, so "from" and "to" came out either way round in the Excel file name and the
print heading (now an ordered copy, with a test); and the report hub's browser test measured the
page while the sidebar was still sliding away after the window narrowed (now polled).

### STEP 2B — Admissions and students — **COMPLETE**

| Piece | What was built |
|---|---|
| Photo | Upload, replace and remove on the student profile (PNG/JPEG/WebP by content, 2 MB, `FileStorage`); shown in the student list. `photoUrl` is no longer accepted in the student form request -- only the upload sets it. Staff-only at the time (`student:read`); the portal gained its own photo routes in Round pictures |
| Admit into a section | Class, section and roll number on the admission form; the enrolment happens in the same transaction, so a full section refuses the admission rather than leaving the child unplaced |
| Class in the list | Class and section columns (current session) on the student list and its export, loaded in one query per page |
| Admission details | Previous school (V18), and emergency-contact and may-collect flags per guardian |
| Promotion | `POST /enrollments/promote` and a dialog on the section roster: later sessions only, next class and same section suggested, untick students held back, capacity checked for the whole group, skips reported with reasons. This session's enrolments are left untouched |
| Phone numbers | `@PhoneNumber` (7-15 digits, one leading +) on student, guardian and staff phones, mirrored in the forms. The old pattern let a doubled number through |

Dev data: the doubled "RaviRavi RaoRao" guardian (and its portal login) in *Demo Public
School* was corrected to "Ravi Rao", +91 98450 12345.

Both of this step's gaps -- a portal route for the child's photo, and photos for staff --
were closed later: staff photos in STEP 2E-a, the portal's photo routes in Round pictures.

### STEP 2C — Fees — **COMPLETE**

| Piece | What was built |
|---|---|
| Late-fee rule | Fee setup → *Late fee and bank*: none, a fixed amount once, or an amount per day; grace days; a cap per invoice. Stored in `fee_settings` (V19, NUMERIC money, RLS) |
| Applying it | The fine is **recomputed, never added to**, so running twice charges nothing extra. Runs when the rule is saved, from the existing "refresh overdue" endpoint, and nightly per school in the school's own timezone (`LateFeeJob`, hourly wake-up, once per school day). A fully paid invoice is never touched again; a fine is never lowered below what has been paid towards it |
| Exemption | A concession can be ticked **"also exempt from late fee"** (`student_concessions.exempt_late_fee`). While it is active the student is fined nothing; granting or removing it corrects their unpaid invoices at once. A 0 concession is an exemption with no discount |
| Waiver | "Waive late fee" on an invoice (`fee:waive`), with a required reason kept on the invoice. A waived fine stays at zero; refused once any of the fine has been paid |
| Receipt | `/print/receipt/:id`: parent and school copy on A4, letterhead with logo, class, section and roll, invoices paid, amount in figures and in Indian words (lakh, crore), method, reference, received by, signature line. Linked after saving, on recent receipts and on the Receipts list |
| Voucher | `/print/voucher/:id` and `/print/vouchers?period=…` (every unpaid voucher for a month, by campus, class or section, in class and roll order): three copies on landscape A4 with the bank details, UPI ID, the amount from the first late day and the rule in words. No barcode |
| Payment date | "Date received" on the collection form; a reversal is dated the school's today |
| Section | Section choice when generating invoices |
| Daily collection | `/fees/daily`: one day's receipts by collector and by method, reversals as negatives, with a printable sheet carrying signature lines |
| School's today | `SchoolClock`: payment dates, overdue, late fees and defaulters use the school's timezone, not the server's UTC |

**Firm rule, now tested:** an overdue or unpaid fee never blocks attendance, marks, results or
portal sign-in. Nothing outside the finance screens reads fee status (the portal only shows
the balance); `FeeStatusNeverBlocksTest` proves it with a fined, overdue child.

Not done: online payment (UPI/Razorpay), SMS receipts, a discount typed at the counter,
three vouchers to a page, and expenses / cash in hand on the daily sheet.

### STEP 2E-a — QR staff check-in — **COMPLETE**

Owner decision, 2026-09-29: staff check in by showing their ID card to an administrator's
phone, with as few taps as possible. Students stay on the manual register.

| Piece | What was built |
|---|---|
| Card token | `staff.checkin_token` (V20): 128 random bits, never an id; the QR code carries `SMSTAFF1:` + token. "Issue new card" replaces it and the old card stops working at once. Only `staff:update` can see it; the staff list and profile never carry it |
| Scan screen | `/scan`, one tap from the menu (`staff_attendance:mark`), full screen, camera on at once and never off. A card is marked with no button: Present, or Late after the school's "late after" time. Name, photo and designation flash for 0.9 s (green in, amber "already marked" with a double beep, red refused), then the screen is ready again. A running "N marked present today". The same card held up is sent once (4 s guard); the next card goes straight through |
| Proxy check | Settings: the school's internet addresses (single or CIDR, IPv4/IPv6) and/or its GPS position and radius. Either passing is enough; with none switched on, scans are accepted. GPS error is allowed for up to 100 m. A refused scan names nobody. It stops a photo of a card being scanned elsewhere, not a colleague carrying someone's card -- the photo is for that |
| Register by hand | `/staff/attendance`: every active staff member with their status, check-in time and "Scanned"; mark by hand, "mark everyone not marked as absent", no future dates. Someone marked absent who then scans in is checked in. A hand correction keeps the scanned time |
| Photos and ID cards | Staff photo upload (the student photo card is now a shared `PhotoCard`). `/print/staff-card/:id` and `/print/staff-cards`: bank-card size, ten to an A4 sheet, with photo and QR code |
| Permissions | `staff_attendance:read` and `staff_attendance:mark`, given to SCHOOL_ADMIN; settings need `school:configure` |
| Tests | Backend: on time and late, the school's cutoff, duplicate, twenty in a row, not-a-card, replaced card, inactive staff, absent then arrives, location and network checks, bad settings, register, schools kept apart, permissions, token never on the profile; `SiteCheckTest` for addresses and distances. Frontend: scan logic, the scan screen with a stand-in camera, the register, the card panel. Browser: `e2e/staff-checkin.spec.ts` feeds Chromium a camera video of 20 real ID cards with a GPS position at school -- **all 20 marked in 23.7 s** with nothing touched, and the loop shows "Already marked" |

Found and fixed on the way: a stopped scanner switches off the stream on its video 300 ms
later, so a scanner restarted on the same element lost its camera; each scanner now gets a
`<video>` of its own.

Deployment notes: the camera and GPS need **https** on a real phone (localhost is fine for
development). The network check compares the address the server sees; behind a reverse
proxy, only that proxy may be trusted to pass the real address on. Sound starts after the
first tap on the screen (a browser rule); the coloured flash works from the first scan.

Not done: student ID cards, notifying late or absent staff, a staff attendance report,
campus and category filters on the register, biometric devices.

### STEP 2E-b — Staff salary — **COMPLETE**

A salary slip for each staff member each month, worked out from the staff register.

| Piece | What was built |
|---|---|
| The rule | `payroll_settings` (V21): a day's pay is basic ÷ days in the month (default) or ÷ the school's working days; optionally every N late arrivals cost a day (off by default). Weekly offs, holidays (school-wide or the person's campus) and leave are paid. Absent costs a day, a half day half. A working day nobody marked is paid and counted, so the register can be put right first. Days before the joining date are not paid. The cut is worked out once and rounded once to the paisa, and never exceeds the basic. All in `SalaryCalculator`, pure arithmetic |
| Generate | `Generate salary for <month>` makes a draft for everyone active or on leave who had joined by the month's end. Generating again works drafts out afresh and keeps their bonuses; issued and paid slips are never touched. No basic salary: skipped, with the reason. No month that has not begun. One person's slip on its own, for someone who left during the month |
| The slip | `salary_slips`: number `SAL-<year>-<n>`, the counts and the rule copied onto it, so an old slip shows what was paid. `salary_slip_lines`: bonuses and deductions with the clerk's own label. A deduction larger than the pay left is refused; the database also holds net = basic − cut + bonuses − deductions |
| Issue, pay, cancel | Draft → Issued (locked) → Paid. "Issue all" for the month. Paying needs a date not in the future, and a reference for anything but cash, and records an expense under "Staff salaries". An issued slip can be cancelled with a reason and the month generated again; a paid one cannot (put right next month). A draft can be deleted |
| Screens | `/payroll` (Finance → Staff salary): month picker, totals (net, paid, still to pay, slips of staff on the payroll), the slips, and a dialog with the attendance, the pay worked out line by line, bonuses and deductions, issue, pay, cancel. Settings card at the foot. `/print/salary-slip/:id` and `/print/salary-slips/:month`: A4, one to a page, letterhead, photo, attendance, earnings and deductions, net pay in figures and in rupees in words, signature lines; a draft prints marked "not final" |
| Permissions | `payroll:read` and `payroll:manage`, for SCHOOL_ADMIN and ACCOUNTANT. Teachers and other staff see nobody's pay. `payroll:read` may load a staff photo, for the slip |
| Tests | Backend: `SalaryCalculatorTest` (10: full month, absent, half day, leave and late, offs paid, unmarked paid, joining mid-month on both bases, the late rule, rounding, never below zero); `PayrollTest` (17: from the register, skipped, leaver, refresh keeps bonuses, issued locked, holiday, the school's rule, no future month, lines, issue and pay with the expense, pay rules, issue all, cancel and generate again, delete draft, printout, schools kept apart, permissions). Frontend: generate, bonus and issue, pay, read-only, the printout. Browser: `e2e/staff-salary.spec.ts` |

Not done: staff seeing their own slips in the portal, telling staff by SMS, tax, PF and ESI,
a salary report with export. (Loans: STEP 2E-c.)

### STEP 2E-c — Staff loans — **COMPLETE**

Interest-free advances to staff, repaid from salary.

| Piece | What was built |
|---|---|
| A loan | `staff_loans` (V22): number `LN-<year>-<n>`, amount, monthly instalment (given, or the amount over a number of months rounded up to the rupee), first month to deduct, reason. Requested → Approved → Closed, or Rejected / Withdrawn with the reason. Only staff on the payroll can borrow |
| Approval | `loan:approve`, for SCHOOL_ADMIN only (owner decision, 2026-10-01): an accountant records requests and repayments with `payroll:manage` but cannot approve. Approving records how the money was handed over (date, method, reference for anything but cash) as an expense under "Staff loans" |
| From salary | Generating a month adds "Loan repayment LN-…" to each draft slip (`salary_slip_lines.loan_id`), oldest loan first: the instalment, never more than is left (counting what other drafts have set aside, so two drafts never take the same money), never more than the pay left, so net pay stays at zero or above and the loan runs longer. A repayment line is not removed by hand: "Skip this month" (`staff_loan_skips`) takes it off and generating again keeps it off; "Deduct it after all" brings it back. The slip and its printout show what is left on the loan after the month |
| The balance | Never stored: counted from issued and paid slips plus repayments by hand (`LoanLedger`). It closes itself at zero, and a cancelled slip gives its instalment back and reopens a loan it had closed. Repaying by hand (`staff_loan_repayments`) settles early; a draft that would then take more than is left cannot be issued until the month is generated again |
| Screens | `/payroll/loans` (Finance → Staff loans): filter by waiting, being repaid, repaid; New loan; a loan's dialog with amount, instalment, repaid, left, every deduction month by month with the balance after (drafts shown as such), months skipped, and approve / reject / withdraw / repay by hand by permission |
| Repayment receipts | Each repayment by hand gets a receipt number `LR-<year>-<n>` from the school's counter (V23 numbered the ones already recorded). Straight after recording, the dialog shows "Repayment recorded. Receipt LR-…" with **Print receipt**, as fee collection does; each repayment in the history can be reprinted. `/print/loan-receipt/:id` reuses the fee receipt's paper and letterhead: staff copy and school copy with a cut line, receipt number, date, staff name and employee number, loan number, amount in figures and in words, how paid and the reference, who received it, what is left on the loan after it, and an authorised signature line. A salary deduction has no separate receipt: the salary slip is its record |
| Tests | Backend: `LoanTest` (17: receipt numbers in order and in the history; the receipt's contents, including amount in words, who received it and what is left after a salary deduction and this repayment; another school and a teacher cannot print it; instalment from months, bad requests, approve with the expense, not approved is never deducted, month by month to closed with the history, drafts share, capped by pay, skip and take back, not removed by hand, cancel reopens, settle by hand and the draft that cannot then be issued, repayment rules, schools kept apart, accountant cannot approve). Frontend: approve, accountant cannot, history and repay by hand with the Print receipt bar and reprint links, the receipt printout, new loan, skip on the slip. Browser: `e2e/staff-loans.spec.ts`, which repays ₹1,000 by hand and checks the printed receipt |

Found and fixed on the way: a slip's "left on the loan after this month" first counted
repayments by hand by the date paid, so an August slip generated in October ignored ₹1,000
repaid in September and showed ₹1,000 too much owed. It now counts everything recorded by the
time the slip is issued (by now, for a draft), and the loan's history lists entries in the
order they were recorded, so the slip, the receipt and the history agree.

Not done: staff asking for a loan themselves in the portal, interest, a printed loan
agreement. A repayment by hand is kept on the loan but is not in the cash book (there is no
other-income ledger yet).

### STEP 2E-d — Staff attendance reports — **COMPLETE**

Two reports in the report hub, under a new "Staff" group, each with CSV export:

| Report | What it shows |
|---|---|
| Staff attendance summary | Per active staff member for a range: working days, present, late, half day, absent, leave, not marked, attendance %, average entry time, days scanned |
| Staff attendance, day by day | One row per person per working day: date, day, status ("Not marked" where there is none), entry time, scan or by hand |

Working days follow salary's rule: the school's week, less school-wide holidays and the
person's campus holidays, and nothing after today; marks on a Sunday or a holiday are left out.
The percentage is over the days marked with leave set aside, a half day counting half, and a
dash rather than 0 when nothing was marked. At most 93 days at a time. Needs
`staff_attendance:read` (school admins); the hub and its menu item now open for that permission
too. The Staff attendance page links to Reports.

Tests: `StaffAttendanceReportTest` (5: the summary, day by day, the range limit, schools kept
apart, permissions); the hub groups them under Staff.

### STEP 2D-a — Admin dashboard — **COMPLETE**

The dashboard now has the reference's figures. Each block is its own endpoint with its own
permission, so the page asks only for what the role may see.

| Piece | What was built |
|---|---|
| Money | `GET /dashboard/money` (`report:financial`): fees collected and money spent today, this month and this financial year (from 1 April); the month's net (collected minus spent -- not called profit, as in the finance overview); dues as a count of unpaid invoices and the amount. Twelve months for the charts: collected and spent by date, and each billing month's fees paid and unpaid |
| People | `GET /dashboard/students` (`student:read`): active students as boys, girls and other; parents of active students counted once, and how many have an active portal login. `GET /dashboard/staff` (`staff:read`): active staff by gender |
| Class by class | `GET /dashboard/classes` (`attendance:read`): every section's strength in the current session and today's present (present, late or half day), absent, leave and not marked, with totals. "Not taken" on a section nobody has marked. `GET /dashboard/class-fees` (`report:financial`): the month's fees per section (by current enrolment) -- billed, paid, balance -- totalled on the server. A teacher sees the register columns, an accountant the fee columns, an administrator both |
| Charts | Plain SVG, no library: collected against spent for twelve months, fees paid on unpaid for twelve months, and today's staff attendance as a ring (from the existing staff register, `staff_attendance:read`). Each chart carries its figures as a table for screen readers; bar sizes are the only place money becomes a number |
| Live | The figures are fetched afresh on each visit (stale time 0), so a payment, expense or register recorded elsewhere shows as soon as someone comes back |

"Today" is the school's (`SchoolClock`); nothing is stored and there is no migration. All grouped
queries (one per figure, none per section), each over the caller's school only.

Tests: `DashboardFiguresTest` (8: money for today, month and year with the net and dues;
twelve months each in its own month; the financial year; students, parents and logins, staff;
the class table with totals and no future date; fees per section totalled; another school
never counted; a teacher gets registers but no money, an accountant money but no registers).
Frontend: teacher, administrator, accountant, a panel error, and an empty year. Browser:
`e2e/dashboard.spec.ts` -- a new school with dues and an untaken register; a register, a
payment and an expense recorded "on another phone"; back through the menu, every figure has
moved; no sideways scroll at 360 px.

Found and fixed on the way: signed out after a page reload, now and then. Refresh tokens
rotate, and React runs start-up effects twice in development, so a reload sent the same refresh
token twice at once; when the second arrived after the first had rotated it, it was refused and
the session ended. It showed as the first-steps browser journey failing at a random step. Both
runs now share one refresh (`AuthProvider`, with a test in strict mode). Production runs the
effect once, but two runs must never cost a session.

Not done: the teacher's and accountant's own dashboards (rows 6 and 7 of REFERENCE_ANALYSIS 12.4: study material,
diary and per-accountant figures), the workspace campus choice on the dashboard (it counts the
whole school), and "expected" on the class table.

### STEP 2D-b — Six reports, and Excel and print on the hub — **COMPLETE**

| Report | Columns | Permission |
|---|---|---|
| Expenses | date, category, description, vendor, reference, method, campus, recorded by, amount; a category on its own (any case) | `report:financial` |
| Paid invoices | invoice, month, student, admission no, class, amount, paid on -- the day of the last payment towards it that still stands; by class | `report:financial` |
| Discounts | invoice, month, student, admission no, class, concession, late fee waived, waiver reason; by class | `report:financial` |
| Salary | a month's slips: present, absent, late, half day, leave, basic, attendance cut, bonuses, deductions (loans included), net, status, paid on. Cancelled slips listed, never totalled | `payroll:read` (Staff group) |
| Admissions | admitted between two dates: admission no, name, gender, date of birth, class and section this session, admitted on, previous school, primary parent's phone; boys and girls | `report:academic` |
| Accounts summary | month by month, at most 24: fees collected, loan repayments by hand, total in, expenses (salary paid and loans handed over included), net | `report:financial` |

Every report has its totals above the rows and a CSV that streams without a limit, as before.

**The waived amount (owner decision, option a).** V25 adds `invoices.fine_waived_amount`:
waiving now keeps the fine it clears, so the discounts report totals it. Waivers before V25
show "Not recorded" and are counted in the summary ("Waivers with no amount recorded"), never
guessed.

**Excel and print on the hub.** Under a result, *Excel* (a real .xlsx: money as numbers with two
decimals, counts as numbers, the totals under the rows) and *Print or save as PDF* (the totals
above, money in rupees). Both reuse the list exports from STEP 2A and hold the rows on screen;
when the screen was cut short the notice says so and points at CSV. Columns now say whether
they are money (`ReportColumn.money`). Report forms take a month (`MONTH`) and free text
(`TEXT`) as well as dates and pickers.

Tests: `MoneyAndAdmissionsReportsTest` (9: each report's rows and totals, a category on its
own, part-paid invoices left out, a waiver from before V25, bad months and ranges, schools kept
apart, a teacher runs admissions but no money, an accountant money and salary but not
admissions); the catalogue tests now include the six. Frontend: month and text inputs, Excel
and print from a result, the cut-short notice, totals in print. Browser: `e2e/reports.spec.ts`
runs Expenses, downloads the .xlsx and checks it is a workbook, and reads the print page;
no sideways scroll at 360 px.

Not done: a balance sheet per account (there are no accounts), the day-end cash sheet (2D-c).

### STEP 2D-c — Day-end cash — **COMPLETE**

The daily collection sheet (*Fees → Daily collection* and its printout) now closes the day.

| Piece | What was built |
|---|---|
| Dated, said plainly | Screen and paper both say the sheet shows the payments, expenses and staff loan repayments **dated** this day, so an entry made later with this date appears on it (owner's addition) |
| Cash for the day, to hand over | Per person: fees in cash, loan repayments in cash, paid out in cash, and what to hand over -- with a total row and, on paper, a signature line each. Labelled as this day's cash only, not the total in the drawer, and not counting UPI, card, cheque or bank transfers (owner's addition). A minus means more cash went out than came in |
| Reversals | A reversal is a minus receipt dated the day it was done, by the original method, credited to whoever did it: it comes off that person's cash on that day, and the original stays on its own day (owner's addition; tested) |
| Expenses and repayments | The day's expenses (category, description, method, recorded by) and staff loan repayments by hand (receipt, staff, loan, method, received by), each totalled. An expense counts against the person who recorded it |
| Campus | With a campus chosen: its students' receipts, its expenses, and repayments by its staff. Expenses with no campus count only under All campuses, and the sheet says so |
| Permissions | `GET /finance/collections/daily/cash` needs `report:financial` (school admin, accountant); the receipts part of the sheet still needs only `invoice:read`. Staff names and loan numbers need `payroll:read`; without it a repayment reads "Staff loan" |

No migration: payments, expenses and repayments already record date, method and who. The sheet's
receipts and the day's cash read the same query (`PaymentService.paymentsOn`), so they always agree.
A day with expenses but no receipts still shows its cash and can be printed.

Tests: `DayCashTest` (7: cash per person with UPI left out and a minus for the reverser; a cash
reversal counted on the day done and against who did it, the original staying on its day; expense and
repayment lines and totals; one campus; repayments without staff names for a role without payroll; a
teacher and a future day refused; schools kept apart). Frontend: the dating note, the hand-over table
and its wording, "Staff loan" without payroll, the campus note, a day with only expenses, and on paper
one signature column on the cash table. Browser: `e2e/day-end-cash.spec.ts` takes cash and UPI fees,
records a cash expense, hands over a staff loan and takes a cash repayment, and checks the screen and
the printed sheet show -1,600 to hand over; no sideways scroll at 360 px.

### STEP 2F-a — Exam printouts — **COMPLETE**

Paper from the exam data the school already keeps: every printout is assembled on the server from
the papers, marks and register (`exams/print`), and laid out on A4 in the browser.

| Printout | What it holds |
|---|---|
| Date sheet | `/print/exam-timetable/:examId`: every class's papers (or one class's) by date: day, time, subject, room, max marks |
| Admit cards | `/print/admit-cards/:examId?classId=` or `sectionId=`: two to an A4 sheet, in roll order: letterhead, photo, name, admission and roll number, class, the class's papers, signature lines |
| Marksheet | `/print/marksheets/:examId?sectionId=` (`&studentId=` for one): each subject's marks, out of, pass mark, %, grade, result, and the section's highest; a missed paper reads **Absent** (owner's addition) and is left out of the total, which the sheet says; total, percentage, grade, result; teachers' remarks; **attendance for the session so far, up to the exam's end date** -- days attended (a half day counts half) out of the school's working days, holidays out, counted from the student's admission if that is later, and that start date is printed (owner's addition); signature lines and the print date |
| Tabulation sheet | `/print/tabulation/:examId?sectionId=`: landscape, the section in roll order with every subject (AB for absent), total, %, grade, result and position; then the position holders, ties sharing a place (1st, 1st, 3rd) |

**Position on marksheets (owner decision, option a).** A school setting, off by default (V26,
`exam_settings`): with it off the server sends no rank at all, so a marksheet cannot show one. The
tabulation sheet and position holders always show positions; they are for staff. Set under
*Exams → Marksheets* by `exam:manage`.

Permissions: the date sheet and admit cards need `exam:manage` (they are for before the exam, so a
draft exam prints); marksheets and the tabulation sheet need `result:read` and **published**
results. **Fees never block them** (owner's addition): nothing in `exams/print` reads fee status, and
`FeeStatusNeverBlocksTest` now prints the date sheet, an admit card, a marksheet and the tabulation
sheet for a child with an overdue, fined invoice.

Screens: on *Exams*, a paper now takes a start and end time and a room; with papers set, *Print*
offers the date sheet and admit cards for a chosen class. On *Results*, a published section offers
Marksheets and the Tabulation sheet, and each student their own marksheet.

Found and fixed on the way: the position checkbox only ticked once the server answered, and a
re-fetch landing in between could put the old value back; it now ticks at once (cancelling any
re-fetch) and goes back with a message if saving fails.

Tests: `ExamPrintTest` (10: the date sheet in date order with day, time and room; admit cards in
roll order for a section and a class, refused with no class or no papers; marksheets with the
section's highest, Absent and no position by default; attendance to the exam's end, from admission
when later, holidays out; the position with the setting on; the tabulation sheet and top three;
tied positions; unpublished results refused while admit cards still print; a teacher prints
marksheets but not admit cards, an accountant neither; schools kept apart); the fee-status test as
above. Frontend: each printout, positions on and off, the setting. Browser:
`e2e/exam-prints.spec.ts` sets papers with times and a room, enters and publishes marks with one
absence, prints the date sheet, admit cards, marksheets and tabulation sheet from the screens, then
switches positions on and sees "1 of 3" on the marksheet.

*Changed 2026-10-05 (owner):*

- **Incomplete.** A result with any paper marked Absent is **Incomplete** -- not Pass or Fail --
  everywhere a result is shown: the Results page, the parent and student portal, the marksheet, the
  tabulation sheet and the result summary report. One rule on the server (`ResultOutcome`: PASS,
  FAIL, INCOMPLETE, NO_MARKS), carried on every result as `outcome`, so they cannot disagree. An
  Incomplete student has no position ("—") and is not a position holder; the others are ranked
  among those who sat every paper, so an Incomplete result moves nobody. Entering the missing marks
  ranks the student and gives a Pass or a Fail -- **before publishing only**: publishing is terminal
  (`ExamStatus.PUBLISHED` cannot move to any other status, and its marks are read-only), so on a
  published exam an Absent paper stays Incomplete until a school admin corrects it (below). The
  "left out of the total" note stays.
- **Attendance wording.** With no marks in the register in the period the marksheet says
  "Attendance not recorded"; with only some days marked, "X present of Y recorded days", so a day
  nobody marked is never counted as an absence; with every working day marked, "X present of N days".

Tests: `ExamPrintTest` (an Incomplete result moves nobody; entering the missing paper ranks the
student and gives Pass, or Fail below the pass mark; recorded days, and none for a student with
nothing in the register; Incomplete and unranked on the tabulation sheet); the three attendance
wordings and Incomplete on both printouts in the frontend; the browser journey checks Kiran's
marksheet and tabulation row read Incomplete and he is not a position holder.

Not done: certificates (2F-c), a progress chart and a school stamp on the marksheet. The combined
result across exams is STEP 2F-b, below.

### Correcting a mark on a published exam — **COMPLETE** (2026-10-06)

Publishing stays terminal: normal marks entry is refused, and nothing else about a published exam
can change. This is the one narrow way through.

| Piece | What was built |
|---|---|
| What can be done | Complete a paper marked **Absent**, complete a paper **never entered**, or change an entered mark -- to a mark within 0 and the paper's maximum, at most two decimals. Not: marking someone Absent, changing remarks, papers or the exam. The same mark again is refused |
| Who | `marks:correct` (V27), **school admins only**. An admin linked to the student as a parent or guardian is refused ("This is your own child's result; someone else must correct it"), as nobody acts on their own pay or loan (owner's addition) |
| Reason and record | A reason of 10 to 500 characters. `mark_corrections` (V27) keeps who, when, which student and paper, the old value (a mark, Absent, or not entered) and the new mark. Append-only: the application's database role has no UPDATE or DELETE on it (`REVOKE`), the intent recorded in V5 for audit history |
| Results | Derived on read, so the total, percentage, grade, outcome (an Incomplete becomes Pass or Fail) and positions follow at once on every screen, the portal, the printouts and the report |
| The family | After the change commits, a `RESULT_CORRECTED` notification -- "Result updated: <exam>. A mark in <subject> was corrected." -- to exactly those told at publication, for this student: their portal-enabled guardians and their own login (`AudienceResolver.familiesOf`, the rule `familiesSittingExam` applies). The marks themselves are not in the message |
| Screens | On *Results*, for a published exam: **Correct** on each row for an admin (paper with what it holds now, new mark, reason, and a note that the family is told); a quiet **Corrected** tag that opens the history (paper, old → new, reason, who, when). The marksheet stays plain (owner decision) |

Tests: `MarkCorrectionTest` (10: completing an Absent paper turns Incomplete into a ranked Pass and
moves the others; correcting a mark changes the total, grade and positions; a paper never entered;
refusals -- short reason, above the maximum, the same mark, an unpublished exam; normal marks entry
still refused after publishing; the record kept, and UPDATE and DELETE refused by the database; the
family told at publication told again, nobody else, and the message names no marks; an admin cannot
correct their own child's mark; a teacher and an accountant refused; schools kept apart).
Frontend: Incomplete with no position, Correct only for those who may, the correction form and its
reason rule, the Corrected tag and history. Browser: `e2e/mark-corrections.spec.ts` publishes with
Kiran absent, completes his paper with a reason, sees him become a Pass and first and the history,
and his mother -- after changing her temporary password -- finds "Result updated" in her
notifications.

Follow-ups (owner, 2026-10-06), done the same day:

- The *Ranked results* list on the Results page is in position order: ties together (by name),
  students with no position -- no marks, or Incomplete -- last (`byPosition`, with a test).
- `e2e/dashboard.spec.ts` shows today's register, so its school now works all seven days and the
  test passes on a Sunday too.

### STEP 2F-b — Combined result card — **COMPLETE** (2026-10-06)

One printed card per student for the session, putting several published exams together (the
reference's "final result card", 19:13; EXM-10). No database change: each exam already stores a
weightage (V11).

| Part | What it does |
|---|---|
| Choosing | *Results* → **Combined result**: every published exam of the session with a weightage above 0 is offered and ticked (owner decision), with its weightage and their sum; drafts and 0-weight exams are not offered. Print for the whole section or one student. Chosen each time; nothing is saved |
| Each subject | Each exam's mark is scaled by its weightage and the sum divided by the weightage of the exams that have a mark in it, so the combined mark is out of 100: Half-Yearly (40) 72/100 and Final (60) 81/100 make 28.8 + 48.6 = **77.40**. Marks of different maxima (Science out of 50 in one exam) scale the same way. The pass mark is combined the same way |
| Weightages not 100 | The same sum divided by the chosen weightages: a weighted average, and the card says "The chosen exams' weightages add up to 70, not 100, so each subject is a weighted average of them" (owner decision) |
| Subject not in an exam | Divided by the weight of the exams that had it, so it is not marked down, and noted ("English was not set in Half-Yearly; it is combined over the exams that had it") (owner decision). A paper not entered is left out, as on each exam's own result |
| Pass, fail, Incomplete | A subject passes when its combined mark reaches its combined minimum, even after failing one exam (owner decision). The result is the shared `ResultOutcome` rule: any subject failing fails it; any included paper marked Absent makes the card **Incomplete**, with no combined mark for that subject and no position |
| Grade and remark | From the school's grade bands, per subject and overall ("B · Very good") |
| Position | In the section by combined percentage, ties shared (1, 1, 3), Incomplete unranked; printed only with the school's position setting on, enforced on the server |
| Attendance | From the session's start (or admission, if later) to the last chosen exam's end, worded as on the marksheet: "Attendance not recorded", "X present of Y recorded days" or "X present of Y days" (`attendanceLine`, now shared) |
| The card | Per subject: each exam's mark ("72.00 / 100.00", "Absent", "Not set"), Combined, Out of, Minimum, Grade, Remarks, Result; the total; the notes; percentage, grade, final result, position, attendance; a black-and-grey progress chart (combined mark per subject, with the pass mark as a line); signature lines and print date |
| Server | `GET /api/v1/exam-prints/combined?sectionId=&examIds=a,b[&studentId=]`, `result:read` (teachers yes, accountants no), tenant-isolated. `CombinedResultService` reads each exam through `ResultService`, so a mark on the card is the mark on that exam's marksheet; the register, letterhead and position setting are shared with `ExamPrintService`. Refused: no exams, an unpublished exam, a weightage of 0, an exam from another session. A chosen exam with no papers for the class is left out and named; with none at all, refused. Nothing is stored; fee status is never read |

All figures are `BigDecimal`, worked to 10 places and printed to 2 (half up); a subject's pass is
judged on the printed figures, so the card never shows 40.00 against a 40.00 minimum as a Fail.

Tests: `CombinedResultTest` (14: the weighted sums with different maxima; a subject not set in
one exam, and its note; the pass rule, including passing combined after failing one exam; grade and
remark; Incomplete with no position; positions only with the setting on, Incomplete unranked; ties
shared; a weighted average when weightages are not 100; attendance to the last exam's end; one
student, and someone not in the section; the four refusals; an exam with no papers left out, and
none at all refused; a teacher yes and an accountant no; schools kept apart).
`FeeStatusNeverBlocksTest` now also prints both overdue children's combined cards. Frontend: the
card's cells, notes and chart; the weighted-average note and both attendance wordings; Incomplete
with Absent and no position; the position when the school prints it; the dialog's defaults, sum,
links for the section and one student, and nothing to print with none chosen. Browser:
`e2e/combined-result.spec.ts` combines a Half-Yearly (40%) and a Final (60%) for three students and
checks Ravi's figures, Asha's Fail, Kiran's Incomplete, positions, attendance and the chart, then
the Half-Yearly alone for Ravi with the weighted-average note.

Not done: showing the combined result in the parent and student portal (owner: later, as its own
step); a school stamp.

### STEP 2G-a — Parent alerts by SMS and WhatsApp — **COMPLETE** (2026-10-06, test mode)

The in-app inbox reaches only parents with a portal login, and most have none. Absence, fee and
result alerts now also go to the **primary guardian's phone** (owner decision), by WhatsApp when
the parent has agreed to it and SMS otherwise. Every message is first a row in an outbox; a
background sender works through it, so a slow gateway never slows the register or publishing.

| Part | What it does |
|---|---|
| Outbox (V28 `message_outbox`) | One row per message: alert, student, guardian, number (E.164), channel, the exact text, status (Waiting, Sending, Sent, **Test — not sent**, Failed, Not sent), provider, attempts, "not before". Tenant-isolated (RLS). A unique key per alert -- `absence:<student>:<date>`, `fee-before:<invoice>`, `fee-overdue-2:<invoice>`, `results:<exam>:<student>` -- so nothing is queued twice: absent, present, absent again on one day is one message |
| Provider switch | `app.messaging.sms.provider` and `app.messaging.whatsapp.provider`, both `test` by default: the message is written and stored as "Test — not sent", and nothing leaves the server. A name with no provider built stops the application at startup, rather than quietly sending nothing. Real providers are one class each behind `MessageProvider`, with keys only in environment variables. Numbers are masked in logs and on screen ("+91 ******2345"); message text is never logged |
| Sender (`MessageSender`, `MessagingJob`) | Every minute, per school under its own tenant: claim due messages (SKIP LOCKED) and commit; send with no transaction open; record each outcome. A failure worth retrying goes again after 2 and 10 minutes, up to 3 attempts; a WhatsApp message that fails for good is queued again as an SMS. A message left "Sending" by a restart is requeued after 10 minutes |
| Who and how (`ParentAlertService`) | The primary guardian only (owner decision). Route per alert: **WhatsApp, else SMS** by default (owner decision), SMS only, or WhatsApp only. Not sent, with the reason in the log: no primary guardian, the parent opted out, a number that cannot take messages (an Indian mobile in any common form becomes +91 and ten digits; a landline cannot), WhatsApp-only without agreement |
| Absence | After the register is saved and committed. Follows the school's existing "tell guardians about absences" setting as well as its own switch |
| Fee reminders (`FeeReminderService`) | Once a school day: **3 days before** the due date, **the day after**, then **weekly**, **at most 3** after the due date (owner decision, all settable). Never for a paid, void or draft invoice. **No overdue reminder for a student with an active late-fee exemption unless the school switches it on** (owner's addition); the reminder before the due date still goes. A missed day is caught up with the latest reminder only. Amounts in rupees, grouped the Indian way ("Rs 1,25,000.00") |
| Results published | One message per child who sat the exam. No marks in the message, as with the correction notice |
| Quiet hours | **9 pm to 8 am** on the school's clock by default (owner decision): a message raised then waits until 8 am; retries too |
| Daily cap (owner's addition) | At most 500 messages a school day by default. Past it, messages are not sent ("Daily limit of 500 messages reached") and the school's administrators get one inbox notification that day; they can raise the limit and send them again |
| Wording (`AlertTexts`) | Fixed in code with fill-in fields, because Indian SMS rules (DLT) need each template registered word for word and WhatsApp templates need Meta's approval |
| Screens | *Settings → Parent alerts* (each alert on or off and its channel, the fee reminder days, overdue reminders to exempt students, quiet hours, the daily limit; says plainly when in test mode). *Communication → Parent messages*: the log -- when, alert, student, parent, masked number, channel, status and reason, the message -- filtered by status and alert, with today against the limit, this month, waiting, a warning when the limit was reached, and **Send again** for a failed or not-sent message (to the number on file now; refused with the reason while it still cannot go). On the student's profile, each guardian has **Opted out of alerts** and **Agreed to WhatsApp** (dated) |
| Permissions | `messaging:manage` (V28), school admins: the settings, the log and sending again. A guardian's choices: `student:update` |

Tests: `ParentAlertsTest` (16: absence to the primary guardian only, and test mode sends nothing out;
once per day; WhatsApp with agreement, SMS only, WhatsApp only without agreement; opted out and an
unusable number recorded as not sent; an alert switched off; results to each child who sat, no
marks; fee reminders on exactly the right days and never twice; none once paid; the late-fee
exemption rule both ways; the daily cap and one warning; retries and the SMS fallback; send again
refused then allowed; the log masks numbers and the summary says test mode; a teacher and an
accountant refused; schools kept apart; an unknown provider stops startup) and `MessagingRulesTest`
(numbers, quiet hours, rupees). Frontend: the settings page saves what changed; the log, its
filters, send again and the limit warning; a guardian's choices. Browser:
`e2e/parent-alerts.spec.ts` records Lata's WhatsApp agreement, changes and saves the settings, marks
two children absent and sees Asha's WhatsApp alert become "Test — not sent" and Ravi's landline
recorded as not sent, with Send again refused.

Not done: real SMS and WhatsApp providers (they need accounts, DLT registration and Meta template
approval); editable templates; SMS to fee defaulters in bulk; delivery receipts; staff messages.

### UI polish — friendly and colourful, no new features (2026-10-16)

From an audit of every menu page, photographed before and after on a demo school (owner request).

| Part | What changed |
|---|---|
| Page headers | Every page wears its menu group's colour and menu icon, found from its address (`pageIdentity.ts`): People violet, Academics blue, Timetable teal, Finance green, Reports amber, Communication pink, Administration slate; the group's name above the title. The portal pages in the school's blue |
| Menu | Groups fold on a long menu (more than 12 items), so every group's name fits a laptop screen; the current page's group is always open; groups opened are remembered on this device. A short menu (a gatekeeper's) never folds |
| Buttons and cards | Red for what cannot easily be undone (Delete, Remove, Archive, Unlink, Stop using, Withdraw, Terminate, Suspend): `dangerOutline` and `dangerGhost`. Summary cards tinted by meaning: collected green, owed amber, spent red, billed blue. Invoice status colours the same in the office and the portal |
| Staff | The students list's coloured row actions: View, Edit profile and, for staff who can sign in, Reset password. Edit profile a main button on the staff and student profiles |
| Timetable | "+ Add lesson" opens a popup (class and section, day, period, subject, teacher, room); empty boxes are a dashed teal "+" that opens the same popup filled in; lessons tinted by subject; breaks marked. "Bell schedule" is now "Period timings", and adding one is a popup |
| Display only | Dates day first (28-10-2026), moments as 16-10-2026, 12:56 pm, months by name (Oct 2026, Sept 2026 in Indian English); phone numbers spaced (+91 98450 20111); salary in rupees; "Rows per page" on one line; plain words (Not taken, Make this month's invoices, Alert settings, Waiting to send, No SMS or WhatsApp alerts, Correct a mark, needs a teacher, the finance and check-in notes); an empty Grade column explained |

Tests: helpers (dates, phones), the folding menu (short menus never fold, nothing stored still works),
page colours, staff row actions, the lesson and period popups; existing tests updated for the new words.
The browser journeys open a folded menu group as a person would.

### STEP 2B-b — Bulk admission from an Excel file — **COMPLETE** (2026-10-16)

The office admits a whole section from one Excel file: *Students → Admit from Excel*, for
whoever may admit a student (`student:create`). Upload shows a **preview of every problem
before anything is saved**; Import admits every row or none (owner decision).

| Part | What it does |
|---|---|
| Sample file | `bulk-admission-sample.xlsx`: a Students sheet (headers, required ones marked *, one example row) and an Instructions sheet. Gender and relationship have dropdowns that still let M or F be typed. **The phone and roll no. columns are formatted as text** all the way down (owner's addition), so Excel keeps a leading 0, a +91 and long numbers as typed. Built from the same column list the reader reads (`AdmissionColumn`), so the two cannot drift |
| The screen | The class and section (one file is one section, as in the reference), the admission date (today by default, never in the future), the file. "Check the file" previews; any change to them makes the preview stale |
| Reading | The first sheet of an `.xlsx`; the header found by its text in the first five rows, columns in any order, in any case, with or without the *; other columns listed as ignored; blank rows skipped; row numbers are Excel's. Dates as an Excel date or DD-MM-YYYY, DD/MM/YYYY, DD.MM.YYYY or YYYY-MM-DD, **never month first**, the year in full. **Gender: M, F, Male, Female or Other in any case** (owner's addition). Relationship: the six, plus grandfather, sister and the like |
| Phone numbers typed as Excel numbers (owner's addition) | Read as the exact digits Excel stored: never 9.845012345E9, never 9845012345.0. 91 and ten digits becomes +91. Ten digits starting 1 to 5 can only be a landline that lost its 0, which is put back; starting 6 to 8 it cannot be told from a mobile number, which is why the sample's phone columns are text. Text that Excel already shortened (9.84501E+09) is refused: digits may be lost |
| The preview | Per row and column, every reason it cannot be admitted, with the rules of a single admission (the same validation): needed columns, bad dates, gender, phone or email, born after the admission date, Parent 2 half filled, the same phone for both parents, a roll no. twice in the file or already taken in the section, the sample's example row left in. For the file: not enough seats in the section, past the plan's student limit. Warnings that do not stop it: the same child twice in the file, a child already in the school with the same name and birthday |
| Parents | **Children sharing a parent's phone number share one new parent** (siblings); one phone number with two different names is an error to fix. **A parent already on file with that number** is shown with their children, and the clerk chooses "the same person" or "someone else"; same name is chosen to begin with (owner decision 2a). Only this school's parents are ever shown or linked |
| Import | Only the file previewed (its SHA-256 must match) and only with no problems left: everything is checked again first. Every row through the single admission (`StudentService.admit`): the plan limit, **admission numbers from the school's sequence in row order** (owner decision 1a), the parents, the enrolment and roll no., in **one transaction** -- a row refused undoes all (owner decision 4a). Parent 1 is the primary contact, for emergencies and pick-up; Parent 2 may pick up. **No portal logins** (owner decision 3a) |
| The file | `.xlsx` only, up to 2 MB and 500 students. An old `.xls` or password-protected workbook, a CSV or a damaged file is refused saying so. A file that unpacks to over 30 MB (a compressed-file bomb) is refused, counting what really unpacks. Formulas are never calculated: the value Excel saved is read. XML DTDs and external entities are off in the reader |
| Library | `fastexcel` and `fastexcel-reader` 0.20.2 (Apache 2.0): small and streaming. `commons-compress` (the version the reader brings) for the bomb check: Java's own zip stream refuses parts the Excel writer legally stores with a trailing size |

Tests: `AdmissionSheetReaderTest` (17: phone numbers as Excel numbers and as text, +91, the lost
0, shortened text; gender in any case; relationship; dates, never month first, a year is not a
date; a roll no. as a number; a formula's saved value; columns in any order under a title; blank
rows; a missing or doubled column, no header; 500 rows and 501; not an xlsx, an old xls, empty,
damaged; over 2 MB, a bomb; the sample reads back; the sample's phone and roll no. columns are
text all the way down). `BulkAdmissionTest` (10: a clean file previewed with nothing saved, then
admitted in row order with siblings sharing one mother and Parent 2 not primary; every row
problem by row and column, the import refused, nothing saved; a child already in the school as a
warning; seats and the plan limit; a parent on file linked only where chosen; another school's
parent never shown nor linkable; a changed file refused; the section filling up after the
preview; the screen's choices; a teacher and an accountant refused). Frontend:
`BulkAdmission.test.tsx` (6). Browser: `e2e/bulk-admission.spec.ts` -- the sample downloaded,
four children with one phone typed as an Excel number, an impossible date shown by row and
column, fixed, the mother on file kept, all four admitted; siblings share one new mother and
Rohan's is the one on file.

Not done: a row that passes every check and then fails while being saved is not tested; every
check is repeated at import and the import is one transaction. Portal logins in bulk; files
other than `.xlsx`; more than one section per file.

### STEP 2C-b — Online fee payment by UPI through Razorpay — **COMPLETE** (2026-10-07, test mode)

A parent pays a fee by UPI from the link in a fee reminder or **Pay now** in the portal. Each
school uses **its own Razorpay account** (owner decision), so the money goes straight to it. The
payment becomes a **normal receipt**, but only when the gateway itself says the money was taken --
**never from the browser** (owner's requirement).

| Part | What it does |
|---|---|
| Pay link | One per invoice, `https://…/pay/<token>`: an HMAC of the invoice id with the server's key, 128 bits, the same in every reminder, nothing secret stored. Only its SHA-256 is kept, in `pay_link_index` (V29), with the school and invoice -- the one table without row-level security, because the public page has no signed-in school; it holds no names or amounts. Everything after runs under that school's tenant |
| Pay page (public) | The school, the student shortened ("Asha R."), the fee, the invoice, and the amount due **now** (a late fee added since the reminder is included). Paid, Refund due, not payable and online-payment-off each say so. **Full balance only** (owner decision) |
| Starting | A Razorpay Payment Link for exactly the balance in **whole paise** (owner's addition: Rs 1,234.56 is 123456; a part of a paisa is refused, never rounded), INR, UPI only, no part payment, Razorpay's own SMS/email off, 30 minutes. The same link is reused while the amount is unchanged; otherwise older links are closed (`payment_link_attempts`, V29) |
| Confirmation | Razorpay's **webhook**, accepted only when `X-Razorpay-Signature` is the HMAC-SHA256 of the exact body with the school's webhook secret, compared in constant time; a wrong signature is 400 and nothing is done. A safety net every 10 minutes asks Razorpay's API, server to server, about links opened over 30 minutes ago and never confirmed. Back from the gateway, the page shows "Confirming…" and asks the server for two minutes; it never reads the `razorpay_*` values in the address |
| Checks | Captured; through a link this school created; INR; exactly the paise the link asked; the invoice still owes exactly that. All true: a receipt -- next number, method **Online**, reference "UPI pay_…", received by **Online** (credited to nobody, so never in a person's day-end cash, whoever is signed in) -- the invoice paid, and the parent sent "Payment received, Receipt RCP-…" (2G-a, by the fee reminders' channel, its own switch). Any false: the **whole payment is Refund due** with the reason and the administrators are told in their inbox (owner decisions, including money taken but failing a check: kept, never ignored). Each gateway payment is handled once (`online_payments`, unique per school and gateway id; DELETE revoked) |
| Refunds | Done in Razorpay's dashboard; **Mark refunded** here records how and by whom. Reversing an online receipt does not return the money |
| School settings | *Settings → Online payments* (`payment_gateway:manage`, school admins): key id, key secret and webhook secret -- the secrets **encrypted (AES-256-GCM)** with `PAYMENTS_ENCRYPTION_KEY` from the environment, never shown again (only "set, ending 4321"), never logged; the webhook address to give Razorpay; **Allow live payments** needed before an `rzp_live_` key is used; **Test the connection**. The list of online payments with their receipt or reason |
| Switch | `app.payments.gateway`: `simulated` (default; no internet, no money -- its UPI page makes the server deliver a webhook signed exactly as Razorpay's, so the real checks run) or `razorpay`. Any other name stops the application at startup. Without `PAYMENTS_ENCRYPTION_KEY`, online payments are unavailable |
| Rate limits (owner's addition) | Per address, a minute: the pay page 60, starting a payment 10; the webhook 300 per school. In memory, per server; 429 beyond |
| Fee reminders | Carry "Pay online: <link>" while the school takes payments online. That wording must be registered as its own DLT template when real SMS starts |

Tests: `OnlinePaymentTest` (15: whole paise including 1234.56; signatures, a changed byte, another
secret; the rate limit; secrets encrypted and never shown, live keys need permission; settings
refused to a teacher and an accountant; the pay page and its stable link, an invalid token; the
exact paise asked, the link reused, a new one when the balance changes; paid -- an Online receipt
credited to nobody, the invoice paid, the parent told; the same webhook twice; a wrong signature, a
tampered amount, another secret, no signature; Refund due for a wrong amount and an unknown link,
nothing for an uncaptured payment, admins told; paid at the counter meanwhile, then marked
refunded; reconciliation through the gateway's API after 30 minutes; schools kept apart; the
reminder's pay link only while on); `OnlinePaymentConcurrencyTest` (50 invoices paid at the same
moment: receipts numbered exactly 1 to 50, each invoice paid once by one receipt, one record and
one "Payment received" each; the same message delivered twice at once: one receipt, the other
answered Duplicate -- before a per-payment lock was added it failed on the unique key, which the
gateway would have retried; paid at the counter and online at the same moment, ten times, both
orders: exactly one applied, the invoice never past zero, the online one otherwise Refund due with
the admins told, a refused counter payment told why -- before every payment locked the student's
invoices first, the online side failed on the invoice's version instead of becoming Refund due).
V30 then makes the database refuse an invoice balance below zero too (`ck_invoices_balance_not_negative`;
no existing row broke it), tested in `FeeServiceTest` with a write that goes around the services.
Frontend: the pay page, coming back without trusting the
address, paid and refund-due states, an invalid link; the simulated checkout; settings never
showing a secret and saving only what was typed; the payments list and Mark refunded. Browser:
`e2e/online-payments.spec.ts` -- the admin enters test keys and turns it on, a forged webhook is
refused, the mother presses Pay now in the portal, pays Rs 1,234.56 on the simulated UPI page and
comes back to "Paid" with the receipt number; the receipt is Online, the payment recorded from
the webhook, and "Payment received" queued for her.

Checked by hand later against Razorpay's own test mode (needs a public address for the webhook):
set `PAYMENTS_GATEWAY=razorpay` and `PUBLIC_API_BASE_URL`, enter `rzp_test_` keys, add the webhook
for `payment_link.paid`, and pay with Razorpay's test UPI id. Not done: cards and netbanking,
refunds through the API, settlement reports, a parent wallet for credit.

### Round pictures — photos everywhere, always circular (2026-10-17)

Pictures were already uploaded and stored; what was missing was that they looked right
wherever they appeared, and that the portal could show them at all.

| Part | What was built |
|---|---|
| A circle that crops, not an image that stretches | `PersonPhoto` now puts the picture inside a fixed round `<span>` that hides the overflow, and the `<img>` fills it from the centre. Before, a wide or tall upload could be squashed into the frame instead of cropped by it. `SchoolMark` does the opposite on purpose: `object-contain` inside a white circle, because a logo must never be cropped |
| My own photo in the top bar | `GET /me/photo` -- the signed-in person's staff photo, or a student's own. **No id parameter**, so it cannot be pointed at anyone else; `404` when there is none, which is the ordinary answer for a parent and is shown as initials, not an error |
| The school's mark | `SchoolMark` replaces the hardcoded graduation cap in the menu and on phones. The logo comes from `schoolLogoUrl` on the signed-in user, so replacing it updates the shell at once; the cap remains the fallback while it loads, without a logo, or if the fetch fails |
| The portal | `GET /portal/me/photo` and `GET /portal/children/{childId}/photo`, through the same check as every other child page. Profiles and dashboard cards carry the versioned address instead of the `null` left as a placeholder when the portal shipped |
| Cache correctness | Photo addresses carry `?v=` from the storage key, so a replaced picture is never served from a stale cache. `/me/photo` has no version to key on and is therefore `no-cache, private` -- revalidated on each visit rather than pinned. Uploading through `PhotoCard` also invalidates the top bar's own query, since it may be a picture of you |

Tests: backend `PortalPhotoTest` (4) -- a parent gets their child's photo from the versioned
address the profile and dashboard give; **another family's child, a child since removed and
another school's child are all equally not found**; a student gets their own; `/me/photo` is
only ever the caller's own. Frontend `RoundPictures.test.tsx` and `SchoolMark.test.tsx` (26
with the two shell suites) -- square, wide and tall uploads all fill a fixed circle, initials
stay round, the logo is fitted and named for a screen reader in the collapsed menu. Browser:
`e2e/round-pictures.spec.ts` measures the frames as actually drawn, with a square, a wide and
a tall upload, rather than asserting on class names.

### Office polish — staff search, two sign-in doors, the attendance ring (2026-10-17)

Four things the owner asked for in one pass. Two were built as asked; two were built
differently, with the reason recorded here rather than in a commit message nobody re-reads.

| Part | What was built |
|---|---|
| Search finds staff too | The header box is now `GlobalSearch`, not `GlobalStudentSearch`: students by name, admission number or a parent's phone, **and** staff by name, employee number, phone or designation, under separate headings, with one keyboard path through both. Each kind is queried **only if the viewer may read it** — a teacher without `staff:read` never sees staff matches, and the placeholder says "Search students" rather than promising what it will not return |
| Two sign-in doors | `/login` for the office, `/portal/login` for families, each with its own wording, artwork and cross-link. A signed-out visitor to a portal page now returns to the portal door, and an automatic sign-in that fails after a password change returns a portal account there too |
| Students today, as a ring | The dashboard's "Present today" tile states one number; the new ring says what that number hides. **An absence and a register nobody has taken are not the same thing**, and a present-out-of-strength bar cannot tell them apart |
| Pie charts | Used where a part-to-whole with three to six parts is the actual shape of the data, and **not** used for the fee split, which is one ratio against a total — a two-slice pie. That stays a Progress meter |

#### The doors are separate; the check is not

`SignInForm` is one component used by both pages. The request, the validation and the error
handling live there, so neither page can add a message of its own about who an account
belongs to.

> **The obvious version of this feature is a security bug.** A staff page that refuses a
> parent with "this is a parent account, use the portal" is friendlier and tells an attacker
> that the address exists and what it is — undoing the identical-error rule Phase 3 built and
> tested. A parent who signs in at the staff door is therefore accepted and routed onward by
> `ProtectedRoute`, which is a client-side convenience; the server never varies its answer.

`SignInDoors.test.tsx` asserts the non-negotiable part: both pages call the same function
with the same arguments, and both render the server's refusal verbatim with nothing added
matching `/parent|staff|portal|wrong page|account type/`.

#### A redirect that hung the browser

Sending portal visitors to `/portal/login` looped: the portal route tree swallowed
`/portal/login`, the guard found no session, and sent it to itself. `PortalRouting.test.tsx`
did not fail — it **hung**, which is why a green-looking suite was quietly reporting 54 of 55
files. The guard now falls back to `/login`, which is public and ends the chain, and a test
covers reaching the portal door signed out.

#### No charting library

Recharts was installed and then removed. The dashboard already draws its charts as plain SVG,
with a comment explaining that two bar charts and a ring do not justify a library in every
visitor's download — and a `Ring` component that already did everything a pie chart needs.
Adding a dependency to duplicate working code would have broken the project's own rule
against dependencies without a reason. `Ring` was extended instead: hairline gaps between
slices, a share per legend row, and a hover title per slice.

#### Two things found by looking at the rendering, not the tests

**Leave was amber and sat too close to the absent red** — measured ΔE 14.0 against a floor of
15, meaning the two were hard to tell apart before colour-blindness is even considered. Leave
is now blue, which is also more honest: authorised leave is not a warning. Green/blue/red
measure clear on every check.

**The legend truncated "Not marked" to "Not m..."** because the ring used a *viewport*
breakpoint to decide a *container* question. The same component sits in a wide column on one
dashboard and a 290px side column on another, and the viewport says nothing about which. It
now uses a container query, and the legend is a single column so nothing is ever clipped.

### Compact dashboard (2026-10-17)

The dashboard spent its first screen on decoration. A ~180px gradient banner restated the
date and the reader's own name; a full-width trial banner restated one number every day; five
stat cards wrapped onto two rows. Owner's brief: make it compact, and make everything that
matters fit a 1366x768 laptop without scrolling.

| Part | What it is now |
|---|---|
| Banner | 112px: the school mark, a greeting with a sun/cloud-sun/moon icon, a line of live figures, and date and session as chips |
| Trial | A small amber badge beside the session in the top bar, opening a popup with the plan, the end date, campuses and active users. Replaces a full-width banner on the dashboard |
| Stat cards | `MiniStat`, about 80px: five across a laptop, two across a phone, never a second row on either |
| Below, left | The two rings side by side, then **Needs your attention** -- the five things most worth acting on, worst first |
| Below, right | **Quick links**: six labelled icon tiles, three across, two rows |
| Every page | **"+ New"** in the top bar, the same shortcuts, creating actions first |

#### One list, two places

`components/layout/shortcuts.ts` holds the eight jobs people come here to do. The Quick links
grid and the "+ New" menu both read it, so they cannot drift into offering different things.
A `quick` flag picks the six the panel shows; **Staff attendance and Daily collection are not
among them and have lost nothing** -- both are still in "+ New" and in the menu, and the staff
register additionally has its own button inside the staff ring. The test proves the
distinction rather than asserting a count: an administrator holding `staff_attendance:read`
and `invoice:read` still sees neither in the panel.

> **The strip carried them too, at first.** That put three copies of one list on screen at
> once, and the owner cut the strip's row (2026-10-17). The shortcuts module stayed: the
> point of it was never the third copy.

#### The banner came back, and had to earn its height (2026-10-17)

The greeting went banner -> two-line strip -> one 38px line -> banner again, at the owner's
request: blue-to-teal, 110-130px, with the school mark, a time-of-day icon and chips.

**What makes this one different from the banner that was cut is the facts line.** The first
banner said the date and the reader's own name, which they already knew; this one states
students, staff and how many registers are still unmarked, each included only when that
figure was actually fetched for this reader. A teacher has no `staff:read`, so the staff
count is absent rather than zero, and `DashboardPage.test.tsx` asserts both halves of that:
the teacher's banner matches `not.toHaveTextContent(/staff/i)`, the administrator's shows
the full line.

The mark reuses `SchoolMark`, which already resolves the logo, versions its URL and falls
back to the cap. It gained an `lg` size and an `onColour` variant -- on a blue banner the
old fallback, a blue gradient circle, would have all but vanished.

**Contrast was measured, not assumed.** The page was screenshotted, the gradient sampled
where the text actually sits, and white-on-it computed: **5.32:1** behind the facts line.
The chips first came out at **3.69:1** -- below AA for 12px text, because a `bg-white/15`
pill *lightens* what is behind it. Swapping to `bg-black/20` took them to **6.08:1**.

#### The rings carry the action; the list below stopped repeating it

Each ring card ends in a full-width button -- **Take attendance**, **Mark staff attendance**.
With those in place, the two attention rows that said "1 class has no register today" and
"1 staff not marked today" were a second copy of a count already stated by the ring above
them and a third by the "Present today" tile, so they were removed. `attentionItems` now
takes only what it still uses; the unused parameters went with the rows.

> **The buttons started in the card header and had to move.** `CardHeader` gives its action
> `shrink-0` and its title `truncate`, so a wide action wins: "Students today" rendered as
> "Students to...". Under the chart there is nothing to compete with.

Quick links also stopped stretching (`items-start` on the row). It had been growing to match
the taller column beside it, which is the opposite of compact -- 338px of card for 234px of
tiles.

#### What the banner cost, and where it came from

112px of banner pushed the five-item attention case to **808px** against a 768 fold. Rather
than shrink the banner the owner had just specified, the list below gave the height back:
the attention detail moved onto the same line as its label from `sm` (two lines on a phone,
one on a laptop), the icon tile went from 28px to 24px, and four gaps dropped a step. That
put the worst case at **753px**, measured the same way as before -- a real row, times five. Each entry carries the permission guarding its screen, so no tile leads to
a 403 -- a convenience, not a control; the server still refuses the route on its own.

#### Needs your attention is derived, never invented

Every row comes from a figure already fetched for this page: unpaid invoices and the amount
outstanding, classes with no register today, staff not marked, and the setup steps still
pending. An item appears only when its count is real **and** its data was actually fetched
for this reader, so a teacher never sees a money row. With nothing wrong it says so in one
line rather than padding itself to five.

> The dues row leads with the **amount**, not the invoice count. A principal acts on money
> owed, and the finance panel below already states the count -- the first draft had "4 unpaid
> invoices" twice on one screen.

#### Fitting 768px was measured, not estimated

The browser reported the bottom of each panel. First attempt: the Quick links card ended at
**951px**, well past the fold, because each ring card was ~410px -- a 128px ring above a
six-row legend.

Three changes, each measured: the legend moved beside the ring (a container query at 288px,
not a viewport one); the ring shrank to 80px; and the staff ring stopped spending five rows
saying "0 \u00b7 0%" when only one status had anyone in it (`hideZeroParts`; the arc is
unaffected, since a zero draws nothing either way).

**The five-row case was projected, not assumed.** The test school raises only three attention
items, so the run measures a real row and adds the two missing: 46px each, giving a worst
case of **754px** against a 768px viewport. Without that projection the layout would have
looked fine in the screenshot and broken on the first school with five problems.

#### Two things the busier top bar broke

Adding the trial badge and "+ New" pushed the header past its width: "Session 2026-2027"
wrapped onto two lines, and the breadcrumb clipped to "Dashb...". The session label is now
`whitespace-nowrap`, and the breadcrumb stopped truncating while the search box gave up
24px -- a search field is readable at 256px, a half-written word is not.

### Principal and office clerk (2026-10-17)

Two system roles (`V31__principal_and_clerk.sql`), defined mostly by what they may **not**
do, plus the dashboards and menus that follow from that.

| Role | Holds | Never holds |
|---|---|---|
| `PRINCIPAL` | Reads: students, staff, academics, attendance, results, timetable, invoices, payroll, notices, staff attendance. Both reports. `loan:approve`, `marks:correct`, `dashboard:principal` | Any create/update/delete, any fee operation, `attendance:mark`, `marks:enter`, `marks:publish`, every settings/user/role permission, `dashboard:admin` |
| `OFFICE_CLERK` | `student:read/create/update`, `academics:read`, `notice:read/manage`, `dashboard:clerk` | All finance, all payroll, `staff:read`, `student:delete`, `portal:manage`, every settings/user/role permission |

`dashboard:admin` is withheld from the principal on purpose: it carries subscription, trial
and setup data, which is settings by another name. Their view is composed from the reads.

#### Two approvals, not four

The owner asked for leave, admissions, mark corrections and loans. Only **loans** is a real
approval workflow (`REQUESTED → APPROVED/REJECTED`, V22). There is no leave application —
"leave" is an attendance status and a payroll rule — and admission is immediate rather than
requested. Both were dropped from the role (owner decision) and scheduled as their own
workflows; when they exist they bring their own permissions and this role is revisited.

`marks:correct` is granted but is **not** an approval: V27 makes it a direct, append-only
audited change. Correcting a result a family has already seen is a head's decision, which is
why it is the single exception to "no data entry".

#### Three ways a role can exist and still be unusable

Writing the migration was the easy half. Each of these would have shipped a role nobody
could hold, and the first two passed every test that existed at the time:

1. **`RoleAllowList.STAFF` did not list them.** That enum decides which roles the staff
   hiring path may grant. The roles existed in the database and no provisioning path could
   assign them.
2. **`CreateLoginRequest` carried a second copy of the list** as a `@Pattern` regex with its
   own hardcoded message. Validation runs before the service, so the stale copy refused
   `PRINCIPAL` while the enum permitted it. The regex and message now live on `RoleAllowList`
   as constants, and a test walks the enum asserting the pattern accepts every role in it and
   still rejects `SUPER_ADMIN`, `PARENT` and `STUDENT`.
3. **There is no `/settings/users` controller.** User management was never built, so the only
   way to give someone one of these roles today is to hire them through `/staff` with a
   `login.roleCode`. **No screen changes an existing person's role.** This is a real
   limitation, not a decision.

#### RoleBoundaryTest

26 tests. The boundaries are asserted twice -- in the grant table and over HTTP against the
real filter chain -- because a refusal that exists only because nobody got round to granting
something is one careless migration from disappearing.

> **The test that matters over time** is
> `everyPermissionIsDecidedForEverySystemRole`. SCHOOL_ADMIN's grant in V3 is a wildcard
> (`p.code <> 'platform:manage'`) so it absorbs new permissions on its own; every other role
> is an explicit list that a new permission silently misses. The test fails when a permission
> exists that its matrix does not mention, naming it. Verified by removing `school:read` from
> the withheld list: `Expecting empty but was: ["school:read"]`.

#### What the two dashboards actually render

Measured in the browser, not asserted from the code:

| | Principal | Clerk |
|---|---|---|
| Banner facts | `5 students · 3 staff · 1 class still to mark` | `5 students` |
| Stat cards | Students, Parents, Staff, Present today, Collected | Students, Parents |
| Quick links | Reports, Approve loans, Results | Admit student, Post a notice |
| Attention | `1 staff loan awaiting approval` | `Nothing is waiting on you.` |
| Ring buttons | **Open registers**, **Open staff register** | none (no `attendance:read`) |
| Menu groups | People, Academics, Timetable, Finance, Reports, Communication | People, Academics, Communication |

Neither menu shows Administration. The ring buttons read **Open…** rather than **Take
attendance** / **Mark staff attendance** because those are gated on the marking permissions,
which a principal does not hold -- a button that would refuse them is worse than a link that
works. *Academic sessions* moved from `academics:read` to `academics:manage` (owner decision)
so a principal's monitoring permission stops putting a settings page in their menu.

Quick links is capped at six in declared order, with **Approve loans** and **Results**
appended to the list: without them a principal's panel would have held a single Reports tile,
and with the cap an administrator still sees the original six.

#### Super-admin panel — specified, not built (owner: not now)

- **No controller exists.** `platform:manage` is seeded and `SUPER_ADMIN` holds it alone, but
  `/platform/**` is specified in `API_DESIGN.md` 5.13 and unimplemented -- which is why
  `RoleBoundaryTest` accepts 403 **or** 404 on those paths.
- **Cross-tenant reads without weakening RLS.** The hard part: every query is filtered by
  `@TenantId` and a PostgreSQL policy, and a platform operator must read across schools. This
  needs an explicit, audited bypass, never a loosened policy.
- **Time-boxed support access** (`POST /platform/support-access`, `PRODUCT_REQUIREMENTS.md`
  3.3) recording who entered which tenant, when, and why.
- **Subscription and plan enforcement** beyond today's trial badge.
- **A tenant-less shell.** A platform operator has no `school_id`, so `TenantContext` is
  unset and the current shell assumes a school.
- **Tests** that a super-admin manages tenants and still cannot read a school's student
  records -- the promise `V3__iam.sql` already makes in a comment.

#### Scheduled, not done

- A **leave workflow** (request, approve, reflect in attendance and payroll).
- **Admission requests and enquiries**, with an approval step.
- **User management** (`/settings/users`, `/settings/roles`) so a role can be changed without
  re-hiring.

### Public landing page and the four portal doors (2026-10-19)

The first page a school sees. Business landing above, a sign-in chooser below, and a
book-a-demo form that writes to the one table in this database that belongs to nobody.

| Part | What it is |
|---|---|
| Top bar | Logo, "Book a demo", "Sign in" (an anchor to the cards) |
| Hero | Blue-to-teal gradient, "Run your whole school from one place", two buttons, and a dashboard drawn in CSS and SVG |
| Portals | Four cards -- Principal (violet), Staff (blue), Parent (emerald), Student (orange) -- two per row on a phone, four across from `lg` |
| Features | Attendance, Fees & receipts, Results, Parent alerts |
| Footer | Contact, Privacy and Terms as plain text until there is a page behind each |

#### The preview is drawn, not photographed

`DashboardPreview` is divs and SVG paths: no screenshot to go stale when the real dashboard
changes, and no image request on a page whose whole job is to open quickly on a school's
connection. The landing page is a lazy chunk -- **13.8 kB, 4.2 kB gzipped** -- so nobody
signing in to work downloads the marketing page to get there.

#### Choosing a card changes wording and colour, nothing else

`features/landing/portals.ts` is one table read by the cards *and* by the two sign-in pages,
so a card and the page it opens cannot disagree about their heading. The card passes
`?as=principal|staff|parent|student`; the page reads it for a heading, a sub-heading, an icon
colour and a Back link.

> **This is the part that could quietly become a security hole.** If a card changed what was
> sent, or what came back, then picking one would be a way of asking the server which kind of
> account an address is -- undoing the identical-error rule the two doors were built on.
> `SignInDoors.test.tsx` asserts all four cards call `signIn` with exactly the same two
> arguments, and that a parent key on the staff door, a staff key on the family door, and a
> key that is not one are each ignored in favour of the page's own words.

Picking the wrong card still signs you in; `ProtectedRoute` then sends you where you belong.

#### "/" is public now

`/` was the authenticated dashboard. Rather than move it and churn every `navigate('/')`,
`ProtectedRoute` renders the landing page when an anonymous visitor asks for exactly `/`.
Every other path under the shell stays guarded, and a signed-in person still lands on their
dashboard. A deliberate trade: one special case in the guard against renaming the app's home.

#### demo_requests (V32), the table that belongs to nobody

Every other table carries `school_id` and an RLS policy. This one is filled in by somebody
with no school -- that is the point of the form -- so there is no tenant to scope it to.

> **The exemption is by construction, not by a list.** `TenantIsolationTest` looks for tables
> that carry `school_id` and lack a policy. This table has none, so it is out of scope
> automatically, and adding that column later would put it straight back under the guard. An
> exemption that cannot rot.

`consent_at` is `NOT NULL`: a row cannot exist without the moment its subject agreed to be
contacted, where a boolean can be true with nobody able to say when. Nothing personal travels
in a URL -- the form POSTs a body and the reply is a fixed thank-you repeating none of it --
and there is no index on email or phone, because nothing looks a person up by them and an
index is an invitation to start.

`POST /api/v1/public/demo-requests`: public, validated, 5 per minute per address. Eight tests,
including that a refused form leaves no row behind.

#### A rate limit that had been answering 500 since Phase 2C-b

The new endpoint's rate-limit test failed with **500, not 429**, and the cause was not new:
`PublicPaymentController` threw Spring's `ResponseStatusException(TOO_MANY_REQUESTS)`, and
`GlobalExceptionHandler` has no case for that type. It fell to the catch-all, so every
rate-limited caller on the pay endpoints was told the server had broken and handed a
correlation id for a fault that had not happened.

Nothing caught it because `ErrorCode.RATE_LIMIT_EXCEEDED` had been declared in Phase 3 and
never used, and **no test anywhere asserted 429**. `TooManyRequestsException` now uses that
code, both controllers throw it, and the new test asserts the status.

#### One of my own, found in a screenshot

The hero's "Book a free demo" button rendered as a blank white box: it was `Button`'s
`primary` variant with `bg-white text-brand-700` bolted on, and this project's `cn()` joins
classes without resolving conflicts, so `primary`'s own `text-white` survived. White on white.
It is the `secondary` variant now, which is white with dark text by design. Unit tests passed
throughout -- they assert the label exists, not that anybody can see it.

**Verified:** backend `DemoRequestTest` 8/8; frontend `LandingPage.test.tsx` 10 and
`SignInDoors.test.tsx` 17; browser `e2e/landing.spec.ts` 5 -- each card reaches its door with
the right heading and a working Back link, a wrong card still signs in with a refusal that
names nothing, booking a demo returns 201 with none of the sender's words echoed, the demo
school says it is not ready, and at 390px the four cards sit on two rows with no horizontal
overflow.

### Drawn artwork on the landing page and the sign-in pages (2026-10-19)

The landing page's hero and its closing box moved from deep navy to light paper with drawings:
the brand blue in two corners, the subjects of a school as grey bubbles joined by lines,
a stack of books, an open book with a pencil, and a desk lamp. The sign-in frame's side panel
wears the same, from `lg` up. All of it is original SVG in
`components/layout/SchoolScene.tsx`: nothing to license, no image to download.

| Page | Artwork |
|---|---|
| Landing page, staff sign-in, family sign-in, register, forgot password, reset password | Yes |
| Change password, including "Choose your own password" after a temporary one | No (owner, 2026-10-19) |
| Everything inside the app and the portal | No |

#### The artwork is opt-in

`AuthLayout` takes `illustrated`, off by default, and the five public pages turn it on.
A page added later stays plain unless someone decides otherwise, which is the design rule:
pictures on the doors in, a plain background where people work. Without `illustrated` the
panel is exactly as it was. On a phone the panel is hidden, so the form stands alone.

Every piece carries `data-illustration` and `aria-hidden`. `e2e/illustration.spec.ts` counts
the visible pieces: more than none on the six public pages; none on the dashboard (the same
address `/` once signed in), students, staff, change password, a parent's forced password
change, and the portal home; none on the staff sign-in at 390px.

#### Contrast, measured on the rendered page

Each line of text in an area holding artwork was measured against the darkest and lightest
pixels really painted behind it (text hidden, page photographed), at 1366px and 390px. Four
problems were found and fixed:

- The scrolling strip's fade also faded its white background, so the words at its ends sat on
  the blue corner (2.4:1). The white now sits outside the fade.
- "Book a free demo" ended its gradient on `brand-500`: white on it is 4.29:1. Now `brand-600`.
- On a phone the blue corner reached behind the paragraph (4.04:1). The paper oval widens below
  `md` (`max-md:w-[320%]`), keeping the blue in the corners.
- "· Portal" in `ink-500` on paper was 4.18:1. Now `ink-600`.

After the fixes, all text meets AA; the closest is the large gradient "from one place" at
3.22:1 against the 3:1 large-text minimum.

**Verified:** frontend 353/353 (new `AuthLayout.test.tsx` 2, plus one each in
`SignInDoors.test.tsx` and `ChangePasswordPage.test.tsx`); backend 977/977 (first written
here as 493, a miscount from adding up report files); browser `illustration.spec.ts` 2/2 and `landing.spec.ts` 5/5. In the full browser run, 18 of 22
pass. Four fail on the last commit too, without this change: `dashboard.spec.ts` (looks for
"0 with a portal login", wording the compact dashboard removed), `round-pictures.spec.ts`
(the school logo now appears twice), `students-list.spec.ts` (the page scrolls 85px sideways
at 1024px), and `bulk-admission.spec.ts` (waits for a download that never starts). Fixed in
the next step.

### The four failing browser journeys (2026-10-20)

| Journey | Cause | Fix |
|---|---|---|
| `students-list` | Not the table: the top bar. Its right-hand group was 85px too wide at 1024 and 9px at 1280, on every office page. The breadcrumb's comment said "shown from xl", the class said `lg`; and search was fixed at 256px from `lg` | Breadcrumb from `xl`, as its comment intended; search 192px until `2xl`. Measured 0px sideways scroll at ten widths, 768 to 1920, on the dashboard, students and staff |
| `bulk-admission` | Not the code. The dev backend had been running while `mvn test` recompiled `target/classes` underneath it; it then answered 500 for the sample on every request. A freshly started backend serves the file | No code change. A new test, `sampleOverHttp`, fetches the sample through the real HTTP path (filters, security, message conversion): the one existing test called the controller directly |
| `dashboard` | Written for the dashboard before it was compacted: "with a portal login" is now "with a login", "0 / 2" is "0/2", "50% · every register taken" is now split between the Present today tile and the banner, and "2 unpaid invoices" also appears in Needs your attention | Wording and places updated; nothing the test checks was removed from the page |
| `round-pictures` | The school logo is in the dashboard banner as well as the rail | Looks for the rail's logo inside the sidebar |

> **Lesson:** never run `mvn test` while a dev backend runs from the same `backend/` folder.
> Stop it first, or expect 500s from whatever class it loads next.

**Verified:** backend 978/978 (977 plus `sampleOverHttp`); frontend 353/353; browser 21 of
22. The one left, `india-step1`, is a race in the test, not the app: it asserts "Ravi Rao" is
on the student page while the portal-access panel, which also names him, may or may not
have loaded. It passed alone and failed under load. Fixed the same day, test only: the check
looks inside the Guardians card. Under the load that had failed it 3 times in 3 it passed 3 in
3, and the full browser suite passed 22/22.

### STEP 2B-c — Admission enquiries — **COMPLETE** (2026-10-20)

A family asking about a place, followed by the office from the first call to admission.

| Piece | What was built |
|---|---|
| Table (V33) | `admission_enquiries`: child (name; date of birth, gender and class wanted optional), one parent (name, relationship, phone, email), source, notes, status, visit day and time, closing reason, the student it became. Numbered `ENQ-2026-000001` by the school's own sequence. RLS like every tenant table |
| Status | New → Contacted → Visit booked → Admitted, or Closed from any open status; a closed one is reopened as New. A booked visit has a day (not one that has passed) and an optional time; Closed needs a reason |
| Admit | The enquiry's **Admit** opens the normal admission form at `/students/new?enquiry=<id>`, filled in: the child, the class and the parent as Guardian 1. The office adds the section and the admission date. Saving is `POST /students?enquiryId=`, which admits through the unchanged `StudentService.admit` and marks the enquiry admitted in the same transaction |
| Screens | **Enquiries** under People: status chips with counts, search (child, parent, phone however typed, enquiry number), class filter; a dialog per enquiry with its next steps; **New enquiry** in "+ New". Plain background, as everywhere inside the app |
| Permissions | `enquiry:read`, `enquiry:manage` (owner, 2026-10-20): school admin and office clerk both; principal read only; teacher and accountant neither. Admitting from an enquiry also needs `student:create` |

#### "Admitted" cannot be claimed, only done

Admitted is never chosen by hand: the status endpoint refuses it, and the database ties it to
a student (`(status = 'ADMITTED') = (student_id IS NOT NULL)`). An admission that fails -- a full
or unknown section, say -- rolls back the enquiry's change with it, so there is never an
"admitted" enquiry without a child behind it, or a child admitted twice from one enquiry: the
enquiry row is locked for the admit (`findByUuidForUpdate`), and `student_id` is unique.

#### The admission itself did not change

The enquiry id rides on the existing endpoint as a query parameter rather than a new field
on `StudentRequest`, so the admission's body, its validation and every caller -- the form, bulk
admission, the tests -- stayed exactly as they were. `@PreAuthorize` adds `enquiry:manage` only
when `enquiryId` is present.

The form fills in only once both the enquiry and the class list have arrived: a select
cannot show a class whose option is not there yet. The parent's phone triggers the usual
"already on file" check, so a sibling is still linked to the parent on record.

**Verified:** backend 989/989 (new `EnquiryTest` 11: numbering, filters and counts, every
status move allowed and refused, admit links the student, a failed admission leaves nothing,
a second admit refused, the three CHECK constraints, a teacher 403 / principal read-only /
clerk admits over HTTP, another school 404, a bad phone 400; `RoleBoundaryTest` updated for the
two permissions); frontend 359/359 (new `Enquiries.test.tsx` 6); browser 23/23 (new
`enquiries.spec.ts`: recorded from "+ New", contacted, visit booked, admitted from the
pre-filled form adding only section and date, enquiry and student linked both ways, no artwork).

### STEP 2B-d — The printable admission form — **COMPLETE** (2026-10-20)

**Print admission form** on a student's page opens `/print/admission-form/:id` in a new tab: one
A4 page in the receipts' print style. It shows:

- the school's header and logo, and the admission number
- the child's details, with their photo or a box to paste one in
- the class, section and roll number this session
- the address
- every parent or guardian, with who is the primary and emergency contact and who may collect
- a declaration, and signature lines for the parent, the principal and the date

Dates print dd/mm/yyyy, as on the receipts. A missing detail prints as a dash, so a blank on
paper is never a gap in the record.

`GET /students/{id}/admission-form` (`student:read`) returns all of it in one response, built from
the same `StudentService.get` the student page uses, so the form and the screen cannot disagree
and another school's student is a 404 here as there. The header comes from
`FeePrintService.letterhead`, like every other printout, so a clerk can print without access to
the school's settings. A student not yet placed prints "Not yet placed" rather than failing.

**Verified:** backend 992/992 (new `AdmissionFormTest` 3: a placed student with roll and both
parents, one not yet placed, and over HTTP the clerk 200 / another school 404 / nobody 401);
frontend 361/361 (new `AdmissionFormPrintPage.test.tsx` 2); browser 24/24 (new
`admission-form.spec.ts`: from the student's page to a new tab, logo and photo loaded, both
parents, no menu or artwork, and the toolbar hidden on paper).

### Changing a staff member's sign-in role (2026-10-20)

A school admin opens a staff member's **Edit profile** and uses the **Sign-in role** card. The
dropdown offers the roles in `RoleAllowList.STAFF`, served by `GET /staff/grantable-roles`, so the
screen cannot offer a role the server would refuse. The hire form now uses the same list. Before
this, it was missing Principal and Office clerk; that was fixed in its own commit.

`PUT /staff/{id}/login-role` (`user:manage`, school admin only):

| Rule | How |
|---|---|
| Admin only | `user:manage`; every other role gets a 403. A role outside the allow-list (SUPER_ADMIN, PARENT) is a 400 |
| Not yourself | Refused, and the card says so instead of showing a dropdown |
| Last school admin | Refused when the person is the only school admin who can sign in (ACTIVE or LOCKED). The school admins' rows are locked (`FOR UPDATE`) first, so two admins demoting each other at the same moment cannot both succeed. Through the screens this cannot happen: the person changing a role is always a school admin, so there is always another. `StaffLoginRoleTest` covers it, including the race (without the lock it failed 3 out of 3 runs) |
| Portal role kept | A staff member who is also a parent keeps PARENT; only the staff role changes |
| Signed out | All their sessions are revoked. Permissions are read from the database on every request, so the new role applies at once; their sign-in token stops working within 15 minutes |
| Audit | One `ROLE_CHANGED` row in `audit_log` with who, when, IP, browser, and the roles before and after |

`audit_log` (V34) is new: per school (RLS), and append-only. The application's database role has
no UPDATE or DELETE on it, as with `mark_corrections`. For now only role changes write to it, and
there is no screen to view it yet.

**Verified:** backend 1001/1001 (new `StaffLoginRoleTest` 9); frontend 366/366 (new
`LoginRoleCard.test.tsx` 4, `StaffFormPage.test.tsx` 1); browser 25/25 (new
`staff-role.spec.ts`: a teacher becomes an office clerk, and on signing in again her menu has
Enquiries and no Enter marks; a second admin finds no dropdown on his own profile).

### Review pass 2 (2026-10-23): before the pilot

Scope (owner request): the public pay page and the payment webhook, stored gateway keys and
secrets, role limits including Principal and Office clerk, tenant isolation, sign-in, file
uploads, the demo request form, the parent and student portals, and personal data in logs.
Method: the code was read, then each area was tried against the dev backend with two throwaway
schools (their own students, guardians, fees, receipts, staff, enquiries, photos, parent, student,
teacher, clerk and principal sign-ins, and online payments on the simulated gateway). Rule for
this pass: nothing is called safe unless it was tried. Critical and High are fixed in this pass;
Medium and below wait for the owner's choice. Branch `fix/security-pass2`.

| # | Severity | Finding | How it was shown | Fix proposed |
|---|---|---|---|---|
| 1 | **High** -- fixed | The payment gateway defaulted to `simulated` on every server. The production profile did not change it, so a server started without `PAYMENTS_GATEWAY` ran the simulated gateway. Its "Approve in UPI app" button records a real receipt with no money moved: anyone holding a pay link could mark a fee paid for nothing | Code (`GatewayConfig`, `application.yml`, `application-prod.yml`); `GatewayConfigTest` failed before the fix | Done: simulated starts only under the `local` or `test` profile. Any other start refuses to boot and says to set `PAYMENTS_GATEWAY=razorpay` |
| 2 | **Medium** -- fixed | No limit per address on sign-in. 40 wrong sign-ins in a row from one address were all answered. The 5-attempt lockout is per account, so one common password tried across many emails (password spraying) is unlimited. Each attempt costs about 0.75 s of server CPU (BCrypt), so a flood from one machine can slow the server for everyone | Live: 40 × 401, no 429 | A per-address limit on `/auth/login`, `/auth/refresh`, `/auth/forgot-password`, `/auth/reset-password` and `/auth/register-school` (for example 10 a minute for sign-in), using the existing `PublicRateLimiter` |
| 3 | **Medium** -- fixed | The webhook's limit (300 a minute) counts every call for the school, before the signature is checked. 300 unsigned junk calls in a minute made Razorpay's genuine, signed webhook get 429. The school's id is in the webhook address, and `/auth/me` gives it to every signed-in user, parents and students included. Money is not lost: the reconcile job asks Razorpay every 10 minutes about links over 30 minutes old. But receipts are delayed 30-40 minutes while it lasts, and a parent who sees "not paid" may pay twice (which becomes Refund due) | Live: 300 junk calls, then a correctly signed webhook → 429 | Count only refused calls (bad or missing signature), per address; a correctly signed webhook is never limited |
| 4 | **Medium** -- fixed | The lockout gives itself away and can be used against someone. After 5 wrong passwords the answer changes from 401 "Invalid email or password" to 423 "Too many failed attempts. Try again after `<time>`", in about 20 ms instead of about 800 ms. An unknown email never locks, so this tells an attacker which emails are real accounts. And anyone who knows an email can lock that person out, the school admin included. From the code: the failure count is not reset when the lock expires, so after the first lock a single wrong attempt every 15 minutes keeps the account locked | Live: messages and timings; the re-lock is from the code (`User.recordFailedLogin`), not waited out | Answer a locked account with the same 401, message and BCrypt time as a wrong password. Reset the count when a lock expires. Item 2's per-address limit makes the lock-out much harder to use against someone |
| 5 | Low -- before launch | Forgot password gives the same 202 and message for every email, but takes about 106 ms for a known one and about 12 ms for an unknown one, so timing shows which emails have accounts | Live | Do the token work (or an equal delay) off the request thread, so every request answers in the same time |
| 6 | Low -- before launch | Anyone can register unlimited schools: 5 in a few seconds, with no limit or captcha | Live | Covered by item 2's per-address limit; a daily cap per address |
| 7 | Low (privacy) -- fixed | Every new sign-in's email is written to the log ("Created login x@y with role PARENT"), at INFO level, which production keeps. Over time the log becomes a list of parents' and staff members' emails | Live: dev log after the probes | Log the user id instead (`AccountProvisioner`) |
| 8 | Low -- fixed | A wrong HTTP method (for example PATCH on `/students/{id}`) and an upload with no file come back as 500 "unexpected error". Each writes a full error trace to the log at ERROR level. Nothing leaks to the caller, but it is noise, and a flood of them fills the log | Live | Answer 405, 415 and 400 for these in `GlobalExceptionHandler` |
| 9 | Low -- Phase 16 | The refresh token (valid 7 days) is kept in `localStorage`, and the app sends no Content-Security-Policy. No XSS was found (React escapes text; there is no raw HTML anywhere in the frontend), but if one ever appears, the token can be stolen | Code | Already planned for Phase 16: `httpOnly` cookie and a CSP |
| 10 | Low -- before launch | Demo request form: 5 a minute per address, which still allows about 7,000 a day from one address and any number from many. There is no spam trap and no duplicate check. Text such as `<img onerror=...>` is stored as typed. No screen shows demo requests yet, and React would display it as text | Live: 6th in a minute → 429; a forged `X-Forwarded-For` did not get around it | A hidden spam-trap field and a daily cap per address. Display as plain text when the operator screen is built |
| 11 | Info | Spring creates an unused default login (`user`) and prints its password in the startup log | Live: Basic and form sign-in with it → 401 everywhere | Exclude `UserDetailsServiceAutoConfiguration` |
| 12 | Info | The text sent to Razorpay with each payment link has the child's full name, which Razorpay's hosted page shows to whoever holds the link. Our own pay page shows only "Asha R." | Code (`PayLinkService.start`) | Send the short name |
| 13 | Info | A pay link never expires (the same token for the invoice's whole life), so an old reminder SMS still opens it. It shows only the school, short name, period, invoice number and amount | Code | Accept, or refuse links for paid or void invoices after some months |
| 14 | Info | One key both encrypts the gateway secrets and makes the pay-link tokens, and there is no way to change it without losing every stored secret and link | Code (`SecretBox`) | Derive two keys from it; write a key-rotation step before go-live |
| 15 | Info | The webhook answers 404 for an unknown school id and 400 for a known one, which confirms an id exists. The ids are random UUIDs, so the risk is small | Live | Answer 400 for both |
| 16 | Info -- fixed | `run-app.bat` and `docs/UI_REDESIGN_PROMPT.md` are not in `.gitignore` (`.env` is). Only care at commit time keeps them out | `git check-ignore` | Add both to `.gitignore` |

Tried and held (all live on the dev backend unless marked):

- **Tenant isolation.** School A's admin tried 38 requests on school B's records. All 38 were refused with 404 and nothing changed; school A's own records answered normally, so the refusals are not just broken requests. The 22 reads covered students, photos, the admission form, invoices, vouchers, concessions, payments, receipts, staff, staff photos, enquiries, enrollments, rosters, the attendance summary, portal accounts, curriculum, teacher assignments and timetables. The 16 writes covered:
  - changing a staff member's role and resetting their password;
  - a student's status, deleting a student, adding a guardian and their alerts;
  - voiding an invoice, waiving a fine and reversing a payment;
  - creating a parent sign-in for school B's guardian, and switching portal access;
  - an enquiry, deleting a section;
  - school A records that point at school B ids (a payment against B's invoice, a student in B's section, an enquiry for B's class).
- **Row-level security.** All 55 tables with `school_id`, except the documented exemptions (`users`, `roles`, `pay_link_index`), have it switched on and forced, with the `app.current_school` policy (catalog query on the dev database). The existing test checked only that a policy exists; `everyTenantTablePolicyIsInForce` now checks all three. Every query on `users` filters by school or uses an id taken from a row already limited to the school (code).
- **Parent and student portals.**
  - A parent asking for another family's child, in their own school or another, got 404 on every page: the child, photo, attendance, results, fees, payments, timetable and pay.
  - Their own child with someone else's invoice: 404.
  - All 11 staff pages they tried: 403.
  - Switching off a parent's access applies at once, even to a sign-in already open.
  - A student account reaches only `/portal/me`; the parent and staff pages give 403.
- **Roles.** Teacher and Office clerk get 403 on fees, receipts, payments, gateway settings, school settings, staff, loans, financial reports, grantable roles, changing roles and resetting passwords. The Principal reads fees, receipts, staff and loans (the read-only grant decided in V31) and is refused settings, gateway settings, role changes and password resets. `RoleBoundaryTest` asserts the same over HTTP. Every one of the 271 endpoints has a permission check, apart from the public and sign-in ones, and reports, which check per report in the service (code).
- **Payment webhook.**
  - No signature, a forged one, or one signed with another school's secret: 400, nothing recorded.
  - A correctly signed payment for a link the school never made: held as Refund due, never a receipt.
  - The same payment sent again: a duplicate, not a second receipt.
  - Amount and currency are checked against the link and the balance (code, and existing tests).
- **Pay page.** It shows the school, "Asha R.", the period, the invoice number and the amount due, and nothing else. Guessing tokens: 404, then 429 after 60 a minute. Tokens are 128-bit HMACs, and only their SHA-256 is stored (database checked).
- **Secrets.**
  - The gateway settings screen gets only "set, ending 1234". No key or webhook secret was in the response.
  - In the database, all 21 stored secrets are encrypted (AES-256-GCM), none in plain text.
  - Refresh and reset tokens are stored only as SHA-256 hashes (all 5,787 and all 10 rows).
  - Git history (all branches) has only placeholder values in `.env.example`, and `.env` was never committed.
- **Sign-in.**
  - "Invalid email or password" is the same for an unknown email and a wrong password, and takes about the same time (about 760 ms against 800 ms).
  - Forged tokens are refused (401): algorithm "none", changed roles, a changed school, a parent's token claiming School admin, and a token signed with a guessed key.
  - Reset links: 256 random bits, stored hashed, valid 30 minutes, single use, newest only. Using one signs out every session (code). 30 made-up tokens: 400 each.
- **Uploads.**
  - SVG, HTML named `.png`, an empty file, a 3.5 MB file, a 20000×20000 PNG bomb, and a non-image named as a photo: all refused with clear messages, for student photos, staff photos and the logo.
  - Photos come back re-encoded as JPEG, with `nosniff` and private caching (pass 1's fix holds).
  - Bulk admission refused a zip bomb (200 MB unpacked), a picture named `.xlsx`, a 4 MB file, and an HTML file.
- **Logs.**
  - No phone number, password, token or reset link appeared in the dev log after all the probes.
  - The demo form logs only its id.
  - Two hires racing with one email: one got 201, the others 409, and no database error carrying the email reached the log.

Not verified in this pass:

- The production profile itself was not started. The webhook's forwarded-address handling (`TRUSTED_PROXIES`), Swagger being off, HSTS over real HTTPS, and health details being hidden were read from the configuration, not tried.
- The real Razorpay gateway: no live keys and no internet calls. Its signature format is checked by our tests against our own signing code, not against a real Razorpay webhook.
- Email delivery of reset links (no mail server); the timing in item 5 is without email.
- Load: no flood beyond a few hundred requests. Item 2's CPU cost per sign-in was measured, not taken to the point where the server slows.
- The re-lock in item 4 was read in the code, not waited out over 15 minutes.
- Every endpoint was not probed across schools: 38 of about 270 were, chosen for personal data and money. The rest rely on the same `findByUuid` under RLS, read but not each tried.
- That `everyTenantTablePolicyIsInForce` fails when a table is broken: it was not shown failing. It is the same query that, run live, found only the exemptions.
- Dependency and container vulnerability scanning (not set up yet; planned for Phase 16).
- The frontend's production hosting headers (CSP, HSTS, caching), which depend on where it is deployed.

#### Fixes (2026-10-23, branch `fix/security-pass2`)

The owner chose to fix 1-4, 7, 8 and 16 now, and 5, 6 and 10 before launch. 9 stays in Phase 16.

- **1. Gateway.** `GatewayConfig` starts the simulated gateway only under the `local` or `test`
  profile. Anywhere else the server stops at startup and asks for `PAYMENTS_GATEWAY=razorpay`.
  `GatewayConfigTest` failed before the fix.
- **2. Sign-in limits per address** (`SignInLimits`, on `PublicRateLimiter`, settings under
  `app.security.rate-limits`):
  - Sign-in and token refresh: 10 *failures* a minute. Successful sign-ins are never counted, so
    a school on one connection is never slowed.
  - Forgot password and reset password: 5 a minute each.
  - Registering a school: 3 a minute.
  - The address is the connection's own, never `X-Forwarded-For`. Behind a proxy, Tomcat takes it
    from that header only for `TRUSTED_PROXIES`.
  - The test profile raises the limits, since every MockMvc request comes from 127.0.0.1.
  - The local profile allows 60 registrations a minute: with 3, four browser journeys that each
    register a school were refused 429 (first browser run after the fix). Every other limit
    is the same locally as in production.
- **3. Webhook.** Every call is checked, and a correctly signed one is always acted on, even
  from an address that has been cut off. Refused calls (a missing or wrong signature, an unknown
  school) are counted per address, and after 30 in a minute that address gets 429 instead of
  400. A first version refused the address before checking. The live re-check after the fix
  caught a signed webhook refused that way, and behind a proxy without `TRUSTED_PROXIES`
  Razorpay shares the junk's address.
- **4. Lockout.** A locked account gets the same 401, the same message and the same BCrypt time
  as a wrong password. The message now reads "Invalid email or password. After several wrong
  attempts, signing in is paused for 15 minutes", for everyone alike, so someone locked out with
  the right password is not misled. A lock that has run out starts the count again. Left open:
  someone who knows an email can still keep that account locked with 5 wrong attempts every 15
  minutes. That fits inside the per-address limit. A real fix (a lock per address and account,
  or a challenge after a few failures) is a design change, kept for Phase 16.
- **7. Logs.** `AccountProvisioner` logs the new account's id, not its email.
- **8. Errors.** `GlobalExceptionHandler` answers 405 (with `Allow`), 415 and 400 "Choose a file
  to upload" for a wrong method, a wrong content type and a missing file. Before, these were
  500s with a stack trace at ERROR.
- **16.** `run-app.bat` and `docs/UI_REDESIGN_PROMPT.md` are in `.gitignore`.

Tests:

- `ReviewPass2Test` (8), over HTTP with small limits of its own:
  - three failures from one address, then 429 there, even with the right password, but not
    from another address;
  - six successful sign-ins in a minute, all 200;
  - refresh, forgot, reset and register limits;
  - `X-Forwarded-For` does not get round the limit;
  - 30 junk webhooks, then 429 for that address, while 35 signed ones from another address
    all succeed;
  - the log names a new account by id, not email;
  - 405, 415 and 400 instead of 500, and no "Unhandled exception" in the log.
- `AuthServiceIntegrationTest`: a locked account gets a wrong password's message; it is not
  faster to refuse; an expired lock starts the count again.
- `PasswordResetTest`: a locked account is 401, not 423.

Fixes 2, 3, 4, 7 and 8 were shown before the fix by the live probes above, not by running
the new tests on the old code. Only finding 1's test was run against the old code.

**Verified after the fixes:** backend 1014/1014; frontend 366/366; browser 25/25. Live on the dev
backend:
- a locked account and an unknown email both get 401, the same message, in about 0.8 s;
- after 10 wrong sign-ins from one address, 429 for the rest of the minute;
- 300 junk webhooks: 30 × 400, then 429, while a correctly signed one from the same address got 200;
- 415 for a wrong content type;
- no emails and no "Unhandled exception" in the dev log after a full browser run.

### The EasyFlowSchool homepage (2026-10-23)

The public homepage (`/`) was redesigned from scratch. The product is named **EasyFlowSchool**,
and its logo is a placeholder drawn in code (`features/landing/brand.tsx`, one file to swap).

**Research** (findings shared with the owner first):
- Leading SaaS homepages now show the real product near the top, instead of abstract artwork.
- A buyer whose main worry is risk, like a school holding children's data, is best met with warm,
  clear design.
- Sales-led products lead with "Book a demo".
- Device frames go only around captured screens, at real proportions.
- Indian school-software sites mostly list modules and lean on logos and badges.

We have no customers to show, so the proof is real screenshots, a security section that says only
what is true, and readable privacy and terms drafts.

**Page structure:**
1. A hero with the value, "Book a demo" and "Sign in", and a photograph behind a real dashboard.
2. The four sign-in doors.
3. Product: five desktop screenshots in browser frames and four phone-width ones in phone frames.
4. Features: every module built or planned, each marked *Available now*, *In testing* (UPI payment,
   SMS and WhatsApp) or *Coming next* (certificates, ID cards, combined result for parents, stock).
5. How it works.
6. Security: only what is built and tested. Nothing about backups until they exist.
7. Privacy summary.
8. About us: placeholder text at the owner's request, marked on the page as a placeholder.
9. FAQ.
10. Contact: placeholder details, marked as such.
11. A footer with the photo credit.

**Rules the page keeps:**
- No testimonials, customer logos, user counts, awards or AI claims (a unit test checks the text).
- Every screenshot is labelled "Sample data".
- Words live in `content.ts` and pictures in `media.ts`.

**Screenshots.** `scripts/sample-school/seed.mjs` builds *Greenfield Public School (Sample)* on a
dev backend:
- 72 students in eight sections, with guardians;
- 11 staff with sign-ins;
- four months of fees with most paid, and expenses;
- student and staff attendance, with today's register realistic;
- last month's salary paid;
- two published exams on the CBSE scale;
- a timetable, notices and enquiries;
- a parent of a child with a balance due.

`capture.mjs` signs in as each person and saves ten WebP screenshots (24-61 KB each) to
`public/home/screens/`. Re-run both to refresh them. The sign-ins file is git-ignored.

**Photograph.** Haseeb Modi's empty classroom in Chennai, from Unsplash (Unsplash License). It shows
no people, so no child can be identified. It is WebP at 1200 px (145 KB) and 640 px (55 KB) for
phones. Credits are in `public/home/CREDITS.md` and in the footer. A first candidate showed a
schoolgirl's face and was rejected, because the licence carries no model release.

**Privacy notice and terms** (`/privacy`, `/terms`):
- Drafts in plain English, each with a banner reading "Draft, to be reviewed by a lawyer".
- They cover children's data under the DPDP Act, 2023: under 18 is a child; verifiable parental
  consent; no tracking, profiling or advertising aimed at children; parents' rights; complaints to
  the Data Protection Board.
- The school is the Data Fiduciary and EasyFlowSchool its Data Processor.
- Undecided facts stay in [brackets] instead of being guessed: hosting and its country, providers,
  retention, backups, legal entity, grievance officer.
- The exemptions the DPDP Rules give educational institutions, and the dates they apply from, are
  flagged for the lawyer.
- Plain background, following the design rule.

The name also changed on the sign-in pages, the browser title and the app manifest. Inside the app
each school still sees its own name.

**Quality:**
- AA contrast, a skip link, keyboard use, one h1 with ordered h2s.
- Alt text and width and height on every image; lazy loading below the first screen.
- No horizontal scroll from 360 px; images under 1 MB in all.
- `@axe-core/playwright` 4.13.0 (dev only, pinned) scans `/`, `/privacy` and `/terms` for WCAG A and
  AA. It was shown to catch a missing alt, and waits for the lazily loaded page before scanning.

**Tests:**
- `LandingPage.test.tsx` (23).
- `LegalPages.test.tsx` (5).
- `landing.spec.ts` rewritten (8 journeys): doors, the wrong door, keyboard and book a demo, section
  links, pictures and size budget, privacy and terms, 360 px, accessibility.
- `illustration.spec.ts`: the drafts stay plain.

#### Second round: livelier, lighter, more colour (2026-10-23)

Owner's choices: drawn illustrations instead of photos; strong headline lines, but no quotes from
anyone; "Try demo school" says honestly that the demo school is being prepared; Lighthouse run once
through npx.

- **Opening (owner's copy):** "Less paperwork. More teaching." Under it: "Run your whole school from
  one simple place: admissions, attendance, fees, exams and parent messages, made for Indian
  schools. Set up with you." Three short true points follow: one system for the office, staff room
  and families; nothing to install; each school's data kept apart by the database.
- **Illustrations instead of the photo.** Three original SVGs drawn in code
  (`illustrations.tsx`), in the palette, with no text and no faces: the hero (a school building and
  a classroom, a teacher at her desk, cards floating up), a parent with a phone, and the office (a
  clerk, a printed receipt, a calendar). The source is about 10 KB for all three and they are
  inline, so nothing is downloaded. Each has alt text as its SVG `<title>`. All are listed in
  `media.ts`, the one swap file: give an entry a `src` and it becomes an image. The Unsplash photo
  and its credit were removed (`public/home/CREDITS.md` records why).
- **Screens.** Three key ones as small cards that lift and open full size: the dashboard, a parent's
  phone, and a printed fee receipt (newly captured). A tabbed showcase (Principal, Teacher, Parent)
  switches the picture and the words, with arrow keys or a swipe; the Teacher tab uses the phone
  attendance screen. The other seven screenshots were deleted.
- **Motion,** all CSS or a few lines in `motion.ts`, with no library:
  - sections fade in as they scroll in (only ones still below the screen, so nothing on the first
    screen hides);
  - the hero cards float; a badge pulses;
  - cards and doors lift on hover;
  - a ring and a counter run up to the Sample School's figures, labelled "Sample data";
  - the header gains a shadow when scrolled.

  Under reduced motion all of it stops and the figures show at once; nothing waits on an animation
  to be read.
- **Colour:** navy, blue and teal, with purple and orange for the Principal and Student doors.
  Gradient sections (the features and security bands dark, others pale) and soft blurred shapes.
  White text only on 700-or-darker shades, for AA contrast.
- **Buttons:**
  - "Book a free demo →" on the first screen and again at the end of every section;
  - "Try demo school";
  - on phones, a sticky "Book a demo" bar that appears only once the hero's buttons have scrolled
    away;
  - four large coloured portal doors;
  - every main button at least 44 px tall, with the site's visible focus ring.
- **Frames:** the browser frame reads "easyflowschool.in"; the hero cards sit clear of the drawing's
  subject.

**Speed.**
- Screenshots are WebP and each has a smaller copy that srcset hands to phones and cards (720 px,
  or 480 px for phone captures). Full-size and small copies, in KB:

  | Screenshot | Full size | Small copy |
  |---|---|---|
  | dashboard | 59 | 24 |
  | receipt | 47 | 31 |
  | parent phone | 36 | 26 |
  | teacher phone | 35 | 25 |

- On Lighthouse's phone, the page downloads about 90 KB of images in all. The drawings are inline,
  so there are no picture requests for them.
- No layout shift (CLS 0, also measured in the browser test).
- Lighthouse 12 (run through npx, not added to the project), mobile, simulated slow 4G, on the
  production build: Accessibility 100, Best practices 100, SEO 100 (after adding `robots.txt`),
  Performance 65-67 over two runs.

**Known: Performance.** What keeps Performance below 90 is the app's shared JavaScript (145 KB
compressed, about 100 KB of it unused by the homepage), which loads before the homepage can draw:
first paint 3.6 s on the simulated slow phone. The fix is a separate, lighter entry point for the
public pages, or prerendering them. That is a structural change for its own step, with the owner's
choice.

### Dark mode (2026-10-26)

**The button.** A round theme button (sun, moon or screen icon, 44 px) cycles Light → Dark → Match
device:
- It sits on the homepage, the sign-in pages, the app's top bar (on a phone, where that bar is full,
  in the menu drawer), the parent and student portal, and the privacy and terms pages.
- Its accessible name says the current choice and the next one. After a press, a short note shows
  (and is announced) which mode is on.
- The choice is kept on the device (`localStorage`, `efs-theme`). With none, or "Match device", the
  page follows the device and changes when it does.
- An inline script in `index.html` sets `data-theme` before the first paint, so a dark-mode visitor
  never sees a white flash. `src/lib/theme.ts` takes over once the app loads.

**How the colours work.** `scripts/theme/generate-dark-css.mjs` writes `src/styles/dark-theme.css`
from the light colours, so the two cannot drift apart:
- The neutral greys are re-declared dark, so dark text becomes light and light panels become dark.
- The pale 50 to 200 tints of every colour become dark tints.
- White surfaces become the dark surface, while "white text on a coloured button" stays white.
- Dark coloured text (`text-brand-700` and the like) becomes a light shade.

The overrides use zero-weight `:where()` selectors, so hover and focus styles still win, as in light
mode.

**What stays light.** Regions that are dark by design keep their light-mode values via
`[data-fixed-colors]`: the menu rail, the navy sign-in panel, the dashboard
banner, the portal header, the homepage's features, security and contact bands, the phone frames,
the two backdrops and the camera view. Every printed page stays light: the `/print` route is
fixed, and the dark styles apply only on screens. Two exceptions sit outside Tailwind's layers in
`index.css`: the homepage headline's gradient and the links inside the legal pages.

**The sign-in artwork.** The paper panel beside the staff, parent and student sign-in forms goes
dark too, so it no longer glares next to the dark form. Its drawings (`SchoolScene.tsx`) take their
colours from `--efs-scene-*` settings that fall back to the light colours; `index.css` sets them in
dark mode. The book bands and the lamp keep their colours. Light mode is unchanged: screenshots of
the three sign-in pages before and after are pixel-identical.

**Tests:**
- `ThemeToggle.test.tsx` (6): follows the device, the cycle and what is stored, the announcement,
  a stored choice beats the device, changes with the device, tap size.
- `dark-mode.spec.ts` (3):
  - a dark device gets dark before the app loads, the button cycles, and the choice survives a
    reload;
  - an axe WCAG A and AA scan in dark finds nothing on the homepage, sign-in, privacy, dashboard,
    students list and admission form;
  - the sign-in artwork is dark on the staff, parent and student sign-in pages, and the same
    off-white paper in light;
  - a printed page keeps white paper, and the phone header fits.

**Found on the way (light mode).**
- The parent and student "Sign in to the portal" buttons have white text on green (3.65:1) and
  on orange (2.88:1), below AA's 4.5:1, in light and dark. Fixed in "Text contrast" below.
- The sign-in pages' "New school?" and "No login yet?" lines used `text-ink-400`, about 2.6:1 on
  white, below AA. Now `text-ink-500`, about 4.8:1; a separate app-fix commit.
- The same grey is used for text in about 50 other places: the breadcrumb on every office page,
  percentages and dates on the dashboard, and others. An axe scan in light mode flags them (11 on
  the dashboard, 1 on each other office page). Fixed in "Text contrast" below.

### Text contrast (2026-10-27)

An axe WCAG A and AA scan of the three sign-in pages and 36 office pages, with the Sample School's
data, in light and in dark (`frontend/node_modules/.cache/review/axe-all.mjs`, not committed).

**Faint text, one shade darker.**
- `text-ink-400` became `text-ink-500` wherever it is text (28 places): the breadcrumb on every
  office page, the dashboard's percentages, "Tallest bar" and notice dates, the inbox and notice
  board dates, "Not recorded", "Not placed", "No marks", "Free", "· Updating", the search group
  headings, the cancelled salary amount, and the placeholder text in inputs.
- It stays `ink-400` where it is only an icon (close buttons, chevrons, search magnifiers, menu
  icons) and on the greyed-out marks box of an absent student; disabled controls are exempt.
- `text-ink-500` straight on the grey page background (not on a white card) was 4.47:1. Three
  places became `text-ink-600`: the note under Classes, the line at the top of Day-end cash, and
  the group headings on Reports. The shared "Back to …" link above form and detail pages
  (`BackLink` in `PageHeader.tsx`), also 4.47:1 there, became `text-ink-600` too.
- Blue note text (`text-info-600` on the pale blue box, 3.77:1) became `text-info-700`, as the
  shared `Alert` already uses: the "in-app only" note on Manage notices, the note on the staff
  form, and the half-day "H" on the attendance register.

**The parent and student sign-in buttons.** White text on `emerald-600` was 3.65:1 and on
`orange-500` 2.89:1. They are now `emerald-700` (5.36:1) and `orange-700` (5.22:1), the lightest
of each colour that reaches 4.5:1; hover and press are one and two steps darker again. The green
looks the same; the orange is a deeper, burnt orange. Only the sign-in buttons changed: the icon
tiles and the homepage keep their colours.

**The upload boxes.** The hidden file boxes behind "Upload logo" (School profile) and "Upload
photo" (a student's and a staff member's page) had no name, and were an extra, invisible Tab stop
before the button. They are now named ("Choose a logo file", "Choose a photo file") and out of the
Tab order (`tabIndex={-1}`); the button opens them. `upload-boxes.spec.ts` checks the name, that Tab
never stops on a file box, and that Enter on the button opens the file chooser, on all three pages.

**The details list on a student's and a staff member's page.** The Address field was wrapped in an
extra `<div>` inside the `<dl>`, which breaks the list for a screen reader (`definition-list`,
`dlitem`). The field now spans both columns itself. `upload-boxes.spec.ts` scans both pages in
full.

**Tests.** `contrast.spec.ts`: the dashboard and seven office pages pass the scan in light. It
fails on the code before this fix (the breadcrumb and the dashboard percentages). A second test
scans the parent and student sign-in pages in light and dark.

### Leave requests, Step A: staff leave — **COMPLETE** (2026-10-27)

A member of staff asks for leave; the principal decides, on the dashboard. Step B (students, from
the parent portal, decided by the class teacher) follows with its own "ok".

**Asking: "My leave"** (`/leave/mine`, `leave:request`, every staff role):
- Type (Sick, Casual, Personal, Other), From, To, a Half day tick for a single date, and a reason.
- The working days are counted as the dates are picked, skipping the school's weekly offs and
  holidays for the whole school or the person's own campus, the way salary counts them:
  "3 days of leave (8 Nov Sunday skipped)". A half day is 0.5.
- Refused, with the reason on the form before sending:
  - a type that is not from today on (only sick leave may be asked for afterwards, up to 7 days
    back);
  - more than 60 days at a time;
  - dates that are all off days;
  - an overlap with your own waiting or approved leave;
  - a login with no staff record (the office admin made at registration).
- The days taken this year, by type: the current academic session, or the calendar year.
- Withdraw a waiting request. Call off approved leave: before it starts, all of it; once under way,
  from tomorrow (`cut_short_on`). The days given back stop being "Leave".

**Deciding** (`leave:approve`: PRINCIPAL and SCHOOL_ADMIN):
- **The dashboard card**, "Leave requests": each waiting request with name, dates, working days
  and type, and Approve and Reject on its row. Reject asks for a short reason, which the person sees.
  The clash line: "2 other teachers on leave Mon, 9 Nov" (approved leave of others like them,
  teachers for a teacher, on the request's busiest day). A decided row goes at once; the card's
  count and the menu's go down with it (one cache). "No leave requests waiting." when empty.
  At most five rows, then "N more waiting". Stacks at phone width.
- **The reason is never on the card or the list**: the list endpoint does not carry it. It is in
  the detail, opened from the name, for the person deciding (and the person who asked).
- **"Leave requests"** (`/leave/requests`): waiting, approved, not approved, cancelled; a link from
  the inbox opens one (`?open=`).
- **The menu count**: beside "Leave requests", and on the People heading while that group is folded.
- **Nobody decides on their own leave** (the server refuses; the row says "Yours: someone else
  decides"). A principal's own leave goes to the school admin; without a principal, the admin decides.
- **Inbox**: the deciders (principals, else admins, never the person asking) when asked; the person
  when decided; whoever approved it when it is called off. Type `LEAVE`.

**What approval does**: each working day becomes "Leave" in staff attendance, with source `LEAVE`
and the remark "Approved leave (Sick)" (never the reason). A day already showing them at school is
left as it is; a card scanned on a leave day wins. Salary already pays leave. The staff register
tags such days "Leave request".

**Data**: V35 `leave_requests` (one table for both kinds; the student columns are for Step B),
`staff_attendance.source` gains `LEAVE`, `notifications.type` gains `LEAVE`, permissions
`leave:request` and `leave:approve`.

**Also**: the shared green button (`variant="success"`, used only here) was `success-600`, below
4.5:1 with white text; now `success-700`. Overview never folds now that it holds My leave too.

**Tests**: backend `LeaveTest` (15: counting, back-dating, refusals, no staff record, approve and
the register, reject, own leave, the clash, notifications, withdraw and call off, cut short, only
your own, the reason only in the detail, my leave, schools kept apart). Frontend
`LeaveRequestsCard.test.tsx` (6) and `MyLeavePage.test.tsx` (3). Browser `leave-staff.spec.ts`:
ask, decide on the card, the day shows Leave; the accessibility check in light and dark, full and
empty; no sideways scroll at 360 px.

### Leave requests, Step B: student leave — **COMPLETE** (2026-10-27)

A parent asks for a child's leave in the portal; the class teacher decides, on their dashboard.

**Asking: the portal's "Leave" tab** on each child (parents only; a student does not ask for
their own). Type (Sick, Family event, Other), From, To, reason. Whole days only: the register is
taken once a day. The school days are counted as the dates are picked, with the holidays of the
child's class's campus. Sick leave up to 3 days back; the others from today on; at most 30 days;
no overlap with the child's own waiting or approved leave; a child not in a class this session
cannot be asked for yet. Withdraw while waiting; call off approved leave before it starts, or from
tomorrow once under way (owner rule, as for staff); days already marked Excused stay.

**Who decides**: the class teacher of the child's section when asked. **Rerouted to the principal**
(anyone with `leave:approve`; the school admin when there is no principal) when the section has no
class teacher, the class teacher has no login or has left, or is on approved leave today. Worked
out each time the list is read, so it hands over when the teacher goes on leave and comes back when
they return. Another teacher can neither see nor decide it.

**The dashboard card**, "Student leave requests": shown to a class teacher always ("Class teacher
of Grade 5 - A"; "No leave requests waiting." when empty), and to the principal only when something
was rerouted to them ("Class teacher away: sent to you"). Each row: child, class, dates, school days,
type, and the clash ("3 others in Grade 5 - A on leave Mon, 9 Nov"), with Approve and Reject (a
reason the family sees). Never the reason on the card; it is in the detail. The menu's "Leave
requests" count adds these; the page has Staff and Students tabs (`?tab=students`).

**What approval does**: a register cannot be marked ahead and a register with anyone in it counts as
taken, so leave is not written ahead. Days whose register was already taken: the child becomes
Excused (a day they were there stays). Days not yet taken: the register opens with the child
pre-set to Excused and tagged "On approved leave" (`StudentLeaveCalendar`, asked by attendance and
answered by the leave module); the teacher can still change it. Excused is not an absence: no
absence message to the family, and it counts on neither side of the percentage.

**Inbox**: the class teacher (or the principals when rerouted) when asked; the parent, in the
portal, when decided; whoever approved it when called off. The call-off event is now general
(`LeaveCancelled`).

**Leave in the portal's top menu** (owner request): Home · Children · Leave · Notices · Inbox, for
parents only (on a phone, the bottom bar's fifth item). `/portal/leave`: with one child at school,
their form straight away; with several, a "For" choice of child; every child's requests in one
list, newest first, each with the child's name. A child who has left or graduated is not offered.
The child's own Leave tab stays (the same form). `PortalLeavePage.test.tsx` (3), the menu order and
a student's menu in the portal tests, and the browser test opens it from the menu, dark at 360 px.

**Also**: the line under a child's name on every portal child page ("Grade 5 - A · 2026-2027") was
`ink-500` on the grey page, 4.47:1; now `ink-600`.

**Tests**: backend `StudentLeaveTest` (12: asking and counting, refusals, own child only, approve
and the register, reject, another teacher, the clash, rerouted when the class teacher is on leave,
no class teacher, withdraw and call off, cut short, schools kept apart). Frontend
`StudentLeaveCard.test.tsx` (5), `ChildLeavePage.test.tsx` (3). Browser `leave-students.spec.ts`:
the parent asks, the class teacher approves on the card, the register shows Excused on both kinds
of day, a class without a class teacher goes to the principal; the accessibility check in light and
dark, full and empty, and no sideways scroll at 360 px.

### My leave for staff only, the only head's leave, and switching account (2026-10-27)

Owner questions: why the principal and the office admin have My leave, and how to move between the
principal's and the admin's accounts.

**My leave only for a login with a staff record.** Sign-in and `/auth/me` now say `staffMember`
(the login is linked to a staff record; `StaffMembership`, read under the account's school like
`StudentAccountStanding`). The menu item is `staffMemberOnly`. An office-only login, such as the
administrator made when the school registered, no longer sees it; opening the address anyway says
"This login is an office account" and points to Leave requests.

**The only head's own leave is recorded straight away** (owner decision). When nobody else could
approve it (no other principal and no other administrator), sending records it as approved, marks
the days Leave, and flags it `self_recorded` (V36), shown as "Recorded by you" / "Recorded by
self". The form says so first ("Nobody else approves leave in this school…") and the button reads
"Record leave". Nobody is notified. With a principal or another admin, nothing changes.

**Who sees money** (answered, unchanged by owner decision): teachers, clerks and other staff never
see amounts; the admin and accountant enter money; the principal reads it. When the principal and
the admin are the same person, they use the one school admin login.

**Switch account**, in the account menu of the office and of the portal. The accounts signed in to
recently on this device are listed by name and role (email, name, role and sign-in page only, never
a password or token; at most five; `recent-accounts` in local storage). Choosing one signs out and
opens that sign-in page with the email filled in and the cursor in the password. "Use another
account" opens an empty sign-in; "Forget these accounts" clears the list. Nothing stays signed in.

**Tests**: backend `LeaveTest` (the flag on `/auth/me`; recorded directly for the only head; the
principal still decides an admin's leave). Frontend `SwitchAccount.test.tsx` (4), `MyLeavePage`
(office account; recorded directly), the menu filter. Browser `switch-account.spec.ts`: the office
admin has no My leave, switches to the principal by name, the email is filled in, and the principal
has My leave; the dialog passes the accessibility check.

### Editing a session's dates (2026-10-30)

Owner question: how to set a session's start and end dates. They are set when a session is added
(Administration -> Academic sessions -> Add session); there was no way to correct them afterwards on
screen, though the server allowed it.

- **Edit** on every session opens the same form, filled in: name, start date, end date. Save changes
  or Cancel. The form scrolls into view.
- **Never shortened past a marked register.** The server refuses dates that would leave days whose
  student registers are already marked outside the session (they would drop out of its reports),
  naming the day: "Attendance is already marked on 6 Apr 2026, before the new start date. Keep the
  start on or before 6 Apr 2026." Longer is always fine. The existing rules stay: the end after the
  start, a unique name, no overlap with another session.
- Tests: backend `SessionDatesTest` (3); frontend `SessionsPage.test.tsx` (3, the page's first);
  browser `session-edit.spec.ts`, with the accessibility check in light and dark.

### "Saved" on save buttons (2026-10-30)

Owner request (1 of 5 that day): after saving, the button should say so.

- `Button` takes `saved`: green, a tick, the label "Saved", not clickable (a quick second click cannot
  save twice), and screen readers hear "Saved" through a status line. Only buttons that pass
  `saved` get the status line.
- `useSaved()` (`lib/useSaved.ts`): `markSaved()` for pages that stay open (shown 2 seconds, then
  back to normal); `markSavedThen(next)` for forms that close or move on (shown 0.7 seconds, then
  the form closes or the page opens). Only called on success, so a failed save never says "Saved".
- Forms shown on the page (not in a pop-up) call `finishNow()` when another form opens: the saved
  form closes at once, so its delayed close cannot shut the form just opened (found by the
  browser tests: Edit on a second session, and Add section straight after Add class).
- Wired into every form that saves or edits: school profile, sessions, campuses, classes and
  sections, subjects, staff and student forms, add guardian, enquiries, register, staff
  attendance, marks entry, mark correction, grading scale, timetable, notices draft, expenses,
  fee heads / structures / concessions / late fee, payroll settings, parent alerts, online payments.
  Not on sign-in, delete, approve, check or create-login buttons.
- Tests: `Button.test.tsx` (+3), `useSaved.test.ts` (5), `SessionsPage.test.tsx` (+1, and Saved before
  the form closes, not on a refusal), `Enquiries.test.tsx` (waits for the student page); browser `saved-button.spec.ts`, with the accessibility check in
  light and dark.

### Enquiries on the dashboard (2026-10-30)

Owner request (2 of 5 that day): keep the enquired list on the dashboard.

- **Who:** whoever reads enquiries (`enquiry:read`): the school admin, the office clerk, and the
  principal, who reads only. No new permission.
- **The card:** "Enquiries" with the number open; New / Contacted / Visit booked counts; up to 5 open
  enquiries -- booked visits first, soonest first, then the newest -- each with the child, class,
  parent, phone, status and the visit ("Visit today 10:30", "Visit tomorrow", or "Visit was ..." in
  amber when the day has passed and nobody has followed up). A row opens the same enquiry window as
  the Enquiries page. "Record enquiry" (only with `enquiry:manage`; just a + on a phone) opens the
  form there. "See all" and "N more open" go to the Enquiries page.
- **Server:** `GET /enquiries?open=true`: New, Contacted and Visit booked only, ordered by visit day,
  then visit time, then newest. Without it the list is unchanged.
- Tests: backend `EnquiryTest` (+1: order, closed left out, teacher 403, another school sees none);
  frontend `EnquiriesCard.test.tsx` (5), `DashboardPage.test.tsx` (a teacher gets no card); browser
  `dashboard-enquiries.spec.ts`, with the accessibility check in light and dark.

### Student ID cards (2026-10-30)

Owner request (3 of 5 that day): ID cards from the student's Actions, as a PDF to download.

- **What a card shows** (owner decision): the school's logo, name, address and phone; the child's photo,
  name, class and section, roll number and blood group (when filled in); "Valid till" the end of the
  current session; a line for the principal to sign. **Never** the date of birth, admission number or
  the parent's name and phone: a lost card is read by strangers. No QR code, no back side.
- **Print:** bank-card size (85.6 x 54 mm), ten to an A4 page, two across and five down, the thin
  border round each card being where to cut. One child is one card at the top of an A4 page.
- **Where:** "ID card (PDF)" on the student's page and in the row's actions (View, Edit, ID card,
  Reset password) for anyone with `student:read`; "ID cards" on the Students list opens a window to
  choose the class and section, for the admin, clerk and principal only (`id_card:bulk`, V37). Only
  a child studying here now (ACTIVE) gets a card; the server refuses others and says why.
- **Row actions, re-measured with four:** words from a table of 1175 px (a window of about 1490 px),
  icons from 715 px, else the "⋯" menu. A 1366 px laptop shows icons; 1024 (beside the open sidebar)
  shows the menu.
- **Server PDFs:** Apache PDFBox 3.0.5, and Noto Sans, Noto Sans Kannada and Noto Sans Devanagari
  (regular and bold, SIL OFL 1.1) in `resources/fonts`. PDFBox cannot join Kannada and Devanagari
  letters, so `common/pdf/PdfText` shapes each line with Java's own text engine and draws it as
  outlines, with the same words underneath as invisible text so the PDF can be searched and copied
  from. Long names go onto two lines rather than being cut. The same code will serve the admission
  receipt (Step 4).
- **Downloads that are refused** now show the server's reason: the API client unpacks an error that
  came back as a file (this also helps report exports).
- Tests: backend `IdCardPdfTest` (8: pages, contents, blanks, Kannada and Hindi searchable, letters
  joined, long names, a broken photo) and `IdCardTest` (6 over HTTP: one card, nothing private,
  a section without those who left, refusals, who may, another school); `RoleBoundaryTest` records
  `id_card:bulk`. Frontend `idCards.test.ts` (3), `StudentsListPage.test.tsx` (+4, and the row action
  tests for four actions); browser `id-cards.spec.ts` (both downloads are real PDFs; accessibility in
  light and dark) and `students-list.spec.ts` (the new widths).

### Admission receipt (2026-10-30)

Owner request (4 of 5 that day): after admitting, an option to save an admission receipt as a PDF.

- **What it is:** one A4 page for the family confirming the admission. Not a fee receipt (those are
  made when fees are paid). The school's logo, name, address, phone and email; "Admission receipt";
  then Admission no. (the receipt's number too, so shown once), date of admission, session, the
  student's name, date of birth, gender, class and section (or "Not yet placed in a class"), roll
  number; every parent or guardian with relationship and phone, the primary one first; a "School seal"
  box, a "Received by (school office)" signature line, and "Printed on".
- **Where:** after admitting (the form, or admitting from an enquiry), the student's page opens with
  a green note, "Asha Rao is admitted.", and "Save admission receipt (PDF)". The note shows once: the
  page clears the browser's memory of it, so a refresh does not bring it back. Any time later,
  "Admission receipt (PDF)" on the student's page. Anyone with `student:read`; any status, since it
  records an admission that happened.
- **Server:** `GET /students/{id}/admission-receipt`, built from the same `AdmissionFormService.print`
  as the printed admission form, so they cannot disagree; the same PDF code as the ID cards.
- Tests: backend `AdmissionFormTest` (+3: the receipt's contents, mother first; not placed and a child
  who has left; teacher yes, parent no, another school 404, nobody signed in 401). Frontend
  `AdmissionReceipt.test.tsx` (2), `studentPdfs.test.ts` (+1), `Enquiries.test.tsx` (admitting tells
  the page); browser `admission-receipt.spec.ts` (admit, save from the note, the note gone after a
  refresh, save from the page; accessibility in light and dark).

### Phone + OTP sign-in for parents and students (2026-10-30)

Owner request (5 of 5 that day): some parents cannot type an email and a password. Decision: option B,
in test mode until an SMS provider is chosen.

- **Signing in:** the parent and student sign-in page opens on "Phone number" (or on "Email and
  password" when Switch account fills in an email). Type the mobile number, "Send code", type the
  6-digit code, signed in. A number with more than one login (two schools, two parents sharing a
  phone) is asked which one: "Lata Rao · Parent, Greenfield Public School".
- **Who:** a login holding only PARENT or STUDENT whose guardian's or student's phone it is: active,
  in an active school, a student still at school. Never staff: a teacher whose login is also a
  parent's keeps email and password.
- **The code:** six digits, five minutes, once; only the newest works; five wrong tries use it up;
  stored as a BCrypt hash. Three codes a number in fifteen minutes, ten a day, five asks a minute
  per connection; a wrong code counts as a failed sign-in for the connection's limit. The answer to
  "send" is the same whether or not the number has a login, and a row is written either way.
- **Option B, logins by phone only:** the office's "Create login" now offers "With a code sent to
  their mobile" first: no email, no password. The person must have a mobile on file (for a student,
  their own). Such a login shows "Signs in with: a code sent to +91 ******1111", has no Reset
  password (refused by the server too), and no Change password in the portal menu.
- **How the number is found before a school is known (V38):** `users.email` is now optional;
  `users.sign_in_phone` is kept equal to the guardian's or student's phone by triggers on guardians
  and students (insert, phone, user_id, deleted_at), with `sign_in_phone_key` (the last ten digits,
  generated) indexed for the lookup. users is outside row-level security (V5), so sign-in needs no
  way round the policies; the triggers run inside the school's own session. The migration copies the
  existing logins' numbers; on a database whose migration owner is under row-level security that copy
  finds nothing, and each row's next change fills it in.
- **Test mode:** `app.phone-sign-in.test-mode` (local and test profiles only) writes the code to the
  log ("PHONE SIGN-IN CODE") and returns it to the sign-in page, which shows it under "Test mode: no
  SMS is sent yet". The server refuses to start with it on under any other profile. Without it and
  without a provider, no code is sent and the log says so at startup.
- **Before going live:** choose an SMS provider and complete DLT registration (Indian SMS), then
  send through it in `PhoneCodeSender`.
- Tests: backend `PhoneSignInTest` (10: phone-only parent, email login by phone, student and a
  student who left, never staff, code rules, limits and the same answer, not a mobile, the choice,
  the number following the guardian, the office). Frontend `PhoneSignIn.test.tsx` (7),
  `PortalAccessPanel.test.tsx` (+2, and the email form behind its choice), `SignInDoors.test.tsx`
  (email tab). Browser `phone-sign-in.spec.ts` (the office makes the login, the parent signs in on
  a phone-sized screen; accessibility in light and dark at each step); the contrast, illustration
  and student-leave tests open the email tab.

### ID card design, and the principal's signature (2026-10-30)

Owner request: an ID card designed like their sample (a school's printed card), downloaded straight to
the computer without being opened (as before). Decisions: 1A -- the card keeps the earlier rule (no date
of birth, admission number or parent's details); 2B -- the principal's signature as a picture.

- **The card, standing up** (54 x 85.6 mm), nine to an A4 page (3 x 3) with cut lines. Layout revised
  the same day (owner): a navy band with the school's logo on white in its top right corner and the
  school's name in capitals (up to three lines), address and phone beside it -- the band grows a little
  for long details; a navy strip down the left with the session reading upwards, edged by a green and a
  yellow curve; "IDENTITY CARD"; the photo large and centred, the same size on every card of a section;
  the child's name under it; CLASS & SEC, ROLL NO, BLOOD GROUP, VALID TILL as "LABEL : value" (a detail
  the child does not have is left off); the principal's signature (or a line to sign on) above
  "Principal".
- **A template, not fixed code** (`IdCardTemplate`): brand colour, the two curve colours, the body
  colour, where the logo sits (top right or top left), which details print and in what order, the
  session on or off. One design ships, CLASSIC. A school setting for a brand colour and a choice of two
  or three designs plugs in at `IdCardTemplate.forSchool`; there is deliberately no card designer.
- **Preview before download** (owner, same day): "ID card" on the student's page and in the row's
  actions, and "Show cards" in the section window, open a preview -- a picture drawn by the server from
  the very PDF that prints (`/students/{id}/id-card/preview`, `/academics/sections/{id}/id-cards/preview`,
  with X-Cards and X-Pages; a section shows its first page) -- with Print (the PDF in a hidden frame, the
  browser's print window; a new tab where a frame cannot print) and Download PDF. The PDF is fetched once,
  on the first press. A picture, not the PDF, because a phone's browser cannot show a PDF in a page.
- **The signature (V39, `schools.signature_url`):** a "Principal's signature" card on School profile,
  under the logo: upload, replace, remove; kept as a PNG so a clear background stays clear. Unlike the
  logo, only `school:configure` can fetch it (`GET /settings/school/signature`): it reaches everyone else
  printed on a card. The preview sits on white in both themes.
- `PdfText.layout` takes a number of lines (the band's name uses three).
- Tests: backend `IdCardPdfTest` (12: nine to a page, the new wording, the signature as the card's one
  picture, long names on three lines; the template's fields and order, its brand colour and logo corner,
  and the photo in the middle, checked on the rendered page), `IdCardTest` (+2: the uploaded signature
  prints and only the office can fetch it; the previews, their totals and who may see them),
  `SchoolAdministrationTest` (+1: store, keep on profile save, replace, remove). Frontend
  `SchoolSignatureCard.test.tsx` (3), `IdCards.test.tsx` (4: the preview, Print and Download PDF on one
  PDF fetch, buttons waiting, a refusal), `studentPdfs.test.ts`, `StudentsListPage.test.tsx` (the row and
  the section through the preview). Browser `id-cards.spec.ts`: the signature, then each preview with
  Print and Download PDF, with the accessibility check in light and dark.

### Signatures print as ink only (2026-10-30)

Owner request: a signature photographed on grey paper printed as a grey box on the ID card. Clean the
paper out so only the ink prints, for existing signatures too.

- `SignatureInk.clean`: the paper's brightness is measured area by area (12 across the longer side, the
  75th percentile of each, blended between areas), so a phone photo's uneven light is followed; a pixel
  within 18% of the paper's brightness becomes see-through, from 42% darker it is ink, fully, with a soft
  edge between. Ink keeps its own colour. What is already see-through counts as paper: cleaning twice
  equals once. `cleanAndTrim` also cuts the empty paper round the ink away (a little room kept), so a
  signature photographed with wide margins fills its space above "Principal".
- Where: on upload (`ImagePreparer`, Use.SIGNATURE), when the office's preview fetches it, and when a
  card is drawn -- so a signature uploaded before this prints clean without being uploaded again.
- Tests: `SignatureInkTest` (5: grey paper, uneven light, a light-blue pen, trimming, cleaning twice),
  `SchoolAdministrationTest` (+2: an upload is stored as ink; one stored before cleaning is shown clean),
  `IdCardPdfTest` (+1: on the printed card the paper's place shows the card, the stroke shows ink).

### Each school's own ID card design, Step A (2026-10-30)

Owner request: let each school choose its ID card's look, with "Reset to default", a preview on any real
student, a logo check, and a record of who changed it. Notes from the owner: check the curves against all
eight colours; keep the choices in one place so a subscription plan check can be added later.

- **Administration -> ID card design** (`school:configure`): brand colour (Navy, Maroon, Green, Royal blue,
  Purple, Teal, Brown, Black, or a custom colour), logo top right or top left, which details print (class &
  section, roll number, blood group, valid till; at least one). A colour too light for the band's white
  writing (WCAG contrast under 4.5) is refused, on the page and by the server. **Reset to default** (after
  asking) brings back Classic navy, logo top right, every detail.
- **Preview** on the right, drawn by the server from the unsaved choices: on a student the school picks
  (one with a photo, else any at school, else a made-up one) or any student searched for under "Preview
  with a student" -- long names and missing photos show before printing.
- **Logo check**: "Your school has no logo" or "The logo is small and may print blurry" (shorter side under
  200 pixels) on the design page and in the ID card preview window (`X-Logo-Check`).
- **Who changed it**: "Last changed by Swati Office on ..." on the page; every save and reset in the audit
  log (`ID_CARD_DESIGN_CHANGED`, `ID_CARD_DESIGN_RESET`) with the old and new design.
- **One place for the choices**: `IdCardDesignPolicy` offers the choices (`choices`), checks a save
  (`check`), and turns the saved design into the template every card and preview is drawn from
  (`template`). A plan check goes in `choices`; nothing else knows the list.
- **Stored** in its own column, `schools.id_card_design` (V40), not in `schools.settings`: the School
  profile form saves the whole settings document and would wipe a design kept there. Null means the default.
- **Curves that suit the colour** (owner, 2026-10-31, after the eight colours were checked on rendered
  cards: on green the green line disappeared into the strip, on teal nearly, and on maroon and purple green
  and yellow looked loud): gold and white for maroon, purple, green and teal -- white beside the strip, gold
  outside it, as a white line against the pale body would vanish -- and green and yellow for navy, royal
  blue, black and brown. A school's own colour gets the pair that reads better against it, by hue: green and
  yellow for blues, near-greys and dark muted browns; gold and white for greens, teals, reds, pinks and
  purples. The rule gives every ready colour its listed pair. Decided in `IdCardDesignPolicy.Curves`.
- Tests: backend `IdCardDesignPolicyTest` (6: the eight colours readable, refusals, tidying, each ready
  colour's curves and the rule agreeing with them, own colours, a card drawn in each colour with its band and
  curve checked), `IdCardDesignTest` (8 over HTTP: the default, a save printing in maroon with the audit
  entry, refusals, Reset, the profile form keeping the design, the preview, the logo check, who may and
  another school). Frontend `IdCardDesignPage.test.tsx` (7), `IdCards.test.tsx` (+1, the logo warning).
  Browser `id-card-design.spec.ts` (from the menu; maroon and top left previewed on a long name; saved;
  the student's card maroon; Reset; accessibility in light and dark).

### Staff ID cards, Step 1: the front (2026-10-31)

Owner request: ID cards for all staff, in the student card's design, plus a solid strip with "STAFF" and the
designation in bold under the name; staff details chosen by tick box on the design page; never the personal
phone, home address, date of birth, salary or Aadhaar. Planned in three steps (each its own "ok"): 1 the
front; 2 the card code (QR by default, or a barcode) on staff and student cards, the verify page, switching
a card off and reissuing it, and the setting that stops old check-in cards; 3 an optional back side.
Decisions: D1 A (one code per staff member for check-in and verify), D2 A (blood group on the staff form),
D3 A ("DEPT / SUBJECT"), D4 A (verify page for any signed-in staff user of the same school). Reprinting keeps
the code, only "reissue" makes a new one, renewing only extends validity.

- **The card**: the student card's band, logo, curves and signature; the designation in bold under the name;
  then the staff details; a solid strip along the bottom in the second curve colour (yellow, or gold for the
  gold-and-white colours) with "STAFF" in the brand colour. To fit five details, the designation and the
  strip, a staff card leaves out the "IDENTITY CARD" title (the strip says what the card is), and its rows
  and signature box sit a little closer. Student cards are unchanged.
- **Details** (design page, "Details on staff cards", at least one): employee ID, department or subject,
  blood group, date of joining, valid till (the session's end, as on student cards). `IdCardService.card(Staff)`
  is the one place staff details reach a card and reads none of the private ones. A design saved before staff
  cards prints every staff detail.
- **Blood group** on the staff form and page (V41, `staff.blood_group`, optional).
- **Where**: "Staff ID card" at the top of a staff member's page, for anyone working here (active or on
  leave); "ID cards" on the Staff list for everyone working here, nine to an A4 page. The same preview window
  as students' cards, with Print and Download PDF. On the design page, "Student card / Staff card" switches
  the preview, and "Preview with a staff member" picks whose.
- **Who**: one card needs `staff:read`; everyone's needs `staff:read` and `id_card:bulk` -- the admin and
  the principal. The office clerk and teachers have no access to staff records (V31), so no staff cards.
- **The old printed check-in card stays for now**, renamed "Print check-in card(s)": it is the only card
  carrying the check-in QR until step 2 puts the code on the new card, and goes then.
- Endpoints: `GET /staff/{id}/id-card` and `/preview`, `GET /staff/id-cards` and `/preview`; the design
  preview takes `kind` (STUDENT or STAFF), `staffId` and `staffFields`.
- Tests: backend `StaffIdCardTest` (8 over HTTP: one card, nothing private, everyone's, refusals, who may,
  previews, chosen details, another school), `IdCardPdfTest` (+3: the staff card and its strip, no strip on
  a student's, the template's staff details), `IdCardDesignPolicyTest` (+1, staff details). Frontend
  `IdCards.test.tsx` (+3), `IdCardDesignPage.test.tsx` (+3), `StaffFormPage.test.tsx` (+1, blood group).
  Browser `staff-id-cards.spec.ts` (blood group; one card with its yellow strip, as a PDF; none for someone
  who left; everyone's from the list; staff details and a staff preview on the design page; accessibility
  in light and dark).

### Staff ID cards, Step 2: the QR code and the verify page (2026-10-31)

Owner's change to the plan: **staff cards only, QR only.** Student cards get no code, no secret code, no new
student column, no verify page and no switch-off or reissue panel; they stay as approved (photo large and
centred). No barcode option.

> **Do not print real staff cards until the site address is the real domain.** The QR code holds
> `<FRONTEND_BASE_URL>/V/<code>` (setting `app.id-cards.verify-base-url`, from `FRONTEND_BASE_URL`; in
> development `http://localhost:5173`). A printed card cannot be changed: cards printed now would open the
> wrong address. The scanner and the verify page read the code from any address, so check-in keeps working,
> but a phone camera would not open the verify page.

- **The code**: each staff member's existing check-in code (128 random bits; D1 A: one code for check-in and
  verify). The card's QR holds only the link to the verify page with that code, in capitals -- a QR stores
  capitals and digits in far fewer squares, so each square on the card's small corner is bigger (40 pt,
  14 mm; read back from rendered cards by ZXing at full and half resolution). Never a name or number.
- **On the card**: bottom left, on its own white square standing on the STAFF strip; STAFF is centred in the
  rest of the strip. Drawn as squares (sharp at any size) with the ZXing library (Apache 2.0).
- **Verify page** `/v/<code>` (routes ignore capitals): for anyone signed in on the same school's staff
  (`staff_card:verify`, V42: admin, principal, clerk, teacher, accountant, staff; never parents or students).
  Signed out, the login page sends them back (the address is kept in memory, never in the login page's
  address). Shows the photo, name, designation and **Valid** or **Not valid** with the reason: switched off by
  the office (when, and the reason), no longer works here, or not one of the school's current cards (another
  school's, a replaced card, or never issued -- all read the same, so nothing leaks).
- **The code stays secret**: the page moves it out of the address bar at once; it goes to the server in a
  request body (`POST /staff-cards/check`), never an address; no answer, error message or log line contains it
  (tested by capturing the log). The office's panel never shows it.
- **Office controls** ("ID card" panel on the staff page, `staff:update`): Switch off (optional reason, shown
  to whoever scans), Switch on, Issue new card (asks first; a new code, the old card stops at once, the new
  one is on). Each in the audit log (`STAFF_CARD_SWITCHED_OFF`, `_ON`, `_REISSUED`). Reprinting keeps the code;
  renewing for the next year needs nothing (valid while working here and switched on).
- **Check-in**: accepts the new card's link and the old printed `SMSTAFF1:` cards. A switched-off card is
  refused ("This card has been switched off by the office."). Check-in settings: **Accept only the new staff
  ID cards** (off by default); on, old cards are refused with "This is an old card. Please use your new ID
  card." (V42, `staff_checkin_settings.new_cards_only`).
- **Gone**: the old browser-printed check-in card (`/print/staff-card/:id`, `/print/staff-cards`), its links,
  and the check-in card panel with its on-screen QR code.
- Tests: backend `CheckinTokenTest` (3), `StaffCardTest` (5 over HTTP: valid for every staff role, not for
  portal roles; the reasons; office only and the audit log; check-in with new, switched-off and old cards;
  the code in no answer or log), `IdCardPdfTest` (+2: the QR reads back; never on a student card),
  `StaffIdCardTest` and `IdCardTest` (the staff card's QR is the verify link; none on a student's).
  Frontend `VerifyStaffCardPage.test.tsx` (6), `StaffCardPanel.test.tsx` (3), `scanLogic.test.ts` (+1),
  `StaffAttendancePage.test.tsx` (+1). Browser `staff-card-qr.spec.ts` (camera link while signed out, sign in,
  Valid; switch off with a reason, Not valid, no check-in; on again; old cards stopped; a new card; the code
  never on the page; accessibility in light and dark).

### Staff ID cards, Step 3: dropped (2026-10-31)

The owner dropped the optional back side: staff cards keep front-side information only, and student cards
stay exactly as they are. Nothing was built for it.

### The offline banner reads clearly (2026-10-31)

A full browser run that happened to lose the network showed the "You are offline" banner on nine pages, and
each failed the contrast check: white writing on amber. The writing is now dark (`text-ink-950`) and the
banner keeps its colours in the dark theme (`data-fixed-colors`). Tests: `OfflineBanner.test.tsx` (2);
browser `offline-banner.spec.ts` (the browser taken offline, the check in light and dark, back online).

### Easier to use, Step A: a shorter menu (2026-10-31)

Owner request: the app felt complicated. Plan of five steps (A shorter menu; B calmer screen; C lists that
explain themselves; D a short dashboard per role; E phone and wording), each with its own "ok". Step A only
moves where screens are found. **No feature, page, button, setting, report, print, permission, address or
backend behaviour changed.**

- **38 menu links became 19** (the admin sees 18, the principal 16, the accountant 11, the teacher 10, the
  clerk 6). Related screens sit behind one link as **tabs** across the top of each of them:
  Attendance (Attendance · Register), Staff attendance (Staff attendance · Scan attendance), Salary & loans
  (Staff salary · Staff loans) under **Staff** (owner's choice), Classes & subjects, Timetable (Section ·
  Teacher · Period timings), Exams (Exams · Enter marks · Results · Grading scale) under **Academics** (the
  owner's name for the group), Fee records (Invoices · Receipts · Daily collection · Defaulters), Reports
  (Report hub · Finance overview), Notices (Notice board · Manage notices), Settings (School profile ·
  Campuses · ID card design · Academic sessions · Parent alerts · Online payments). Groups: Home, Students,
  Staff, Academics, Fees, Reports, Messages, Administration. Leave requests (with its count) moved to Home,
  beside My leave: it is the reader's to-do list, staff leave or students'.
- **Every screen keeps its name, address and permission**; a tab shows only if its screen did before, and a
  menu link opens the first tab the reader may see (a gatekeeper who may only scan goes straight to the
  scanner). No address changed, so nothing needed redirecting.
- Proof: `navigation.test.ts` freezes the old menu screen by screen and checks each is still there with the
  same name, address and permission, and that every system role (admin, principal, clerk, accountant,
  teacher, staff, a scan-only gatekeeper; with and without a staff record) reaches exactly the screens it
  reached before. `SectionTabs.test.tsx`: the tabs, the open one marked, none for a screen on its own.
  Browser journeys updated to the new menu names.

### Easier to use, Step B: a calmer screen (2026-10-31)

Layout only, same rule as Step A: **nothing removed, no behaviour or permission changed.**

- **Page title:** the coloured box around it is gone; the icon beside the title keeps its group's colour as
  the accent. Less space above and below, so the work starts higher. The small line above the title names
  the place: the group for a page of its own ("Students"), group and menu link for a tab ("Fees · Fee
  records"). On a laptop a tabbed page leaves that line out (the tabs and the lit menu link already say it);
  on a phone, where the menu is hidden, it always shows (owner).
- **Top bar:** search, campus, session, trial badge, bell, "+ New" and the account menu stay. The theme
  button moved into the account menu as **Appearance: Light · Dark · Match device** (the same three choices,
  remembered on the device as before; arrow keys, Enter and Space work; the menu stays open to show the
  change). The bar's "Portal" button is gone: the same link was already in the account menu ("Open Parent
  Portal"). The "where am I" text is gone: the title says it. The phone's menu drawer keeps its theme button.
- Proof: `calmer-screen.spec.ts` (keyboard, remembered after a reload, contrast measured on the rendered page
  with the menu open in light and dark, the phone title); unit tests for the title line and menu choices;
  all 36 menu screens fit at 360, 390, 1280, 1366 and 1536 except the dashboard at 360 (17px, as before
  Step B; left for Step D).

### Easier to use, Step C: clearer lists (2026-10-31)

Layout only, same rule: **nothing removed, no behaviour or permission changed.**

- **Students and Teachers & staff: the whole row opens the record** (Ctrl or Cmd click: a new tab). The name
  stays a real link for the keyboard and screen readers. A click on the row's buttons or menus, inside a
  dialog opened from the row, or at the end of selecting text opens nothing. Phones already opened the
  record from the card. `DataTable` takes `rowHref` for this; other lists are unchanged.
- **One steady set of row actions** instead of three layouts chosen by width (words, icons, "⋯"):
  **Edit** as a button with its word, then **More ▾** with the rest (students: ID card, Reset portal password;
  staff: Reset password). The View button came off the row: the row and the name do the same. On a table
  under 48rem (a tablet, or a 1024 window beside the menu) the same two buttons keep their icons, names and
  tooltips and drop their words, so nothing scrolls sideways. A role with nothing to do on a row sees an
  empty Actions cell (the principal and accountant on staff).
- Invoices, receipts and the other lists are unchanged (no record page to open from them).
- Found, not changed here: on a page whose title has many buttons (a student's profile, the Students list)
  the buttons squeeze the title at 700-1024 px; it was so before Steps B and C.

### Sidebar shape and a light/dark button (2026-10-31)

Layout only: every role reaches exactly the same pages (measured in the running app, and
`navigation.test.ts` unchanged).

- **Sidebar:** Home's pages (Dashboard, Leave requests, My leave) are plain buttons at the top with no
  heading. A group with several pages the reader may open is a dropdown with an arrow, for every role (it
  used to fold only on menus over 12 links); the group holding the current page opens itself. A group with
  only one such page is that page's button, named after the page and wearing the group's icon and colour:
  Reports and Settings for the admin; per role, e.g. a teacher's Notices, a gatekeeper's Staff attendance.
  The unused `foldable` flag left `navigation.ts`.
- **Light or dark beside the bell** (from tablet width up; the phone's menu drawer has the same button):
  one click each way between Light and Dark. Match device stays in the account menu only and is still the
  default; from it, the first click goes to the opposite of what the screen shows. Every theme control on
  the page shares one choice (`useTheme` tells the others), so the button and the account menu always
  agree. The public pages keep their three-way button.

### Easier to use, Step D: a short dashboard per role (2026-10-31)

Layout only: no card, figure, chart, link or permission removed; no backend change.

- **Today first, in balanced columns.** The top row: the attendance rings beside Quick links. Under it,
  the rest (Leave requests, students' leave, Enquiries, Needs your attention, setup progress, the notice
  board) flows into two columns the browser balances by real height (CSS columns, a card never split), so
  no gap opens on either side whatever the cards hold (owner, 2026-11-01: a fixed left/right split moved
  the gap from right to left on his school's data). One or two cards stack at full width instead (a
  teacher's); the columns start at three cards that actually show. One column on a phone, in that order.
- **The accountant's money leads:** with no registers, Quick links, Income and expenses and Recent payments open the flow.
- **A teacher's Class by class stays open** below: it is their registers.
- **"School figures", folded by default** and remembered on the device (`dashboard.figuresOpen`): whatever of
  Class by class, Income and expenses, Twelve months, Recent payments and School & plan / Setup complete the
  reader had and is not already shown above. Its line says what is inside.
- The figures row sizes to the reader's figures (no empty slot for the accountant's four); Needs your
  attention puts each item's detail under it instead of cutting it off.
- **360 px phone:** the charts' screen-reader tables sit in an sr-only box (a table ignored the 1px width and
  pushed the page 17px wide). All 36 menu pages now fit at 360.
- Page length on a laptop (sample school): admin 3200 → 1304 px, principal 3200 → 1289, accountant 2384 → 1352,
  clerk 1496 → 1002, teacher 1854 → 1777 (its registers stay open).

### Easier to use, Step E: the office on a phone (2026-11-01)

Layout only: nothing removed, no permission or address changed.

- **A bottom bar on phones** (under 640 px; the portal's bar is the model): Home, three everyday pages, and
  Menu (opens the full menu, as the ☰ button still does). Agreed per role: admin Students · Attendance ·
  Fees; principal and teacher Students · Attendance · Notices; accountant Fees · Students · Notices; clerk
  Students · Enquiries · Notices. Chosen from the reader's own menu (`bottomTabs`), so a custom role only
  gets pages it already has (a scan-only gatekeeper: Home and Menu). The page you are on is lit; Home
  carries the leave count waiting on the reader. Pages leave room at the bottom (and for a phone's home bar).
- **Top bar below a laptop:** the school's mark only (the name was cut to a letter or nothing, and the
  search box slid over the mark); the full name is in the Menu drawer and a laptop's sidebar. The tablet
  search box is a little narrower (160 px, from 192) so the bar fits. The trial badge says "5 days" on a
  phone ("5 days left" from tablet width).
- Found, not changed: the Grading scale page is 74-202 px too wide at 640-1024 px, as before Step E.
- Wording: a list of plainer words was offered to the owner; none changed without approval.

### The theme as a menu beside the bell (2026-11-01)

Owner's change of plan for the one-click button: the sun/moon button beside the bell (and the same button
in the phone's menu drawer) opens a small menu, **Light · Dark · Match device**, the current one ticked
(`ThemeMenu`, on the shared `Menu`: arrow keys, Enter or Space, Escape back to the button; each choice read
out as checked or not). Match device is still the default. The account menu's Appearance section is gone.
The choice is remembered on the device as before, and every theme control on the page follows it. The
public pages keep their three-way round button; the one-click `flip` is gone.

### Academics without double work, step 1: the Add lesson dialog (2026-11-01)

Owner-approved plan of seven small steps (timetable dialog; teacher timetable; new exam; adding papers; marks
entry; a four-step exam guide; classes and teacher assignments). No feature removed, no change to who sees what.

- **From a "+ Add" box** the dialog shows "Class · Day · Period (times)" as one line, with "Change day or
  period" for the full dropdowns, and asks only Subject, Teacher and Room. The top "Add lesson" button keeps
  every dropdown. Editing a lesson keeps them too (a lesson can still be moved).
- **Teacher:** only the teachers assigned to that subject for that section (Classes > Subjects) are listed;
  the server refuses anyone else, so offering them only led to a refusal on Save. With exactly one, it is filled
  in and said so ("Filled in for you … change it above"). With none: "No teacher is assigned … yet. You can
  save the lesson without one" and an "Assign a teacher" link for whoever may assign (the office otherwise).
  "No teacher for now" stays a choice. If the assignments cannot be read, every teacher is offered as before.

### Academics step 2: the teacher timetable (2026-11-01)

On a teacher's timetable each lesson leads with the class (the question a teacher asks), the subject is the
smaller line under it, and the room is its number with a small door icon ("Room" is read out to screen readers,
not shown in every box). A section's timetable, and the portal's, are unchanged.

### Printing a timetable (2026-11-01)

A **Print** button on the Section timetable (once a section is chosen) and on the Teacher timetable (once a
teacher is chosen), for whoever can see that timetable; no other page. It opens `/print/timetable?sectionId=`
or `?staffId=` in a new tab, printed with the browser's own print window (no "print all sections").

One A4 landscape sheet with a 12 mm `@page` margin on all four sides (`PrintShell` takes an optional margin;
other printouts keep 10 mm). Centred header: logo and school name (20 pt), "Class Timetable" or "Teacher
Timetable" (14 pt), the class or teacher (16 pt), then "Class teacher: … · Session …" (11 pt, dark grey; the
class teacher only when one is set). Days across, equal width, on a light grey row; periods down with times;
breaks as full-width shaded rows. Each box: subject then teacher (a teacher's sheet: class then subject), and
the room only when the lesson has one. The rows share the page height; with 10 or more periods the text steps
down from 11 pt to 9 pt so it stays on one page. "Printed on 01 Nov 2026" at the bottom right. No backend change.

### Academics step 3: New exam (2026-11-01)

The name box hints "e.g. Unit Test 1, Half Yearly". The end date follows the start date until the reader
changes it, and says so under the box ("Follows the start date until you change it"); once changed it stays,
but a start moved past it takes it along, and the date picker offers no end before the start. Same fields,
types, buttons and permissions as before.

### Academics step 4: adding papers to an exam (2026-11-01)

The Subject list holds only the chosen class's own subjects (Classes > Subjects) that have no paper yet in this
exam; if those cannot be read, every subject as before, less those with a paper. A new paper's date starts at
the exam's first day. After a paper is added, the class, date, marks, times and room stay and the next subject
without a paper is filled in, with a line saying so ("Next subject filled in: Hindi … change any of them
above"). When every subject of the class has a paper, a line says so. Same buttons and permissions; the server
still checks each paper.

### Academics step 4b: a paper takes its subject's stored marks (2026-11-01)

When a subject is chosen in Add paper (by the reader, or as the next subject after adding), its maximum and
passing marks from the class's subject settings (Classes > Subjects) fill the boxes, still editable, and a line
says so ("Marks filled in from English's settings: 100, pass at 33" / "Next subject filled in: Hindi, with its
marks …"). A subject with no stored marks, or settings that cannot be read, leaves the boxes as they were. This
replaces step 4's "marks are kept" after adding: the next subject brings its own.

### Exams with the fewest clicks, step 5: entering marks (2026-11-01)

Owner-approved plan, steps 5 to 8 (marks entry; papers to mark for a teacher, also on the dashboard; the
four-step guide and opening a new exam on its Add paper form; results and a checked Publish). No feature removed,
no permission changed; office clerks still have no exam permissions.

- "12 of 40 students entered" with a bar at the top of the grid, counting as marks are typed.
- Only the paper's own class's sections are offered; a class with one section has it chosen. The only exam
  still open is chosen. The last exam and section come back while the reader stays signed in (per user, this
  browser tab; forgotten on sign-out: `lib/examChoice.ts`). A link still wins. Each automatic choice is said
  in a line ("Filled in for you: … the only exam still open", "Your last choice: …", "Grade 5 - A is the only
  section of Grade 5") with the dropdown above to change it.
- Enter in a marks box moves to the next student. "Save and next paper (Hindi)" saves and opens the class's
  next paper for the same section.
- Clicks, measured, 3 papers for one section: 14 before; 8 after (6 when coming back to a remembered choice).

### Exams step 6: a teacher's papers to mark (2026-11-01)

- **Server, read only:** `GET /api/v1/results/my-papers` (`marks:enter`, as for the marks grid) lists the
  signed-in teacher's own papers in exams still taking marks: one row per paper and assigned section, with
  "entered of total" (a mark or marked absent, out of those enrolled). It is exactly the (section, subject)
  pairs the caller is assigned this session, the same rule `MarksAuthorizer` already applies, so nothing new is
  visible. A login with no staff record or no assignments (an administrator, a principal) gets an empty list.
  `PapersToMarkService`, `PapersToMarkController`; tests in `ExamServiceTest` (own papers only, with counts;
  empty without assignments; published exams left out). No permission or data change.
- **Enter marks:** a "Papers to mark" card at the top, unfinished first, each opening with exam, paper and
  section chosen; the paper being entered is marked; six shown, the rest one click away.
- **Teacher's dashboard:** a "Marks to enter" card with the unfinished papers (up to five), each opening straight
  into marks entry, and "All"; not shown when nothing is left to mark.
- Clicks, measured, a teacher opening their next paper: 5 before (7 before step 5), 1 after.

### Exams step 7: the four-step guide (2026-11-01)

- **Guide:** `ExamSteps` under the title on Exams, Enter marks and Results: Create exam, Schedule papers, Enter
  marks, Release results, with the current step marked and earlier steps ticked. A step the reader's role cannot
  take (a teacher's Create exam and Schedule papers) is shown greyed with no link; nothing is hidden or newly
  allowed.
- **Next step:** on Exams, "Enter marks" for the open exam once it has papers; on Enter marks, "Release results"
  carrying the chosen exam and section.
- **Create exam** now opens the new exam straight on its Add paper form, with Class focused.
- Clicks, measured: create an exam and reach its Add paper form, 3 before, 2 after; from a paper's marks to that
  section's results, 5 before, 1 after.

### Exams step 8: publish from Results, with a check first (2026-11-01)

- **Server, read only:** each paper in `GET /api/v1/exams/{id}/schedules` now carries `studentsMissing`:
  students enrolled in the paper's class with neither a mark nor an absent entry (a student marked absent is not
  missing). New `ExamResultRepository.countDoneForSchedule`; one test in `ExamServiceTest`. No permission or
  data change.
- **Results:** arriving with nothing chosen opens the last exam and section while signed in (or the only exam),
  with "Your last choice: …. Change it above." A Publish button on a draft for those with `marks:publish`; the
  Publish button on Exams stays.
- **Before Publish, on both pages:** one confirm listing each paper with students missing ("Hindi (Grade 5): 3
  students missing.") or "All papers have marks.", and that parents and students will see the results once
  published. Publishing is still allowed with marks missing, once confirmed. `publishCheck.ts`.
- Clicks, measured: Results tab to the section's results, 5 before, 1 after; results checked to published, 3
  before, 2 after.

### Academics check step 1: Grading scale on tablets (2026-11-01)

- The grades table needs a laptop's width. Below 1280px it scrolled sideways inside its card, hiding Edit and
  Remove, and its hidden "Actions" label escaped the scroll box and pushed the page 74–202px too wide (admin
  only; a teacher has no actions column). The one-row-per-grade list, until now phones only, is used up to
  1280px; the table from there. Same details and buttons. Measured: 0px too wide at 640, 768, 900, 1024 and
  1280, for admin and teacher.

### Theme menu fixes from the full browser run (2026-11-01)

- Opening the sun/moon menu with Enter now moves focus to its first choice. The floating menu stays hidden
  until placed, and the focus was tried while hidden, so it stayed on the button (`Menu.tsx`).
- The role line under your name ("School admin") is one shade darker: 4.34:1 on the hover background was
  under the 4.5:1 minimum (`AppShell.tsx`). Both found by `theme-menu` and `calmer-screen`, which now pass.

### Academics check step 2: adding a student who is in no class (2026-11-01)

- **Server, read only:** the student list takes `unplaced=true`: only students in no section this session
  (`StudentSpecifications.notPlaced`). One test in `StudentSortingTest`. No permission or data change.
- **A section's class list:** the Enrol box is folded under "Add a student who isn't in any class". Opened, it
  lists only students in no class (it used to list everyone, including students in other classes, whom the
  server then refused; 63 of them in the sample Grade 5 - A), and fills in the next free roll number, shown as
  filled in and still editable. Transfer, Withdraw, Promote and the admission form are unchanged.

### Academics check step 3: the Teachers box and the Classes links (2026-11-01)

- **Teachers box** (a class's subjects page): a class with one section has it chosen, with "Grade 5 has one
  section, so it is chosen for you." and still changeable. Current assignments show every section's teachers,
  grouped by section, without choosing one first. Clicks: assigning in a one-section class 7 → 5; seeing who
  teaches 2 → 0.
- **Classes page:** Roster and Curriculum are single links styled as the small buttons (each was a button
  inside a link: two keyboard stops). 24 → 12 keyboard stops on the sample school's page.

### Academics check step 4: wording (2026-11-01)

Words only, as the owner chose. Menu and tabs: Defaulters → Fees overdue, Invoices → Fee bills, Report hub →
All reports, Finance overview → Income & expenses, Register → Monthly register, Section timetable → Class
timetable; the Fees overdue, Fee bills and Income & expenses pages' own titles follow (the Fee bills page says
"fee bill" throughout). Classes: Roster → Class list (and that page's "Register" card), Curriculum → Subjects
& teachers (and that page's title); new descriptions on Classes, Subjects and the Teachers box. Kept as they
were, by choice: Academic sessions, Manage notices, Scan attendance, the Period timings text, "Select a
section/teacher". Page addresses are unchanged.

### Wording: "fee bill" and no "curriculum" (2026-11-02)

Everywhere people read it (pages, prints, the parent portal, the home and sign-in pages, server error
messages, the parents' notice when bills are made, and reports), "invoice" is now "fee bill" ("Bill no." in
columns; the export file is `fee-bills-<date>.xlsx`). "Curriculum" is gone from what people read: "Add
to this class", "not used by any class", "one of that class's subjects". Code, database, page addresses, report ids,
logs and the developer API notes keep their names.

### Subjects page: "studied by N classes" counts this school year (2026-11-02)

It counted a subject's class entries across every school year, so a 10-class school whose next year already
had Class 2 set up showed "studied by 11 classes". It now counts the current school year only
(`ClassSubjectRepository.countBySubjectIdAndSessionId`). Deleting a subject still checks every year. One test
in `AcademicsServiceTest`.

### Classes clean-up step 1: the Exams guide on one line (2026-11-02)

The step guide is now a shared piece, `components/ui/StepGuide.tsx`, sized by the room it has: all step
names from about 900px of room; below that a finished step shows only its tick; below about 480px only the
current step keeps its name (names stay as a tooltip and for screen readers); on a phone the Next step button
takes its own row. `ExamSteps` uses it unchanged. Measured: one line at 360–1366px for admin and teacher,
nothing too wide (before: "4 Release results" on a second row below 700px, and Next step below the steps at
1024–1150px).

### Classes clean-up step 2: the class set-up guide (2026-11-02)

- **Server, read only:** `GET /api/v1/academics/setup-status` (`academics:read`): classes, classes without
  sections, sections without a class teacher, classes without subjects, classes with a subject untaught in a
  section, and active students in no class, for the current school year, with where each Next step goes
  (`ClassSetupService`, `ClassSetupController`; one test in `AcademicsServiceTest`). No permission or data
  change. The timetable is left out, as the owner chose.
- **Classes page:** four steps (Add classes, Sections and class teachers, Subjects & teachers, Students in
  classes), each ticked by itself; the first open step says what is missing ("8 sections have no class
  teacher") and has Next step: the Add class form, the first class missing a section or class teacher, that
  class's Subjects & teachers page, or a class list with "Add a student who isn't in any class" open (`?add=1`).
  All done, it folds to "Class setup complete ✓", which opens again (remembered on this device). Shown to
  people who can take a step (`academics:manage` or `student:update`); a step they cannot take is greyed.
- **StepGuide:** Next step can be a button (a step on the same page) and can read just "Next step"; on a phone a
  long current step name ends in "…" (full name as a tooltip) so the line still fits.

### Classes clean-up step 3: tidy-up (2026-11-02)

- **"Section Section B":** a section a school named "Section B" is no longer shown with "Section" twice, on
  Classes and on the receipt, fee voucher and admission form prints (`lib/sectionLabel.ts`). Names are kept as
  entered.
- **Classes page:** each class and section row's Edit and Delete are in a "⋯" menu; Subjects & teachers, Add
  section and Class list stay as buttons (47 → 35 buttons and links on the sample school's page).
- **Class list:** each row starts with its roll number, in roll order as numbers (2 before 10; the server sorted
  them as text), students without one last by name. A search box finds by name or an exact roll number, with
  "2 of 9 students". On a phone Transfer and Withdraw move to their own line so names show in full. Nothing new
  is saved; Transfer, Withdraw and Promote are unchanged.

### Classes clean-up step 6: quick links on the class list (2026-11-02)

Under a class list's title: Attendance (today's attendance for the section), Timetable (the section's week)
and Fees (Fee bills filtered to the class and section), each shown only to people who can already open that
page. The timetable now starts on a section named in the link (`?sectionId=`), and Fee bills' list filter on a
class and section named in it (`?classId=&sectionId=`); both stay changeable, and the "Make this month's fee
bills" form is not filled in from the link. Clicks from the class list: attendance 3 → 1, timetable 4 → 1, the
section's fee bills 6 → 1.

### Fee collection check (2026-11-02)

- **Server, read only:** `GET /api/v1/fees/invoices/billing-check` (`fee:generate`): last month and this month,
  each with whether the fee setup has fees due (the same rule as making the bills: an active structure's
  automatically billed item whose frequency falls in that month of the school year) and whether any bills
  exist. The student list's rows carry `primaryGuardianRelationship`. Tests in `FeeServiceTest` and
  `StudentServiceTest`. No permission or data change.
- **Fee collection:** "October fee bills are not made yet. Make them in Fee bills", only for a month with fees
  due (quarterly and termly schools are not warned about off months) and only for people who make fee bills.
  Search results and the student box say "Grade 5 A · Father: Ramesh Rao"; the list closes on a pick and the
  box keeps the student. The Amount box starts at the full balance, editable. Unpaid bills first, oldest
  first, as "₹1,000 due of ₹2,500"; paid ones fold under "Show N paid bills" as "Paid ₹2,500". The Print
  receipt line after Record payment already existed.
- **Month names:** the shared `showMonth` and `showDay` write "Sep" (the browser's Indian English wrote
  "Sept").
- While taking pictures a script saved two real ₹500 receipts in the sample school (it faked the wrong
  address); they were reversed through the app (RCP-2026-000252, 000253).

### "Sep" on the dashboard, leave pages, parent portal and timetable print (2026-11-02)

The dashboard's dates (recent payments, notices, today, the year's start) and the leave labels ("3–5 Nov",
"Mon, 9 Nov") use the shared `dayMonth` in `lib/dates.ts`, so they write "Sep" like the rest of the app. The
look is otherwise unchanged (the weekday keeps its comma). The chart labels already cut to three letters. The parent
portal's dates ("6 Sep 2026") and the printed timetable's "Printed on 01 Sep 2026" follow too. Fee prints keep
full month names ("September 2026").

### Former students (2026-11-06)

- **Never deleted:** Archive is refused for a student with fee bills, marks or attendance ("Mark them as
  Withdrawn, Transferred or Passed out instead"); it stays for records made by mistake.
- **Leaving:** marking a student Withdrawn, Transferred or Passed out (Graduated, now shown as "Passed out")
  opens a form: left as, date left, reason. It warns when fees are unpaid but never blocks. The day and reason
  are kept on the student (V43: `left_on`, `leaving_reason`). Withdrawn and Transferred end this year's class
  place, as Withdraw on the class list does; Passed out keeps it, so final results stay with the class.
  Coming back clears the day and reason.
- **Class list Withdraw** asks "Only this class" or "Left the school…" (the same form).
- **Lists:** the Students list starts on Active (All statuses is one choice away). A **Former students** tab
  beside Students lists those who left, filtered by the school year they left in and searched by name or
  admission number (`former`, `leftFrom`, `leftTo` on the student list).
- **A student's page** shows their School years, their Results in every year (new read-only
  `GET /api/v1/results/students/{id}`, `result:read`) and a Fees summary.
- No permission changes. Tests in `AcademicsServiceTest`, `FeeServiceTest` (written, not run) and
  `FormerStudents.test.tsx`.

### Fee collection finds former students (2026-11-06)

The Fee collection search asked for Active students only, so a student who had left with dues could not be
found. It now finds every student on record (archived ones stay out); former students carry a "Left" tag and
"Left 31-10-2026 · Transferred" in place of their class.

### An earlier year's exam result uses that year's class (2026-11-06)

One student's result and a class's results looked up the class in the current school year, even for an
earlier year's exam, so after moving up a student's old results could not be opened. Both now use the exam's
own school year; a student who left during that year still gets their own result. This year's exams are
unchanged. One test in `ExamServiceTest`.

### Documents received (2026-11-06)

- **Settings › Documents** (`school:configure`): the school's own list of documents it collects; add, rename,
  move up or down, remove. Every school starts with seven (previous school TC, Aadhaar card, birth
  certificate, study certificate, marks card, caste certificate, photos): existing schools from V44, new ones
  at registration (`TenantBootstrap`). A document a student's record has is archived, not deleted.
- **Admission form:** "Documents received", each ticked with Original or Copy; recorded once the student is
  admitted, received today by the person admitting. Optional.
- **A student's page:** a Documents card, "2 of 7 received": each document Not received yet / Received /
  Returned, with the day, Original or Copy, and who. A document brought later is received here (Receive);
  a mistake is corrected with Change. Read with `student:read`, recorded with `student:update`.
- **Leaving:** the leaving form says "Originals to return: …" (never blocking), and a former student's card
  lists the originals still held first, each with Returned (the day and who). Copies are never returned.
- Only the record: no document numbers (no Aadhaar numbers) and no uploads. "Received by" is always the
  person signed in. V44: `document_types`, `student_documents`, with row-level security. No new permissions.
  Tests: `DocumentsReceivedTest` (written, not run), `StudentDocuments.test.tsx`.

### Promotion with a choice per student (2026-11-06)

- **Promote dialog** (a section's class list): every student with a choice for next year: Move up (into a
  section of the next class), Keep in this class (detained), Passed out (top class only), or Don't place yet.
  A published exam's result only suggests (passed moves up; not passed or incomplete stays); any student can
  be changed. A class with no published result starts everyone on Move up. New roll numbers are filled in by
  name order in each new section and stay editable. Passed out marks the student Passed out, leaving on the
  year's last day; their place this year stays, so their results stay with the class.
- **Server:** `POST /api/v1/enrollments/promote/plan` (`student:update`, as before): one choice per student,
  seats and roll numbers checked per section before anything is saved; the old one-section promote stays.
- **School years:** "Set as current" on a year that has not started says so ("… starts on 01-04-2027,
  which is after today") with "Switch anyway"; every switch is written to the audit log
  (`SESSION_SET_CURRENT`). No new permissions. Tests in `AdmissionAndPromotionTest` (written, not run) and
  `PromoteDialog.test.tsx`.

### Homework, step one: posting and the portal view (2026-11-06)

- **Academics › Homework** (`/homework`): a big Post homework button (phone first). A teacher posts for
  their own class and subject only (the marks rule), to several sections at once (ticks). Filled in for
  them, each shown as such and changeable: the class or subject when there is only one, the section when
  there is only one, and the due day as the next school day (working days and holidays). Up to 3 PDFs or
  photos, 5 MB each, from Take photo (the phone camera) or Choose file; photos over 1600 px are made smaller
  as JPEG on the phone. The server reads each file's real type from its first bytes (PDF, JPEG, PNG or WebP)
  and refuses anything else, whatever its name.
- The poster may Change it (text, day, sections; not the subject or class), Post again (same text, sections
  and files, for a new day) and Delete it. The class teacher sees every homework for their class. The admin
  and principal have no homework at all (owner, 2026-11-06): no page, no permission.
- **Portal:** a Homework tab for each child and for the student, their own section only, soonest due first,
  earlier homework folded away. Attachments open only for that section. No grading, no hand-in, no
  mark-as-done.
- V45: `homework`, `homework_sections`, `homework_files`, with row-level security. New permissions:
  `homework:post` and `homework:read`, teachers only (V46 takes back what V45 first gave the admin and
  principal, and drops `homework:delete`). Uploads may now be up to 6 MB per request; other uploads keep their own 2 MB check.
  Tests: `HomeworkTest` (written, not run), `HomeworkPage.test.tsx`, `PortalHomeworkPage.test.tsx`.

### Homework cards and step two (2026-11-06)

- **Cards:** the teacher's dashboard shows homework posted this week and a Post homework button (opens the
  form); a class teacher also sees today's subjects on their class's timetable, each marked set or not set
  yet, and See the week. Parent and student home: "Homework due tomorrow" (or the day's name when the next
  school day is not tomorrow), child by child, each opening the Homework tab; hidden when nothing is due.
- **Evening message:** one per child at the school's time (6 pm unless changed in Settings › Parent
  alerts, with its own on/off and channel), listing the subjects due on the **next school day** (days off
  and holidays skipped, the due-day default's rule). Sent once per due day (`homework_sent_for`). Phone by
  the HOMEWORK parent alert (primary guardian, quiet hours, opt-outs, test mode), and the portal inbox.
  The text names subjects only, never the homework (fixed SMS templates).
- **Send now:** an "Urgent: send to families now" tick on the Post form sends that homework at once (once
  only), and it is left out of the evening message. The list marks it "Sent to families now".
- **Week view:** My class › Week: days across, subjects down, a count per box that opens its homework;
  previous and next week. V47: `homework.sent_now_at`, the homework settings, the HOMEWORK alert and
  notification type. Tests: `HomeworkTest` (written, not run), `HomeworkStepTwo.test.tsx`,
  `HomeworkDueCard.test.tsx`.

### Formal printouts (2026-11-06)

- **One letterhead, changed in one place** (`PrintShell`): logo, name, address, phone, email, and the
  affiliation number and UDISE code when set (Settings › School profile › Printouts, kept in the school's
  settings, no migration). Same font and tables on every print page and on the report and list printouts.
- **Watermark:** the school's logo, faint and grey, behind every page (its name when there is no logo); a
  "Watermark on printouts" switch, on by default. **Footer:** "Printed on … by …" on every sheet.
- **Signature lines:** report card, marks sheet, tabulation, combined result (as before); the date sheet and
  the timetable now have Principal. Receipts and vouchers keep theirs, with their numbers and content.
- **Server PDFs** share one piece (`PdfLetterhead`): the admission receipt now has the same letterhead,
  watermark and footer; ID cards unchanged. `GET /api/v1/print/letterhead` for pages without one.
- **Reports:** the last report and its filters come back (this browser, per person); after Run, one row:
  Print · PDF · Excel. PDF is a real file from the server (`GET /reports/{id}/pdf`, the screen's 1000-row
  cap); CSV (every row) stays beside Run. Tests: `FormalPrintoutsTest` (written, not run),
  `FormalPrintouts.test.tsx`, `ReportsRemember.test.tsx`.
- Next: the documents proof PDF (Download proof once one document is received; missing ones "Not received
  yet"), on the same letterhead.

### Portal home for daily use (2026-11-06)

- Order (phone; on a laptop the first two sit left, the last two right): Homework due from today on (up to
  five, soonest first, "All homework"), Today's timetable (the period under way marked; "No school today"
  on a day off), the school's pinned notices (else the latest two), then attendance, the latest published
  result (percentage and grade) and, for parents, the fee balance, each opening its page.
- A parent with several children sees one at a time; chips switch the child, and the last one chosen comes
  back (this browser only). A student not placed in a class this year sees one clear line instead of empty
  boxes. The "Due tomorrow" card's job moved into the Homework block (the card was removed).
- Menu: Inbox is now **My alerts** (personal messages); the bell with its count opens the same page; Notices
  stays for school announcements. Tests: `PortalHome.test.tsx` (written, not run).
- **One menu row** (owner, 2026-11-06): Home · Attendance · Results · Timetable · Homework · Profile ·
  (parents: Leave · Fees · Payments) · Notices · My alerts, for the chosen child. The child's name and class
  sit above the row, with chips to switch child for parents (the last one remembered). "My records" and
  "Children" are no longer levels of their own, and the phone's bottom bar is gone: the row scrolls
  sideways. Every page and old address still works (`/portal/me`, `/portal/children`, `/portal/leave`).

### Downloads: Excel instead of CSV (2026-11-06)

- Reports' Excel is now made on the server with every row (`GET /reports/{id}/xlsx`), as the CSV was; print
  and PDF keep the on-screen 1000 rows. CSV is offered only where accounts data goes into other software:
  the financial reports and Salary on the Reports page, and the Fee bills and Receipts lists ("CSV (for
  accounting software)"). Students, Staff, Fees overdue and the other reports offer Excel and print only.
- Staff attendance › **Download report** opens "Staff attendance, day by day" for this month, already run.

### Monthly attendance, admission papers and the documents proof (2026-11-06)

- "Monthly register" is now **Monthly attendance**: a student with nothing marked shows "Not marked", not a
  red 0.00%; the header counts school days so far; the month stops at this month. Staff attendance gets its
  own Monthly attendance tab (`GET /api/v1/staff-attendance/month`), the same layout and day rules as
  salary; its "Download report" button is gone. Both monthly pages have Export: Excel, or print/PDF.
- Printouts have no page margin, so the browser prints no date, title or web address; each sheet keeps its
  white edge. The student page has one **Admission form** button; its screen has the admission receipt and
  **Documents received (PDF)** beside Print (`GET /students/{id}/documents/proof`, once one document is in;
  the rest "Not received yet"; letterhead and watermark; no document numbers).

### Admission in three steps (2026-11-07)

- The shared guide on top: 1 Student profile · 2 Documents · 3 Done. Step 1 is the existing admission form
  with the profile photo on the same step (uploaded once the student is saved); "Save and continue" creates
  the student with the automatic admission number. Step 2 (`/students/admit/:id/documents`) is the existing
  documents box, saved to the student, or "Skip for now". Step 3 (`/students/admit/:id/done`): Download
  admission form (server PDF, `GET /students/{id}/admission-form.pdf`, named
  Admission-Form-<name>-<admission no.>.pdf), Download ID card (the existing preview), Download document
  receipt (once one document is in; Documents-Receipt-<name>-<admission no.>.pdf, also on the Documents
  card), Open student's page, Admit another student. Phone first: the buttons stay above the bottom bar.

### Adding staff in four steps, and staff documents (2026-11-07)

- Guide: 1 Staff profile (the existing form with the photo on the same step) · 2 Documents · 3 Classes and
  subjects (teaching staff only; the existing teacher assignments) · 4 Done. Done: Download joining form
  (`GET /staff/{id}/joining-form.pdf`, Joining-Form-<name>-<employee no.>.pdf, no salary on it), Download
  document receipt (once one is in), Download staff ID card (existing preview), sign-in details when an
  account was made (the email; the temporary password is never shown again), Open staff page, Add another.
- Staff documents (V48): Settings › Documents has a Students list and a Staff list; staff start with Aadhaar
  card, PAN card, educational certificates, experience or relieving letter, bank passbook copy, passport
  photos. Each staff page has a Documents card (received, not received yet, returned; day, who, original or
  copy); once someone has resigned or been terminated, "Originals to return" with Returned. Only the admin
  and principal (`staff_document:manage`). No numbers, never an Aadhaar number, no scans.

### Staff loans removed (2026-11-07)

- Owner: "remove loan feature", deleted completely. V49 drops staff_loans, staff_loan_repayments,
  staff_loan_skips and salary_slip_lines.loan_id, and the `loan:approve` permission. Demo Valley's loan
  and its repayments are gone for good.
- Kept: old slip lines that repaid a loan stay as ordinary deductions with their label and amount, so
  issued and paid slips print the same; money a loan handed over stays as a "Staff loans" expense.
- Gone: the Staff loans page, loan receipt print, skip-this-month on a slip, the dashboard "loans awaiting
  approval" item, the "Approve loans" shortcut, and loan repayments on the daily cash (cash to hand over is
  now fees − paid out) and in the accounts summary. The menu shows "Staff salary" as a plain link.

### Logo and signature check on 5 schools (2026-11-07)

- Owner-approved test data: Demo Valley and 4 e2e schools (Bulk, Combined, Form, Receipt) now keep test
  logos and principal signatures. Every PDF and printout showed each school's own logo.
- Fixed: a wide logo gets up to 2.5x its height in width (2x on ID cards) instead of a square; the
  signature cleaner removes a lamp's shadow at a photo's edges (16 areas, edge trend carried out).
- Known limit: a very thin, light pen line may print broken at ID-card size.

### STEP 2 — the rest, each part needs its own plan and "ok"

- **B. Admissions and students.** Done: promotion (2B), bulk admission from Excel (2B-b),
  admission enquiries (2B-c), the printable admission form (2B-d).
- **C. Fees:** done (STEP 2C); online payment by UPI through Razorpay, test mode (2C-b).
- **D. Dashboards and reports.** Done: admin dashboard (2D-a), six reports with Excel and print (2D-b), day-end cash (2D-c).
- **E. Staff attendance, salary and loans.** Done: QR check-in (2E-a), salary (2E-b), loans (2E-c), reports (2E-d).
- **F. Exams:** done: date sheet, admit cards, printable marksheet, tabulation sheet and position
  holders (2F-a); combined result card (2F-b). Next: certificates -- Transfer Certificate,
  leaving, bonafide (2F-c). Later: the combined result in the portal.
- **G. Learning and communication.** Done: parent alerts by SMS and WhatsApp in test mode (2G-a). Next: real providers when the school has accounts.
- **H. Admin list, ID cards (no barcode), stock and inventory.**

**Before launch** (security review pass 2, owner decision 2026-10-23):

- ~~Forgot password answers in the same time for every email (finding 5).~~ **Done 2026-10-26.**
  The lookup and the link are made by a background worker (`passwordResetWorkExecutor`: two
  threads, a queue of 200). A request that finds the queue full is dropped and logged, never waited
  on, so the answer is immediate and the same for every email. `BeforeLaunchTest` holds the worker
  behind a gate to show the 202 comes back before any lookup runs, and compares answer times for a
  known and an unknown email.
- ~~A daily cap per address on registering a school (finding 6).~~ **Done 2026-10-26.** 10 a day per
  address (`register-school-per-day`), on top of 3 a minute; then 429 "Please try again tomorrow".
  `PublicRateLimiter.allowToday`: the day runs midnight to midnight UTC, kept in memory.
- ~~Demo request form: a spam trap and a daily cap (finding 10).~~ **Done 2026-10-26.**
  - A hidden "website" field: off-screen, out of the tab order and hidden from screen readers, so no
    person meets it. When it is filled in, the sender gets the usual thank-you and nothing is stored.
  - 20 requests a day per address (`demo-requests-per-day`), on top of 5 a minute.
  - Still to do when the operator screen is built: show its text as plain text.
- The local profile allows 1,000 registrations and demo requests a day, for the browser tests.
- Set `PAYMENTS_GATEWAY=razorpay` on the server: since finding 1, it will not start without it.
  Exact requirements (with `PAYMENTS_ENCRYPTION_KEY`, `PUBLIC_API_BASE_URL`, `FRONTEND_BASE_URL`
  and each school's Razorpay webhook): `docs/DEVELOPMENT_GUIDE.md`, §9c, "Online payments in
  production".
- Set `TRUSTED_PROXIES` to the reverse proxy's address. How to write it safely, the nginx headers,
  and how to check it after deploying: `docs/DEVELOPMENT_GUIDE.md`, §9c, "Behind a reverse proxy".
  Both cases are tested against a real Tomcat (`TrustedProxiesUnsetTest`, `TrustedProxiesSetTest`). Without it every request appears to come
  from the proxy, so the sign-in limit (finding 2) would treat the whole server as one address:
  10 wrong passwords anywhere, in any school, would pause sign-in for everyone for the rest of
  that minute. The staff check-in network check needs it too (pass 1, finding 2). Also known:
  the sign-in limit is per address, so a school whose staff share one internet connection
  shares one allowance of 10 wrong passwords a minute.
