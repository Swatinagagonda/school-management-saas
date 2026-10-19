# API Design

**Status:** Draft for approval — Phase 0
**Base URL:** `/api/v1`
**Last updated:** 2026-09-19

---

## 1. Conventions

| Aspect | Rule |
|---|---|
| Style | REST over JSON; resources are plural nouns |
| Versioning | Path-based: `/api/v1/...` |
| Identifiers | **UUIDs in URLs**, never internal `BIGINT` ids |
| Casing | `camelCase` in JSON, `snake_case` in the database |
| Dates | ISO-8601. `2026-09-19` for dates, `2026-09-19T08:30:00Z` for instants |
| Money | JSON string of a decimal (`"1500.00"`) — **never a JSON number**, which is a float and loses precision |
| Auth | `Authorization: Bearer <accessToken>` |
| Tenant | **Never** a parameter. Derived from the token, always |
| Unknown fields | Rejected with 400 |
| Mutating verbs | `POST` create, `PUT` full replace, `PATCH` partial, `DELETE` remove |

### 1.1 The tenant is never in the URL

There is no `/api/v1/schools/{schoolId}/students`. The school comes from the signed token
and nothing else. A client cannot request another school's data because there is no
parameter through which to ask.

This is a deliberate design constraint. The moment a tenant id becomes a request parameter,
every endpoint acquires an authorisation check that someone will eventually forget.

**One exception:** `/api/v1/platform/**`, used by `SUPER_ADMIN`, takes an explicit school
UUID. Those endpoints are separately guarded and fully audited.

### 1.2 HTTP status codes

| Code | Meaning |
|---|---|
| 200 | OK |
| 201 | Created (with a `Location` header) |
| 204 | No content (successful delete) |
| 400 | Malformed request or validation failure |
| 401 | Missing, invalid, or expired token |
| 402 | Plan limit exceeded |
| 403 | Authenticated but not permitted |
| 404 | Not found **or not yours** (deliberately indistinguishable) |
| 409 | Conflict (duplicate, version mismatch) |
| 422 | Valid syntax, but violates a business rule |
| 429 | Rate limited |
| 500 | Internal error (generic message + correlation id) |

**404 versus 403 for cross-tenant access.** Requesting another school's student returns
**404**, not 403. A 403 would confirm the record exists — an information leak. Every
tenant-scoped lookup filters by school first, so a foreign id is simply not found.

---

## 2. Response envelopes

### 2.1 Success — single resource

Returned bare, with no wrapper. Wrappers add ceremony without adding information.

```json
{
  "id": "8f1e...-...",
  "admissionNumber": "ADM-2026-0042",
  "firstName": "Ayesha",
  "lastName": "Khan",
  "status": "ACTIVE"
}
```

### 2.2 Success — collection

```json
{
  "content": [ { "...": "..." } ],
  "page": 0,
  "size": 20,
  "totalElements": 247,
  "totalPages": 13,
  "first": true,
  "last": false,
  "sort": "lastName,asc"
}
```

### 2.3 Error — one shape for the entire API

```json
{
  "timestamp": "2026-09-19T08:30:00Z",
  "status": 400,
  "error": "VALIDATION_FAILED",
  "message": "Request validation failed",
  "path": "/api/v1/students",
  "correlationId": "c1a2b3d4",
  "fieldErrors": [
    { "field": "email",       "message": "Enter a valid email address", "rejectedValue": "not-an-email" },
    { "field": "dateOfBirth", "message": "Date of birth must be in the past" }
  ]
}
```

`fieldErrors` appears only for validation failures. `error` is a stable machine-readable
code the frontend switches on; `message` is human-readable and may change.

**A 500 response contains no stack trace, no SQL, and no class names** — only the generic
message and the `correlationId`, which ties the client's report to the full server-side log.

### 2.4 Error codes

```
VALIDATION_FAILED      INVALID_CREDENTIALS    TOKEN_EXPIRED        TOKEN_INVALID
ACCOUNT_LOCKED         ACCOUNT_SUSPENDED      SCHOOL_SUSPENDED     ACCESS_DENIED
RESOURCE_NOT_FOUND     DUPLICATE_RESOURCE     BUSINESS_RULE_VIOLATION
PLAN_LIMIT_EXCEEDED    RATE_LIMIT_EXCEEDED    CONCURRENT_MODIFICATION
INTERNAL_ERROR
```

---

## 3. Pagination, sorting, filtering

| Parameter | Default | Notes |
|---|---|---|
| `page` | 0 | Zero-based |
| `size` | 20 | **Max 100**, enforced server-side |
| `sort` | per-endpoint | `field,asc` / `field,desc`; repeatable |
| `search` | — | Free text; fields documented per endpoint |

The `size` cap is a security control as much as a performance one: without it, `size=1000000`
is a trivial denial-of-service and a bulk-extraction tool.

Filters are explicit, typed query parameters — never a generic query language, which would
be an injection surface.

---

## 4. Authentication

### `POST /api/v1/auth/register-school`
Public. Creates a tenant and its first admin (TEN-1).

