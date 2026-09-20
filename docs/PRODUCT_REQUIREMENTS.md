# Product Requirements

**Status:** Draft for approval — Phase 0
**Last updated:** 2026-09-19
**Working product name:** *Scholara* (placeholder — change before Phase 1 if you prefer another)

---

## 1. Vision

A multi-tenant, cloud-hosted school management platform that a private school can sign up
for, configure in a day, and run daily operations on: admissions, student records,
attendance, fees, exams, results, timetable, and parent communication.

Sold per-school on a subscription, metered by student count and campus count.

### What "done" means for v1.0

A school administrator can, without our help:

1. Sign up and create their school.
2. Set up the academic year, classes, sections, and subjects.
3. Add teachers and staff, and invite them to log in.
4. Admit students and link their parents.
5. Take daily attendance.
6. Define a fee structure, generate invoices, collect payments, and print receipts.
7. Create an exam, enter marks, and publish result cards.
8. Publish a timetable and send notices.
9. See real, correct numbers on a dashboard.
10. Be confident no other school can see any of it.

---

## 2. Target users and personas

| Persona | Role | Primary need | Frequency |
|---|---|---|---|
| **Principal / Owner** | `SCHOOL_ADMIN` | Oversight: enrolment, revenue, attendance, staff | Daily glance, weekly deep dive |
| **Office administrator** | `SCHOOL_ADMIN` / `STAFF` | Admissions, records, certificates, notices | All day |
| **Accountant / Fee clerk** | `ACCOUNTANT` | Collect fees fast at a counter; chase defaulters | All day, queue pressure |
| **Class teacher** | `TEACHER` | Mark attendance in under a minute; enter marks | Twice daily |
| **Parent** | `PARENT` | Is my child present? What do I owe? How did they do? | Weekly / on alert |
| **Student** | `STUDENT` | Timetable, results, notices | Weekly |
| **Us (platform operator)** | `SUPER_ADMIN` | Tenant health, plan limits, support | Daily |

### Design consequences

The accountant and the teacher are the **throughput-critical** users. A fee counter with
twenty parents queueing cannot tolerate a slow or multi-step payment screen, and a teacher
between periods will not use an attendance screen that takes more than a few taps. These
two screens get disproportionate design attention.

---

## 3. Roles and permissions

> **Scope update (2026-09-19).** The build starts with five roles: `SUPER_ADMIN`,
> `SCHOOL_ADMIN`, `TEACHER`, `ACCOUNTANT`, `STAFF`. **`PARENT` and `STUDENT` are deferred**
> to the later portal work, along with the `/portal` screens and parent-initiated online
> payment. `CAMPUS_ADMIN` is likewise deferred until a multi-campus chain needs it.
>
> The table below is the full target model and is kept as the design target. Because
> authorisation is **permission-based, not role-enum based** (ADR-010), adding a deferred
> role later is a data change — a row in `roles` plus its permissions — not a code change.
> Requirements below tagged for parent/student access remain specified but move out of MVP.

### 3.1 Role definitions

| Role | Scope | Description |
|---|---|---|
| `SUPER_ADMIN` | Platform | Our staff. Manages tenants, plans, suspension. **Cannot read school business data by default** (see 3.3). |
| `SCHOOL_ADMIN` | One school (all campuses) | Full control of their school's configuration and data. |
| `CAMPUS_ADMIN` | One campus | Same as school admin, restricted to one campus. |
| `ACCOUNTANT` | School or campus | Fees, invoices, payments, expenses, financial reports. Read-only on students. |
| `TEACHER` | Assigned classes/sections | Attendance and marks for their own assignments; read own students. |
| `STAFF` | School or campus | Non-teaching. Permissions granted explicitly; nothing by default. |
| `PARENT` | Own linked children | Read child data; pay fees. |
| `STUDENT` | Self | Read own data. |

Two roles are **added** relative to the reference:

- `SUPER_ADMIN` — the reference must have an equivalent; a customer demo would never show it.
- `CAMPUS_ADMIN` — the reference isolates *per campus*, so a per-campus administrator is
  the natural counterpart. Without it, a 9-campus chain gives every branch head full
  chain-wide access.

### 3.2 Permission model

Roles are **coarse**; permissions are **fine**. A role is a named bundle of permissions,
so that a school can later create custom roles ("Front Desk", "Exam Controller") without a
code change — the reference advertises "Customizable", and this is the cheapest honest way
to deliver it.

Permissions are named `<resource>:<action>`, for example:

```
student:read      student:create    student:update    student:delete
fee:collect       fee:generate      fee:waive         invoice:void
attendance:mark   attendance:read   exam:manage       marks:enter
marks:publish     report:financial  user:manage       school:configure
```

Enforced at the API layer with method security, never only in the UI.

### 3.3 Access matrix (MVP modules)

`F` full · `W` write own scope · `R` read · `—` none

| Module | SUPER | SCH_ADMIN | CAMP_ADMIN | ACCT | TEACHER | PARENT | STUDENT |
|---|---|---|---|---|---|---|---|
| Platform / tenants | F | — | — | — | — | — | — |
| School settings | R* | F | R | — | — | — | — |
| Users & roles | R* | F | W | — | — | — | — |
| Students | — | F | F | R | R (own classes) | R (own children) | R (self) |
| Guardians / parents | — | F | F | R | R | R (self) | — |
| Staff | — | F | F | R | — | — | — |
| Classes / sections / subjects | — | F | F | R | R | R | R |
| Attendance | — | F | F | R | W (own) | R (children) | R (self) |
| Fee structures | — | F | F | F | — | — | — |
| Invoices | — | F | F | F | — | R (children) | R (self) |
| Payments | — | F | F | F | — | W (pay own) | — |
| Exams | — | F | F | — | R | R | R |
| Marks | — | F | F | — | W (own subjects) | R (published) | R (published) |
| Results | — | F | F | — | R | R (published) | R (published) |
| Timetable | — | F | F | — | R | R | R |
| Notices | — | F | F | — | R | R | R |
| Financial reports | — | F | F | F | — | — | — |
| Academic reports | — | F | F | — | R (own) | — | — |