Request:
```json
{
  "schoolName": "Green Valley School",
  "subdomain": "greenvalley",
  "adminFirstName": "Sara",
  "adminLastName": "Ahmed",
  "adminEmail": "sara@greenvalley.edu.pk",
  "password": "••••••••••",
  "planCode": "FREE",
  "timezone": "Asia/Karachi",
  "currency": "PKR"
}
```
`201` with the school and a note that email verification is pending.
`409` if the subdomain or email is taken.

### `POST /api/v1/auth/login`

Request: `{ "email": "...", "password": "..." }`

**One endpoint, two front doors.** The client offers `/login` for staff and `/portal/login`
for parents and students, differing only in wording and artwork. They post the same request
here and render the same reply, including the same refusal, so neither page can be used to
discover whether an address exists or what kind of account it is. The server does not know
or care which page a request came from; a parent who signs in at the staff door is routed to
the portal by the client, because refusing them *by account type* is precisely the leak the
identical error message exists to prevent.

`200`:
```json
{
  "accessToken": "eyJhbGciOi...",
  "refreshToken": "8f3a9c...",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": {
    "id": "...", "email": "...", "firstName": "Sara", "lastName": "Ahmed",
    "roles": ["SCHOOL_ADMIN"],
    "permissions": ["student:create", "student:read", "..."],
    "school": { "id": "...", "name": "Green Valley School", "logoUrl": null,
                "currency": "PKR", "timezone": "Asia/Karachi" },
    "campuses": [ { "id": "...", "name": "Main Campus", "isPrimary": true } ],
    "mustChangePassword": false
  }
}
```

| Failure | Status | Code |
|---|---|---|
| Wrong email **or** wrong password | 401 | `INVALID_CREDENTIALS` |
| Locked after repeated failures | 423 | `ACCOUNT_LOCKED` |
| User deactivated | 403 | `ACCOUNT_SUSPENDED` |
| School suspended | 403 | `SCHOOL_SUSPENDED` |
| Too many attempts | 429 | `RATE_LIMIT_EXCEEDED` |

**One message for both wrong-email and wrong-password.** Distinguishing them turns the login
endpoint into an account-enumeration oracle.

### `POST /api/v1/auth/refresh`
`{ "refreshToken": "..." }` returns a new access token **and a new refresh token**; the old
one is revoked (ADR-005 rotation).

If a **revoked** refresh token is presented, that indicates theft: the entire token family
is revoked and the user must log in again.

### `POST /api/v1/auth/logout`
Revokes the presented refresh token server-side. `204`.

### `GET /api/v1/auth/me`
Returns the same `user` object as login. The frontend calls this on boot to restore session
state without trusting anything cached client-side.

### Also
| Endpoint | Purpose |
|---|---|
| `POST /auth/forgot-password` | Always `204`, even for unknown emails (no enumeration) |
| `POST /auth/reset-password` | `{ token, newPassword }`; single-use |
| `POST /auth/change-password` | `{ currentPassword, newPassword }`; revokes other sessions |
| `POST /auth/verify-email` | `{ token }` |

### 4.1 Access token claims

```json
{
  "sub": "user-uuid",
  "uid": 1042,
  "sid": 42,
  "cid": [7, 8],
  "roles": ["SCHOOL_ADMIN"],
  "iat": 1758268200,
  "exp": 1758269100,
  "iss": "school-management",
  "jti": "..."
}
```

`sid` (school id) is the tenant claim. It is read only after signature verification, and it
is the single source of truth for `TenantContext`.

**Permissions are not in the token.** They would bloat it, and a revoked permission would
stay valid until expiry. Permissions are loaded per request from cache.

---

## 5. Endpoint catalogue

`P` = required permission. Listed by module; full request/response schemas are produced by
springdoc-openapi at `/swagger-ui.html` and are the living contract.

### 5.1 Dashboard
| Method | Path | P | Notes |
|---|---|---|---|
| GET | `/dashboard/admin` | `dashboard:admin` | One aggregated payload (DSH-2) |
| GET | `/dashboard/teacher` | `dashboard:teacher` | DSH-3 |
| GET | `/dashboard/accountant` | `dashboard:finance` | DSH-4 |
| GET | `/dashboard/parent` | — (parent) | DSH-5 |

Example response (admin), every figure computed live:
```json
{
  "students":   { "total": 847, "active": 831, "newThisMonth": 12 },
  "staff":      { "total": 52, "teaching": 41 },
  "attendance": { "date": "2026-09-19", "present": 782, "absent": 49,
                  "percentage": 94.1, "notMarkedSections": 2 },
  "finance":    { "currency": "PKR", "collectedThisMonth": "1842500.00",
                  "invoicedThisMonth": "2210000.00", "outstanding": "612300.00" },
  "enrollmentByClass": [ { "className": "Grade 1", "count": 84 } ],
  "collectionTrend":   [ { "period": "2026-04", "invoiced": "2100000.00",
                           "collected": "1980000.00" } ],
  "attendanceTrend":   [ { "date": "2026-09-18", "percentage": 93.4 } ],
  "recentAdmissions":  [ { "id": "...", "name": "Ali Raza", "class": "Grade 3-A",
                           "admissionDate": "2026-09-17" } ],
  "topDefaulters":     [ { "studentId": "...", "name": "Hina Malik",
                           "outstanding": "45000.00", "oldestDueDate": "2026-06-10" } ]
}
```

### 5.2 Students
| Method | Path | P |
|---|---|---|
| GET | `/students` | `student:read` |
| POST | `/students` | `student:create` |
| GET | `/students/{id}` | `student:read` |
| PUT | `/students/{id}` | `student:update` |
| PATCH | `/students/{id}/status` | `student:update` |
| DELETE | `/students/{id}` | `student:delete` |
| POST | `/students/{id}/photo` | `student:update` |
| GET | `/students/{id}/guardians` | `student:read` |
| POST | `/students/{id}/guardians` | `student:update` |
| DELETE | `/students/{id}/guardians/{gid}` | `student:update` |
| GET | `/students/{id}/attendance` | `attendance:read` |
| GET | `/students/{id}/invoices` | `invoice:read` |
| GET | `/students/{id}/results` | `result:read` |
| POST | `/students/{id}/enrollments` | `student:update` |
| GET | `/students/export` | `student:read` |

`GET /students` parameters: `page`, `size`, `sort`, `search` (name / admission no. / phone),
`classId`, `sectionId`, `sessionId`, `campusId`, `status`, `gender`.

`DELETE` returns `422 BUSINESS_RULE_VIOLATION` when the student has financial history
(STU-7) — the correct action is deactivation, and the message says so.

### 5.3 Staff
`GET|POST /staff` · `GET|PUT|DELETE /staff/{id}` · `PATCH /staff/{id}/status` ·
`GET|POST /staff/{id}/assignments` · `POST /staff/{id}/user-account`
Permissions: `staff:read|create|update|delete`.

### 5.4 Academics — **IMPLEMENTED (Phase 8)**

| Resource | Endpoints | Permission |
|---|---|---|
| Sessions | `GET|POST /academics/sessions`, `GET /academics/sessions/current`, `PUT /academics/sessions/{id}`, `POST /academics/sessions/{id}/set-current` | `academics:read` / `academics:manage` |
| Classes | `GET|POST /academics/classes`, `PUT|DELETE /academics/classes/{id}` | `academics:read` / `academics:manage` |
| Sections | `GET /academics/sections`, `POST /academics/classes/{classId}/sections`, `PUT|DELETE /academics/sections/{id}` | `academics:read` / `academics:manage` |
| Subjects | `GET|POST /academics/subjects`, `PUT|DELETE /academics/subjects/{id}` | `academics:read` / `academics:manage` |
| Curriculum | `GET|POST /academics/classes/{classId}/subjects`, `DELETE /academics/classes/{classId}/subjects/{subjectId}` | `academics:read` / `academics:manage` |

There is no `GET /academics/classes/{id}`: the list returns each class with its sections and
live occupancy already, so a single-class fetch would be a second round trip for data the
client has. `GET /academics/sections/{id}/students` is likewise absent — the register is an
enrolment concern and lives at `GET /enrollments/sections/{sectionId}`.

**Deletion is refused, not cascaded.** A class or section with any enrolment returns 422 with
an explanation; a subject in any curriculum does the same. Attendance, invoices and results
resolve through those rows, so removing them would strand history.

### 5.4a Enrolments — **IMPLEMENTED (Phase 8)**

| Method | Path | Permission |
|---|---|---|
| POST | `/enrollments` | `student:update` |
| POST | `/enrollments/{id}/transfer` | `student:update` |
| PATCH | `/enrollments/{id}/status` | `student:update` |
| GET | `/enrollments/sections/{sectionId}` | `student:read` |
| GET | `/enrollments/students/{studentId}` | `student:read` |
| GET | `/enrollments/students/{studentId}/current` | `student:read` |

Guarded by the **student** permissions, not the academics ones: placing a child is a
student-record action performed by the clerk who admits them.

No request carries a session id. The enrolment always targets the school's current session —
letting a client name the session would put back-dating someone into a closed year one
request away.

A transfer **updates the existing row** rather than closing it and opening another, because
`uq_enrollments_student_session` allows a student only one enrolment per session. The
enrolment id is therefore stable across a transfer, and anything already referencing it stays
attached to the student. The roll number is cleared, since it may be taken in the new section.

Refusals: 422 when the section is full, the student is not active, the enrolment is already
in that section, or the date is in the future; 409 when the roll number is taken.

### 5.4b Teacher assignments — **IMPLEMENTED (Phase 8)**

| Method | Path | Permission |
|---|---|---|
| POST | `/teacher-assignments` | `academics:manage` |
| DELETE | `/teacher-assignments/{id}` | `academics:manage` |
| GET | `/teacher-assignments/sections/{sectionId}` | `academics:read` |
| GET | `/teacher-assignments/teachers/{staffId}` | `staff:read` |

**These rows are an authorisation input.** Phase 9 reads them to decide which registers a
teacher may mark and Phase 11 whose marks they may enter, so writing is gated on
`academics:manage` — a permission the `TEACHER` role does not hold. A teacher who could
create an assignment would have granted themselves access to a section.