`R*` = SUPER_ADMIN access to a tenant's data is **off by default**. It requires an explicit,
time-boxed, audit-logged support grant. The reference markets exactly this ("Our own team
cannot view your student records without explicit written permission"), and it is a
reasonable commitment to make — but only if we build the mechanism. We do, in Phase 17.

---

## 4. Functional requirements

Each requirement has an ID so tests and commits can reference it. `MVP` = v1.0 scope.

### 4.1 Tenancy & onboarding

| ID | Requirement | Scope |
|---|---|---|
| TEN-1 | A visitor can self-register a school, becoming its first `SCHOOL_ADMIN` | MVP |
| TEN-2 | Each school gets a unique immutable `code` and a unique `subdomain` slug | MVP |
| TEN-3 | A school has one or more campuses; a default campus is created at signup | MVP |
| TEN-4 | Every business record is bound to exactly one school and (where applicable) one campus | MVP |
| TEN-5 | A request authenticated for school A can never read or write school B's data, whatever the request body or path parameters say | MVP |
| TEN-6 | Plans enforce limits (max students, max campuses); exceeding a limit is refused with a clear error | MVP |
| TEN-7 | A school can be suspended; its users are then refused login with a distinct message | MVP |
| TEN-8 | Trial expiry transitions a school to read-only, not to data deletion | v1.1 |

### 4.2 Authentication & authorisation

| ID | Requirement | Scope |
|---|---|---|
| AUTH-1 | Email + password login issuing a short-lived access token and a rotating refresh token | MVP |
| AUTH-2 | Passwords stored only as BCrypt hashes (cost >= 12); never logged, never returned | MVP |
| AUTH-3 | Password policy: min 10 chars, not in a common-password denylist | MVP |
| AUTH-4 | `GET /api/v1/auth/me` returns the current user, school, campus, roles, permissions | MVP |
| AUTH-5 | Logout revokes the refresh token server-side | MVP |
| AUTH-6 | Access token carries `userId`, `schoolId`, `campusIds`, `roles` — and is signature-verified on every request | MVP |
| AUTH-7 | Failed logins are rate-limited per account and per IP; lockout after N attempts | MVP |
| AUTH-8 | Forgot/reset password via single-use, time-limited, hashed token | MVP |
| AUTH-9 | Admin can invite a user by email; invitee sets their own password | MVP |
| AUTH-10 | Every protected endpoint declares its required permission explicitly | MVP |
| AUTH-11 | Two-factor authentication for admin roles | v1.2 |

### 4.3 Students & admissions

| ID | Requirement | Scope |
|---|---|---|
| STU-1 | Create a student with personal, contact, academic, and guardian details | MVP |
| STU-2 | Auto-assign a unique per-school admission number; also support a manual override | MVP |
| STU-3 | List students with pagination, sort, free-text search (name, admission no., phone) | MVP |
| STU-4 | Filter by class, section, campus, gender, status, session | MVP |
| STU-5 | View a full student profile with tabs (profile, guardians, attendance, fees, results) | MVP |
| STU-6 | Update a student; changes to key fields are audit-logged | MVP |
| STU-7 | Deactivate (soft) rather than delete; hard delete only for `SCHOOL_ADMIN` and only if the student has no financial history | MVP |
| STU-8 | Link one or more guardians with a relationship type and a primary-contact flag | MVP |
| STU-9 | Enrol a student into a class+section for an academic session | MVP |
| STU-10 | Upload a student photo | MVP |
| STU-11 | Bulk import students from CSV/Excel with a validation report | v1.1 |
| STU-12 | Admission enquiry pipeline (enquiry, test, offer, enrol) | v1.1 |
| STU-13 | Promote students in bulk to the next class for a new session | v1.1 |
| STU-14 | Generate leaving certificate and ID card | v1.1 |

### 4.4 Staff

| ID | Requirement | Scope |
|---|---|---|
| STF-1 | Create staff with personal, contact, employment, and qualification details | MVP |
| STF-2 | Distinguish teaching from non-teaching staff | MVP |
| STF-3 | Auto-assign a unique per-school employee number | MVP |
| STF-4 | Optionally create a linked login account with a role | MVP |
| STF-5 | Assign a teacher to subjects, classes, and sections | MVP |
| STF-6 | Designate a class teacher per section | MVP |
| STF-7 | List, search, filter, deactivate | MVP |
| STF-8 | Staff attendance, leave, payroll, loans | Phase 7+ / v1.1 |

### 4.5 Academic structure

| ID | Requirement | Scope |
|---|---|---|
| ACD-1 | Define academic sessions with start/end dates; exactly one is current per school | MVP |
| ACD-2 | Define classes (grades) with a display order | MVP |
| ACD-3 | Define sections within a class, each with capacity and a class teacher | MVP |
| ACD-4 | Define subjects; map them to classes with credit/max marks and elective flag | MVP |
| ACD-5 | Section capacity is enforced on enrolment | MVP |
| ACD-6 | Class/section/subject names are unique within their parent scope and school | MVP |

### 4.6 Attendance

| ID | Requirement | Scope |
|---|---|---|
| ATT-1 | Mark daily attendance for a class+section+date, one status per student | MVP |
| ATT-2 | Statuses: Present, Absent, Late, Half-day, Excused leave | MVP |
| ATT-3 | Marking is idempotent — re-submitting the same day updates, never duplicates | MVP |
| ATT-4 | A unique constraint prevents two attendance rows for the same student and date | MVP |
| ATT-5 | Cannot mark attendance for a future date, or for a non-working day, unless overridden | MVP |
| ATT-6 | Monthly register view: students as rows, days as columns, with a percentage | MVP |
| ATT-7 | Per-student attendance percentage over a date range | MVP |
| ATT-8 | Absence triggers a parent notification (in-app in MVP; WhatsApp/SMS in Phase 13) | MVP |
| ATT-9 | Only the assigned teacher or an admin may mark a given section | MVP |
| ATT-10 | Period-wise (subject-wise) attendance | v1.1 |
| ATT-11 | Biometric / barcode device ingestion | v1.2 |

### 4.7 Fees

The commercially most important module, and the one where correctness matters most —
this is real money.

| ID | Requirement | Scope |
|---|---|---|
| FEE-1 | Define fee heads (tuition, admission, transport, exam, ...) as recurring or one-time | MVP |
| FEE-2 | Define a fee structure per class per session: a set of heads with amounts and frequency | MVP |
| FEE-3 | Assign per-student concessions/discounts (fixed or percentage) with a reason | MVP |
| FEE-4 | Generate invoices in bulk for a class/section/whole school for a billing period | MVP |
| FEE-5 | Generation is idempotent — re-running for the same period does not duplicate invoices | MVP |
| FEE-6 | Each invoice gets a unique, sequential, per-school, human-readable number | MVP |
| FEE-7 | An invoice has line items, gross, discount, net, paid, and balance | MVP |
| FEE-8 | Record a payment (cash, cheque, bank transfer, card) against one or more invoices | MVP |
| FEE-9 | Partial payments are supported; invoice status derives from the balance | MVP |
| FEE-10 | Every payment produces a uniquely numbered receipt | MVP |
| FEE-11 | Monetary amounts use exact decimal arithmetic — never floating point | MVP |
| FEE-12 | A payment can be reversed/refunded only by creating a compensating record; nothing is deleted | MVP |
| FEE-13 | Late fee rules applied after a due date | v1.1 |
| FEE-14 | Defaulters report with ageing buckets | MVP |
| FEE-15 | Family (multi-child) consolidated voucher | v1.1 |
| FEE-16 | Online payment via gateway | v1.1 (blocked on merchant account) |
| FEE-17 | Parent wallet / advance balance | v1.2 |
| FEE-18 | Printable voucher + thermal receipt | v1.1 |

### 4.8 Exams & results

| ID | Requirement | Scope |
|---|---|---|
| EXM-1 | Define an exam/test for a session, with type and weightage | MVP |
| EXM-2 | Schedule exam papers per class/subject with date, time, max and passing marks | MVP |
| EXM-3 | Enter marks per subject for a class+section in a grid | MVP |
| EXM-4 | Marks validated: 0 <= obtained <= max; absent flag supported | MVP |
| EXM-5 | Compute per-student totals, percentage, grade, pass/fail | MVP |
| EXM-6 | Grade bands configurable per school | MVP |
| EXM-7 | Rank/position within section and class | MVP |
| EXM-8 | Results are draft until explicitly published; only published results are visible to parents/students | MVP |
| EXM-9 | Printable marksheet | v1.1 |
| EXM-10 | Cumulative/term-weighted reports across exams | v1.1 |

### 4.9 Timetable

| ID | Requirement | Scope |
|---|---|---|
| TTB-1 | Define period slots (number, start, end) per school | MVP |
| TTB-2 | Assign subject + teacher to a section for each weekday period | MVP |
| TTB-3 | Detect and refuse teacher double-booking in the same slot | MVP |
| TTB-4 | Weekly grid views by section and by teacher | MVP |
| TTB-5 | Automatic timetable generation | not planned |

### 4.10 Notices & notifications

| ID | Requirement | Scope |
|---|---|---|
| NOT-1 | Compose a notice targeted at roles, classes, or sections | MVP |
| NOT-2 | Publish with a validity window; drafts are not visible | MVP |
| NOT-3 | In-app notification inbox with unread count | MVP |
| NOT-4 | System events (absence, invoice, result published) create notifications | MVP |
| NOT-5 | Delivery channels behind one abstraction, so email/SMS/WhatsApp plug in later | MVP (interface), Phase 13 (providers) |
| NOT-6 | Email delivery | Phase 13 |
| NOT-7 | WhatsApp / SMS delivery | Phase 13, v1.1 |

### 4.11 Dashboard & reports

| ID | Requirement | Scope |
|---|---|---|
| DSH-1 | Every dashboard figure is computed from the database for the caller's school/campus — no hardcoded values anywhere | MVP |
| DSH-2 | Admin: total students, staff, today's attendance %, month's collection, outstanding dues, recent admissions, enrolment by class chart, collection trend chart | MVP |
| DSH-3 | Teacher: today's periods, sections awaiting attendance, pending marks entry | MVP |
| DSH-4 | Accountant: today's collection, month to date, outstanding, top defaulters | MVP |
| DSH-5 | Parent: per-child attendance %, dues, latest published result, recent notices | MVP |
| DSH-6 | Dashboard responds within 500 ms at p95 for a 2,000-student school | MVP |
| DSH-7 | Report hub: student list, attendance summary, fee collection, defaulters, result summary — each exportable to CSV/PDF | MVP (CSV), v1.1 (PDF) |

### 4.12 Settings

| ID | Requirement | Scope |
|---|---|---|
| SET-1 | School profile: name, logo, address, contact, timezone, currency, locale | MVP |
| SET-2 | Manage campuses | MVP |
| SET-3 | Manage academic sessions; switch the current session | MVP |
| SET-4 | Configure grade bands, working days, period slots, numbering prefixes | MVP |
| SET-5 | Manage users, roles, and permissions | MVP |
| SET-6 | Own profile and password change | MVP |

---

## 5. Non-functional requirements

### 5.1 Security (highest priority — this is a commercial SaaS holding minors' data)

| ID | Requirement |
|---|---|
| SEC-1 | Tenant isolation enforced at **four independent layers**: JWT claim, ORM (`@TenantId`), database (RLS), and automated tests. A single-layer bug must not cause a leak. |
| SEC-2 | Every endpoint denies by default; access is granted explicitly. |
| SEC-3 | No secret (DB password, JWT key, API key) in source control. Environment variables only; startup fails loudly if a required secret is absent. |
| SEC-4 | All persistence via JPA/parameterised queries. No string-concatenated SQL. |
| SEC-5 | Bean Validation on every request DTO; reject unknown JSON fields. |
| SEC-6 | IDOR protection: fetching by id always filters by tenant, so a wrong id returns 404, never another school's row. |
| SEC-7 | CORS restricted to configured origins; no wildcard in production. |
| SEC-8 | Security headers: HSTS, X-Content-Type-Options, X-Frame-Options, CSP. |
| SEC-9 | Error responses never leak stack traces, SQL, or internal class names. |
| SEC-10 | Audit log for authentication events, permission changes, and all financial mutations. |
| SEC-11 | Rate limiting on auth endpoints. |
| SEC-12 | Dependency vulnerability scanning in CI. |
| SEC-13 | Personal data minimisation: collect only what a school operationally needs. |

### 5.2 Performance

- p95 API latency under 300 ms for list endpoints, 500 ms for dashboards, at 2,000 students.
- All list endpoints paginated; **no unbounded queries**.
- No N+1 queries on list endpoints — verified by asserting query counts in tests.
- Indexes on every tenant discriminator and every foreign key used in filters.

### 5.3 Reliability & data integrity

- Financial operations are transactional and idempotent where re-runnable.
- Money as `NUMERIC(12,2)` in PostgreSQL and `BigDecimal` in Java. Never `double`.
- Soft delete for business entities; audit columns (`created_at`, `created_by`,
  `updated_at`, `updated_by`) on every table.
- Schema changes exclusively through versioned Flyway migrations. `ddl-auto` is
  `validate` in every environment, never `update`.

### 5.4 Usability

- Responsive from 360 px upward; the attendance and fee-collection screens must be
  genuinely usable on a phone.
- Every destructive action confirms first.
- Every screen has explicit loading, empty, and error states.
- Validation errors appear next to the offending field, not only as a toast.
- Keyboard-navigable forms; the fee counter should be operable without a mouse.

### 5.5 Accessibility

- WCAG 2.1 AA as the target: semantic HTML, labelled inputs, visible focus, 4.5:1 contrast,
  no colour-only status encoding.

### 5.6 Maintainability

- Layering enforced: controller, service, repository. Controllers contain no business logic;
  repositories are never called from controllers.
- DTOs at the API boundary. JPA entities are never serialised to clients.
- Meaningful test coverage on services and security, not a coverage-percentage target.

---

## 6. Worked screen specifications

Three fully-specified examples, establishing the template. The remainder are specified at
the start of the phase that builds them.

### 6.1 Login

| Field | Value |
|---|---|
| **Route** | `/login` |
| **Roles** | Unauthenticated |
| **Purpose** | Authenticate a user and establish a tenant-scoped session |
| **Navigation** | Entry point; unauthenticated users are redirected here |

**Components:** centred card on a branded background; product logo; heading; email input;
password input with show/hide; "Remember me" checkbox; submit button with loading state;
"Forgot password?" link; "Register your school" link; inline error alert.

**Fields and validation**

| Field | Type | Rules | Error message |
|---|---|---|---|
| Email | email | required, valid format, <= 255 | "Enter a valid email address" |
| Password | password | required, >= 1 (length policy applies at set-time, not login) | "Password is required" |

**Actions**

| Action | Result |
|---|---|
| Submit, valid | `POST /api/v1/auth/login`, store tokens, fetch `/auth/me`, redirect by role |
| Submit, invalid credentials | 401, show generic "Invalid email or password" — never reveal which was wrong |
| Submit, suspended school | 403, show "This school account is suspended. Contact support." |
| Rate limited | 429, show "Too many attempts. Try again in N minutes." |

**APIs:** `POST /api/v1/auth/login`, `GET /api/v1/auth/me`
**Entities:** `users`, `schools`, `refresh_tokens`, `login_attempts`

**Role-based redirect:** `SUPER_ADMIN` to `/platform`; `SCHOOL_ADMIN`, `CAMPUS_ADMIN`,
`ACCOUNTANT`, `TEACHER` to `/`; `PARENT`, `STUDENT` to `/portal`.

### 6.2 Admin dashboard

| Field | Value |
|---|---|
| **Route** | `/` |
| **Roles** | `SCHOOL_ADMIN`, `CAMPUS_ADMIN` |
| **Purpose** | Operational snapshot of the school, entirely from live data |

**Components**

1. **KPI row** — four stat cards: Total Students (with active/inactive split), Total Staff,
   Today's Attendance % (with present/absent counts), This Month's Collection (with
   outstanding beneath).
2. **Enrolment by class** — bar chart.
3. **Collection trend** — line chart, last 6 months, collected vs invoiced.
4. **Attendance trend** — line chart, last 30 days.
5. **Recent admissions** — table, last 10, with a link to each profile.
6. **Top defaulters** — table, highest outstanding, with a "Collect" action.
7. **Recent notices** — list.

**Empty states:** a brand-new school sees onboarding prompts ("Add your first class",
"Admit your first student") rather than zeroes and blank charts.

**APIs:** `GET /api/v1/dashboard/admin` (single aggregated call — deliberately one request,
not seven, to keep the first paint fast).

**Constraint (DSH-1):** every number is a query result scoped to the caller's school and
campus. There is no seed, placeholder, or hardcoded figure anywhere in this screen.

### 6.3 Students list

| Field | Value |
|---|---|
| **Route** | `/students` |
| **Roles** | `SCHOOL_ADMIN`, `CAMPUS_ADMIN` (full), `ACCOUNTANT`, `TEACHER` (read) |
| **Purpose** | Find and manage students |
| **Navigation** | Sidebar, People group |

**Components:** page header with title and "Add Student"; filter bar (search box, class,
section, status, campus); results table; pagination; bulk-action bar when rows are selected.

**Table columns:** checkbox · photo + name (link) · admission no. · class–section · gender ·
guardian name + phone · status badge · row actions (view, edit, deactivate).

**Actions**

| Action | Permission | Result |
|---|---|---|
| Add Student | `student:create` | Navigate to `/students/new` |
| Row click / View | `student:read` | Navigate to `/students/:id` |
| Edit | `student:update` | Navigate to `/students/:id/edit` |
| Deactivate | `student:update` | Confirm dialog, then `PATCH .../status` |
| Delete | `student:delete` | Confirm; refused with a clear message if financial history exists |
| Export CSV | `student:read` | Downloads the current filtered set |

**States:** loading skeleton rows · empty (no students at all) with a "Add your first
student" call to action · empty (filters matched nothing) with a "Clear filters" action ·
error with retry.

**APIs:** `GET /api/v1/students?page&size&sort&search&classId&sectionId&status&campusId`

**Relationships:** class/section from Academics; guardian from Guardians; status badge
drives visibility in Attendance and Fees.

---

## 7. Assumptions

Stated explicitly so you can correct any of them before Phase 1 begins.

| # | Assumption | Effect if wrong |
|---|---|---|
| A1 | Primary market is Pakistan/South Asia; currency is configurable per school, defaulting to PKR | Localisation and report formats change |
| A2 | Language is English-only for v1.0; the UI is i18n-ready but not translated | Urdu/RTL support would need to start in Phase 1, not later |
| A3 | Academic session is a single year with terms; not a semester system | Exam and promotion models change |
| A4 | Attendance is daily per student; period-wise is a later addition | Attendance schema would need a period dimension from the start |
| A5 | Accounting in v1.0 is a simple income/expense ledger, **not** double-entry | **CONFIRMED at the start of Phase 10.** Built as a simple ledger; a double-entry posting layer can be added on top later without rewriting billing |
| A6 | Fees are billed monthly by default, with other frequencies supported | Billing period logic changes |
| A7 | One student belongs to one section at a time within a session | Many-to-many enrolment would change the schema |
| A8 | A parent may have several children, possibly across campuses of the same school | Parent-child linking model changes |
| A9 | Online payment is deferred until a merchant account exists | Phase 10 scope grows |
| A10 | Web-first responsive PWA; no native app in v1.0 | A native app adds a whole workstream |
| A11 | We host on a single PostgreSQL instance initially; per-tenant sharding is a later concern | Affects Phase 19 only |
| A12 | Self-service signup is open (with email verification), not sales-gated | Signup flow changes |
| A13 | Product name *Scholara* is a placeholder | Rename before Phase 1 is cheap; after, it is not |

---

## 8. Open questions

Blocking questions are marked. Non-blocking ones have a working default so Phase 1 can
proceed without waiting.

| # | Question | Blocking? | Working default |
|---|---|---|---|
| Q1 | Target market and currency? | No | Pakistan, PKR, configurable |
| Q2 | Double-entry accounting, or simple ledger? | **Phase 10** | Simple ledger |
| Q3 | Grading scheme — percentage, GPA, or letter? | **Phase 11** | Configurable bands, percentage default |
| Q4 | Should a chain's head office see consolidated cross-campus reporting? | **Phase 4** | Yes for `SCHOOL_ADMIN`, no for `CAMPUS_ADMIN` |
| Q5 | Which payment gateway, and is a merchant account available? | **Phase 10** | Manual/counter payments only |
| Q6 | Final product name and brand colours? | **Phase 1** | *Scholara*, indigo primary |
| Q7 | Is biometric/barcode hardware available to test against? | Phase 12+ | Assume not; build manual entry |
| Q8 | Target deployment — AWS, Azure, or a VPS? | **Phase 19** | Containerised, cloud-agnostic |