Refusals (all 422): the staff member is not active teaching staff; the subject is not in that
class's curriculum; another teacher already holds that subject in that section.

### 5.5 Attendance — **IMPLEMENTED (Phase 9)**

| Method | Path | Permission |
|---|---|---|
| GET | `/attendance/roster?sectionId=&date=` | `attendance:mark` |
| POST | `/attendance/mark` | `attendance:mark` |
| GET | `/attendance/register?sectionId=&from=&to=` | `attendance:read` |
| GET | `/attendance/summary/{studentId}?from=&to=` | `attendance:read` |
| GET | `/attendance/sections?date=` | `attendance:read` |
| GET | `/attendance/settings` | `attendance:read` |
| PUT | `/attendance/settings` | `academics:manage` |
| GET | `/attendance/holidays?from=&to=` | `attendance:read` |
| POST | `/attendance/holidays` | `academics:manage` |
| DELETE | `/attendance/holidays/{id}` | `academics:manage` |

The status endpoint is `/attendance/sections`, not `/attendance/pending-sections` as drafted:
it returns **every** section with a `marked` flag rather than only the outstanding ones, so
the screen can show "14 of 18 taken" instead of a list that silently shrinks. `date` defaults
to today on both it and the roster.

`GET /attendance/roster` returns the student list **with any existing marks already applied**,
so the teacher edits today's state rather than starting blank. An unmarked student has a
`null` status — deliberately not defaulted to `PRESENT`, which would let an untouched register
be submitted as a full house. It also returns `markable`, `blockedReason` and `overridable`,
computed server-side so the UI does not re-implement the calendar rules and drift from them.

`POST /attendance/mark` is idempotent (ATT-3):
```json
{
  "sectionId": "...",
  "date": "2026-09-14",
  "override": false,
  "records": [
    { "studentId": "...", "status": "PRESENT" },
    { "studentId": "...", "status": "ABSENT", "remarks": "Sick" }
  ]
}
```
Re-posting updates in place, guaranteed by `uq_attendance_student_date`. The response reports
`created` and `updated` separately, which is how idempotence is observable from outside: the
same register submitted twice returns all-created then all-updated.

**Refusals.** `422` for a future date, a non-working day, a declared holiday (ATT-5), a
student not enrolled in that section, the same student listed twice, or a section with nobody
enrolled. `403` when the caller is neither the section's class teacher nor assigned to it
(ATT-9), and `403` when a non-administrator requests an override.

**Overrides** need three things at once: the school must have `allowHolidayOverride` enabled,
the request must set `override: true`, and the caller must hold `academics:manage`. A future
date is refused at every permission level — attendance records what happened, and there is no
legitimate reason to record tomorrow.

Statuses are `PRESENT`, `ABSENT`, `LATE`, `HALF_DAY`, `EXCUSED`. Percentages are weighted:
`LATE` counts as a full day, `HALF_DAY` as 0.5, and `EXCUSED` is excluded from both the
numerator and the denominator. They are serialised as JSON **strings**, like every other
decimal in this API.

### 5.6 Fees — **IMPLEMENTED (Phase 10)**

| Method | Path | Permission |
|---|---|---|
| GET | `/fees/heads` | `invoice:read` |
| POST·PUT·DELETE | `/fees/heads`, `/fees/heads/{id}` | `fee:manage` |
| GET | `/fees/structures` | `invoice:read` |
| POST·PUT·DELETE | `/fees/structures`, `/fees/structures/{id}` | `fee:manage` |
| GET | `/fees/concessions/students/{studentId}` | `invoice:read` |
| POST·DELETE | `/fees/concessions`, `/fees/concessions/{id}` | `fee:waive` |
| POST | `/fees/invoices/generate` | `fee:generate` |
| GET | `/fees/invoices`, `/fees/invoices/{id}`, `/fees/invoices/students/{id}` | `invoice:read` |
| POST | `/fees/invoices/{id}/void` | `invoice:void` |
| POST | `/fees/invoices/refresh-overdue` | `fee:manage` |
| POST | `/finance/payments` | `fee:collect` |
| POST | `/finance/payments/{id}/reverse` | `fee:reverse` |
| GET | `/finance/payments`, `/finance/payments/{id}`, `/finance/payments/students/{id}` | `invoice:read` |
| GET·POST·PUT·DELETE | `/finance/expenses` | `expense:manage` |
| GET | `/finance/defaulters`, `/finance/summary` | `report:financial` |

**Every monetary amount is a JSON string with exactly two decimals** — `"5000.00"`, never
`5000.0`. A JSON number is parsed as a double by most clients, losing precisely the accuracy
`BigDecimal` and `NUMERIC(12,2)` exist to preserve. The fixed scale is part of the contract:
`0` and `0.00` must never both appear in the same field.

`POST /fees/invoices/generate` is idempotent (FEE-5). Re-running a period returns
`generated: 0` with `skippedAlreadyInvoiced` equal to the cohort size, so an operator can see
that nothing was double-billed rather than having to guess.

`POST /finance/payments` with an empty `allocations` array settles the student's **oldest
outstanding invoices first**, which is what a clerk taking a round sum means. Supplying
allocations explicitly requires them to sum to the payment exactly; a mismatch is refused
rather than silently creating or destroying money inside the ledger. Overpayment is refused
outright — a parent wallet is FEE-17, deferred to v1.2, and holding the surplus silently would
be a poor stand-in.

`POST /finance/payments/{id}/reverse` creates a **compensating entry** (FEE-12): a new receipt
with the negative amount and mirror-image allocations. Nothing is deleted, the original is
marked `REVERSED`, and both rows stay visible — the parent is holding a printed receipt.

**Refusals.** `422` for overpayment, mismatched allocations, an allocation exceeding an
invoice balance, a cheque or transfer without a reference number, a future payment date, a
duplicate fee head in a structure, a percentage concession above 100, reversing twice, and
voiding an invoice that has payments against it. `403` when an ACCOUNTANT attempts a reversal
or a void.

### 5.6a Fees — original draft
| Method | Path | P |
|---|---|---|
| GET/POST | `/fees/heads` | `fee:manage` |
| GET/POST | `/fees/structures` | `fee:manage` |
| GET/PUT/DELETE | `/fees/structures/{id}` | `fee:manage` |
| GET/POST | `/fees/concessions` | `fee:waive` |
| POST | `/fees/invoices/generate` | `fee:generate` |
| GET | `/fees/invoices` | `invoice:read` |
| GET | `/fees/invoices/{id}` | `invoice:read` |
| POST | `/fees/invoices/{id}/void` | `invoice:void` |
| GET | `/fees/invoices/{id}/voucher` | `invoice:read` |
| POST | `/fees/payments` | `fee:collect` |
| GET | `/fees/payments` | `fee:collect` |
| GET | `/fees/payments/{id}/receipt` | `fee:collect` |
| POST | `/fees/payments/{id}/reverse` | `fee:reverse` |
| GET | `/fees/outstanding/{studentId}` | `fee:collect` |
| GET | `/fees/defaulters` | `report:financial` |
| GET/POST | `/fees/expenses` | `expense:manage` |

`POST /fees/invoices/generate`:
```json
{ "sessionId": "...", "billingPeriod": "2026-09", "classIds": ["..."], "dueDate": "2026-09-10" }
```
Returns a summary rather than the invoices:
```json
{ "generated": 812, "skippedExisting": 35, "failed": 0, "totalAmount": "2210000.00" }
```
`skippedExisting` is the visible face of FEE-5 — re-running is safe and says so.

`POST /fees/payments` — the fee counter's hot path:
```json
{
  "studentId": "...",
  "amount": "15000.00",
  "method": "CASH",
  "paymentDate": "2026-09-19",
  "allocations": [
    { "invoiceId": "...", "amount": "12000.00" },
    { "invoiceId": "...", "amount": "3000.00" }
  ]
}
```
If `allocations` is omitted, the server allocates oldest-invoice-first. The service asserts,
inside the transaction, that allocations sum exactly to `amount`, that no invoice is
over-allocated, and that every invoice belongs to that student and this school.
`201` returns the payment with its receipt number and the updated invoice balances.

### 5.7 Exams and results — **IMPLEMENTED (Phase 11)**

| Method | Path | Permission |
|---|---|---|
| GET | `/exams`, `/exams/{id}` | `result:read` |
| POST·PUT | `/exams`, `/exams/{id}` | `exam:manage` |
| PATCH | `/exams/{id}/status` | `exam:manage` |
| POST | `/exams/{id}/publish` | `marks:publish` |
| DELETE | `/exams/{id}` | `exam:manage` |
| GET | `/exams/{id}/schedules` | `result:read` |
| POST | `/exams/{id}/schedules` | `exam:manage` |
| DELETE | `/exams/schedules/{scheduleId}` | `exam:manage` |
| GET | `/exams/grade-bands` | `result:read` |
| POST·PUT·DELETE | `/exams/grade-bands`, `/exams/grade-bands/{id}` | `exam:manage` |
| GET | `/results/marks-sheet?scheduleId=&sectionId=` | `marks:enter` |
| POST | `/results/marks?sectionId=` | `marks:enter` |
| GET | `/results/exams/{examId}/sections/{sectionId}` | `result:read` |
| GET | `/results/exams/{examId}/students/{studentId}` | `result:read` |

`GET /results/marks-sheet` returns the grid **pre-filled with existing marks**, so a teacher
correcting one entry sees the rest as they already are. An unmarked student has a `null` mark
and `absent: false` — deliberately not defaulted to `"0"`, which would be indistinguishable
from a real score of nothing. It also returns `editable` and `lockedReason`, computed
server-side so the UI does not re-implement the publish rule.

`POST /results/marks` saves a whole grid in one transaction and is idempotent: re-saving
returns `created: 0` with `updated` equal to the row count.

**`marks:enter` is not sufficient on its own.** Every teacher holds it, so `MarksAuthorizer`
additionally requires the exact (staff, section, subject, session) assignment. This is
stricter than attendance's rule — being the section's class teacher grants nothing here,
because marks are subject expertise rather than a register the form tutor owns.

`POST /exams/{id}/publish` is the gate for EXM-8 and is **one-way**. Before it, results are
staff-only; after it, marks are read-only, the exam cannot be edited or deleted, and results
are visible to families. It is behind `marks:publish`, and `PATCH /exams/{id}/status` refuses
`PUBLISHED` so the permission cannot be sidestepped.

**Amounts and marks are JSON strings** with their stored scale, for the same reason money is:
a JSON number would be parsed as a double.

**Refusals.** `422` for a mark outside `0..maxMarks`, a row carrying both a mark and absence,
a blank row that is neither, the same student twice, a duplicate paper, a subject outside the
class's curriculum, overlapping grade bands, publishing with no papers or no marks, and any
edit to a published exam. `403` when a teacher is not assigned that subject in that section.
`404` when an unpublished exam is requested by someone without `result:read` — deliberately
not `403`, since confirming it exists tells a parent results are coming.

### 5.7a Exams — original draft
`GET|POST /exams` · `GET|PUT /exams/{id}` · `POST /exams/{id}/publish` ·
`GET|POST /exams/{id}/schedules` · `GET /exams/{id}/marks-sheet?classId=&subjectId=` ·
`POST /exams/{id}/marks` (bulk grid save) · `GET /exams/{id}/results?classId=&sectionId=` ·
`GET /students/{id}/results?examId=`

`POST /exams/{id}/publish` is the gate for EXM-8: before it, results are invisible to
parents and students; after it, they are read-only and a notification goes out.

### 5.8 Timetable — **BUILT (Phase 13)**

`GET|POST /timetable/period-slots` · `PUT|DELETE /timetable/period-slots/{id}` ·
`GET /timetable?sectionId=` · `GET /timetable/teacher/{staffId}` ·
`POST /timetable/entries` · `PUT|DELETE /timetable/entries/{id}`

No `sessionId` parameter: an entry always belongs to the school's current session, for the
same reason enrolment, invoicing and exams do. Letting a client name the session would put
editing a closed year one request away.

Both grid endpoints return the **axes and a flat list**, not a pivoted array:

```json
{
  "scope": "SECTION",
  "scopeName": "Grade 5 - A",
  "sessionName": "2026-2027",
  "workingDays": [1, 2, 3, 4, 5, 6],
  "slots": [ { "displayName": "Period 1", "startTime": "08:00:00", "breakSlot": false } ],
  "entries": [ { "dayOfWeek": 1, "periodSlotId": "...", "subjectName": "Mathematics",
                 "staffName": "Ada Teacher", "room": "12" } ],
  "unstaffed": 1
}
```

The flat list is what the data is; the grid is a way of looking at it. The section view lays
periods down and days across, and the phone layout groups by day — the same payload, two
shapes. `workingDays` comes from attendance settings, so a Friday-Saturday weekend is
rendered correctly rather than assumed away.

A double-booking attempt returns `409 DUPLICATE_RESOURCE` naming the conflict (TTB-3):
*"Ada Teacher is already teaching Grade 5 - A (Mathematics) on MONDAY at Period 2"*. A section
already booked in that slot returns `409` too. `422 BUSINESS_RULE_VIOLATION` covers the rest:
a break slot, a non-working day, a subject outside the class curriculum, a teacher who is not
assigned that subject for that section, a period whose times overlap another, and deleting a
period that lessons still use.

`staffId` may be null — a school often schedules the subject before deciding who teaches it,
and `unstaffed` counts those so a UI can say so.

### 5.8a Timetable — original draft
`GET|POST /timetable/period-slots` · `GET /timetable?sectionId=&sessionId=` ·
`GET /timetable/teacher/{staffId}` · `POST|PUT|DELETE /timetable/entries[/{id}]`

### 5.9 Communication — **BUILT (Phase 12)**

`GET /notices/board` · `GET|POST /notices` · `GET|PUT|DELETE /notices/{id}` ·
`POST /notices/{id}/publish` · `POST /notices/{id}/archive` ·
`GET /notifications` · `GET /notifications/unread-count` ·
`PATCH /notifications/{id}/read` · `POST /notifications/read-all` ·
`GET /notifications/channels`

`GET /notices/board` is separate from `GET /notices` and the split is NOT-2 taken literally.
The board is behind `notice:read` and returns only what is published **and** inside its
validity window. The list is behind `notice:manage` and is the only way to see a draft at
all — "drafts are not visible" has to mean the server does not serve them, not that the UI
hides them.

`POST /notices/{id}/publish` returns the fan-out result, not a bare 200:

```json
{
  "notice": { "...": "..." },
  "recipients": 0,
  "channels": {},
  "deliveryNote": "Parent and student accounts do not exist yet, so nobody received an
                   in-app copy. The notice is published and will reach them when the
                   portal is enabled."
}
```

"Published" and "reached somebody" are different facts, and a school has to be able to tell
them apart. Audiences of parents or students currently resolve to nobody (ADR-010); the
response says so and the UI shows `deliveryNote` verbatim.

Publication is one-way. Editing, deleting or re-publishing a published notice each return
`422 BUSINESS_RULE_VIOLATION`; `POST /notices/{id}/archive` is how a notice is withdrawn, and
it leaves copies already delivered untouched. Publishing a notice whose window has already
closed is also `422` — it would fill every inbox with something the board will never show.

The `/notifications` endpoints carry **no permission**, only `isAuthenticated()`. Your own
inbox is not a capability somebody grants you, and requiring a permission would let a school
configure a role that cannot read its own notifications. Another user's notification returns
`404`, not `403`, for the usual reason: `403` would confirm it exists.

`GET /notifications/channels` reports which channels can actually deliver, so the "in-app
only" banner is served rather than hard-coded and stops appearing by itself once an adapter
is registered.

### 5.9a Communication — original draft
`GET|POST /notices` · `GET|PUT|DELETE /notices/{id}` · `POST /notices/{id}/publish` ·
`GET /notifications` · `GET /notifications/unread-count` ·
`PATCH /notifications/{id}/read` · `POST /notifications/read-all`

### 5.10 Reports — **BUILT (Phase 14)**

`GET /reports` (catalogue) · `GET /reports/{id}` (run) · `GET /reports/{id}/export` (CSV)

Five reports, reached through three endpoints rather than eleven: `students`,
`attendance-summary`, `fee-collection`, `defaulters`, `result-summary`.

**CSV is a separate path, not a `format` parameter.** The original draft had
`format=json|csv` on each report. They are not two renderings of one response: the JSON form
is capped at 1,000 rows and the CSV form streams without limit, and they differ in status
codes, headers and caching. One endpoint returning either would have had to describe both in
a single contract.

**The catalogue is the contract.** `GET /reports` returns each report's id, name, category,
required permission and the parameters it takes, each with a `kind` — `DATE`, `CLASS`,
`SECTION`, `EXAM`, `STUDENT_STATUS`. The hub builds its form from that, so there is no
per-report form to drift out of step with the endpoint, and a report added later needs no
frontend change. Kinds name a domain concept rather than a widget: `CLASS` means "choose a
class", leaving the client to decide it is a select populated from academics.

**Permissions are per report, not per endpoint.** `report:academic` covers the student list,
attendance summary and result summary; `report:financial` covers fee collection and
defaulters. One endpoint serves both families, so `@PreAuthorize` could only have expressed
the union — letting an accountant read an academic report — or the intersection, locking
everyone out. The service checks the permission the requested report declares, and the
catalogue only lists what the caller may actually run. `GET /reports` itself requires either.

`404` for an unknown report id and `403` for one the caller may not run: the catalogue is
published, so which reports exist is not a secret worth hiding behind a misleading status.
`422` covers a missing or unparseable parameter, naming it — *"from must be a date in
YYYY-MM-DD form, not '01-04-2026'"* — and a backwards date range, which would otherwise
return zero rows and read as "no payments that month" rather than as the typo it is.

Every response echoes `appliedParameters`, including defaults the report filled in, so a
figure headed "as of 2026-09-22" can be filed without re-deriving what it covered.

The export sets `Content-Disposition: attachment` with a dated filename and `Cache-Control:
no-store`, and its body begins with a UTF-8 BOM so Excel does not read a name in Urdu or
Arabic script as the local code page.

### 5.10a Reports — original draft
`GET /reports` (catalogue) · `GET /reports/students` · `GET /reports/attendance-summary` ·
`GET /reports/fee-collection` · `GET /reports/defaulters` · `GET /reports/result-summary`
Each accepts `format=json|csv` (`pdf` in v1.1).

### 5.11 Settings
`GET|PUT /settings/school` · `GET|POST|DELETE /settings/school/logo` ·
`GET|POST /settings/campuses` · `GET|PUT|DELETE /settings/campuses/{id}` ·
`GET|POST /settings/users` · `GET|PUT /settings/users/{id}` ·
`PATCH /settings/users/{id}/status` · `POST /settings/users/{id}/reset-password` ·
`GET|POST /settings/roles` · `GET|PUT|DELETE /settings/roles/{id}` ·
`GET /settings/permissions` · `GET|PUT /settings/grade-bands` ·
`GET|PUT /settings/numbering` · `GET|PUT /profile` · `GET /audit-log`

### 5.12 Parent / student portal — **IMPLEMENTED**

> This section previously said "DEFERRED -- not in the current build". That stopped being
> true once the portal shipped, and the note is corrected here rather than left to mislead.

Separate paths, because the authorisation model differs fundamentally: these endpoints
resolve the subject from the token rather than from a parameter.

| Method | Path | Permission |
|---|---|---|
| GET | `/portal/dashboard`, `/portal/notices` | `portal:parent` or `portal:student` |
| GET | `/portal/children`, `/portal/children/{childId}` | `portal:parent` |
| GET | `/portal/children/{childId}/photo` | `portal:parent` |
| GET | `/portal/children/{childId}/attendance`, `/results`, `/results/{examId}`, `/timetable` | `portal:parent` |
| GET | `/portal/children/{childId}/invoices`, `/payments` | `portal:parent` **and** `portal:fees` |
| GET | `/portal/me`, `/portal/me/photo` | `portal:student` |
| GET | `/portal/me/attendance`, `/results`, `/results/{examId}`, `/timetable` | `portal:student` |

Every `{childId}` is verified against the caller's linked children. A parent requesting
another family's child, a child since removed, or another school's child gets `404` --
the same answer in every case, so the response cannot be used to probe who exists.

**Fees are a separate permission from the portal itself.** A school that does not want
balances visible to families grants `portal:parent` without `portal:fees`, and the invoice
and payment routes disappear rather than returning an empty list.

#### Photos

`GET /me/photo` returns the **signed-in person's own** photo -- their staff photo, or a
student's own. There is no id parameter, so it cannot be pointed at anyone else. `404` when
there is none, which is the ordinary answer for a parent and is not treated as an error by
the client.

Photo addresses are **versioned**: `?v=` carries the storage key's version segment, so a
replaced photo is never served from cache, and a person without one has `photoUrl: null`
rather than a path that 404s. Portal responses return the portal's own route
(`/portal/me/photo` or `/portal/children/{childId}/photo`), never the storage key.

`AuthenticatedUserResponse` carries `schoolLogoUrl` for the same reason -- the shell and
portal headers render the school's mark from the signed-in user, so it updates the moment
the logo is replaced.

### 5.12a Public landing page

`POST /public/demo-requests` — the landing page's book-a-demo form. No sign-in.

**A POST with a body, never a GET with query parameters.** The form carries a name, a phone
number and an email; in a URL those reach browser history, server logs and every proxy in
between. The reply is a fixed thank-you and echoes none of them, so a logged response body is
not a copy of the form.

Validated (all fields required, a real email, 7–15 digits of phone) and **rate limited to 5 a
minute per address**. The consent tick is `@AssertTrue`, not `@NotNull`: an unticked box is
a present value and it is not consent. A refused form writes nothing.

`429` when rate limited — which it genuinely answers now. It had been `500`, because
`ResponseStatusException` has no handler and fell to the catch-all; `TooManyRequestsException`
uses the long-declared `RATE_LIMIT_EXCEEDED` code instead, and the pay endpoints were fixed
with it.

The four landing cards add `?as=principal|staff|parent|student` to `/login` and
`/portal/login`. **The server never sees it.** It selects a heading and a colour in the
client; the request, the check and the refusal are identical whichever card was used, so no
card can be used to learn whether an address exists or what role it holds.

### 5.13 Platform (SUPER_ADMIN only)
`GET /platform/schools` · `GET /platform/schools/{id}` ·
`PATCH /platform/schools/{id}/status` · `PATCH /platform/schools/{id}/plan` ·
`GET /platform/metrics` · `POST /platform/support-access` (time-boxed, audited — see
`PRODUCT_REQUIREMENTS.md` 3.3)

---

## 6. Security rules applied to every endpoint

1. **Deny by default.** The security configuration permits only `/auth/**` and health checks
   anonymously. Everything else requires authentication, and each handler declares its
   permission with `@PreAuthorize`.
2. **The tenant comes from the token.** Never from a header, query parameter, or body.
3. **Tenant-scoped lookups.** Repository methods take the tenant implicitly via `@TenantId`;
   a foreign id yields empty, which becomes `404`.
4. **Ownership checks beyond the tenant.** Teachers are additionally checked against
   `teacher_assignments`; parents against `student_guardian`.
5. **No entity serialisation.** DTOs only.
6. **Unknown JSON fields rejected**, preventing mass assignment.
7. **Rate limits** on `/auth/login`, `/auth/forgot-password`, and `/auth/register-school`.
8. **Financial mutations are audited** with actor, before/after values, and IP.

---

## 7. Frontend integration

A single Axios instance with three interceptors:

1. **Request** — attach `Authorization` if a token is held.
2. **Response, 401** — attempt one refresh, replay the original request, and queue any
   concurrent requests so a burst of 401s produces exactly one refresh call. If refresh
   fails, clear state and redirect to login.
3. **Response, error** — normalise the error envelope into a typed `ApiError` so every
   screen handles failures the same way.

Tokens are held in memory, with the refresh token in an `httpOnly` cookie once we are on a
single origin behind the reverse proxy (Phase 17). Access tokens are never written to
`localStorage` in production — that is the difference between an XSS bug and an XSS breach.

TanStack Query owns caching and invalidation. A mutation invalidates the affected query keys
so lists and dashboards refresh without manual refetch plumbing.

---

## 8. Documentation and contract testing

- springdoc-openapi serves Swagger UI at `/swagger-ui.html` in `local` only — **disabled in
  production**, where it would be a free map of the attack surface.
- The OpenAPI JSON is exported to `docs/openapi.json` in CI, so contract changes are visible
  in diffs.
- A Postman collection is generated from that spec and kept in `docs/postman/`.
- Controller tests exercise the documented status codes, including the failure paths — a
  documented `403` that is actually a `500` is a bug, and the test says so.
