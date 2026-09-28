# Database Design

**Status:** Draft for approval — Phase 0
**Engine:** PostgreSQL 18
**Last updated:** 2026-09-19

---

## 1. Conventions

| Aspect | Rule |
|---|---|
| Naming | `snake_case`; tables plural (`students`), join tables singular-pair (`student_guardian`) |
| Primary key | `id BIGINT GENERATED ALWAYS AS IDENTITY` |
| Public identifier | `uuid UUID NOT NULL DEFAULT gen_random_uuid() UNIQUE` on externally-referenced tables — see 1.1 |
| Tenant key | `school_id BIGINT NOT NULL REFERENCES schools(id)` on every business table |
| Campus key | `campus_id BIGINT REFERENCES campuses(id)` where the record belongs to one campus |
| Money | `NUMERIC(12,2)` — never `float`/`double`/`real` |
| Dates | `DATE` for calendar dates, `TIMESTAMPTZ` for instants. Never naive timestamps |
| Booleans | `BOOLEAN NOT NULL DEFAULT ...` — never nullable |
| Enums | `VARCHAR` + `CHECK` constraint, not PostgreSQL `ENUM` (altering a PG enum is painful) |
| Audit | `created_at`, `created_by`, `updated_at`, `updated_by`, `version` on every business table |
| Soft delete | `deleted_at TIMESTAMPTZ NULL` plus partial indexes excluding deleted rows |
| Migrations | Flyway, `V<n>__description.sql`, forward-only, never edited after being applied |

### 1.1 Two identifiers, deliberately

Internal `BIGINT` ids are compact and index well. But exposing sequential ids in URLs invites
enumeration (`/students/1`, `/students/2`, ...). So externally-addressable entities also
carry a `uuid`, and **the API exposes only the UUID**. Tenant filtering already makes
enumeration useless, but defence in depth is the theme of this design.

### 1.2 Why `VARCHAR` + `CHECK` instead of native enums

Adding a value to a PostgreSQL `ENUM` cannot run inside a transaction in older versions and
removing a value is effectively impossible. A `CHECK` constraint is altered with an ordinary
migration. Hibernate maps both identically with `@Enumerated(EnumType.STRING)`.

---

## 2. Tenant isolation at the database layer

Every business table gets this treatment.

```sql
-- 1. The discriminator
ALTER TABLE students ADD COLUMN school_id BIGINT NOT NULL REFERENCES schools(id);

-- 2. Index it (it appears in EVERY query, so this is not optional)
CREATE INDEX idx_students_school ON students(school_id);

-- 3. Enable Row-Level Security
ALTER TABLE students ENABLE ROW LEVEL SECURITY;
ALTER TABLE students FORCE ROW LEVEL SECURITY;   -- applies to the table owner too

-- 4. The policy
CREATE POLICY tenant_isolation ON students
  USING      (school_id = current_setting('app.current_school')::BIGINT)
  WITH CHECK (school_id = current_setting('app.current_school')::BIGINT);
```

`USING` filters reads, `UPDATE`, and `DELETE`. `WITH CHECK` filters `INSERT` and `UPDATE`,
so a school cannot write a row belonging to another school either.

The application sets the variable per transaction:

```sql
SET LOCAL app.current_school = '42';
```

`SET LOCAL` is transaction-scoped, so it cannot leak to the next request that borrows the
same pooled connection. This detail matters — a plain `SET` would be a serious bug.

`FORCE ROW LEVEL SECURITY` is important: without it, the table owner (which our application
user often is) bypasses policies entirely.

**Result:** `SELECT * FROM students` with no `WHERE` clause returns only the current
tenant's rows. Isolation does not depend on application code being correct.

Migrations run as a separate role with `BYPASSRLS`. Platform tables (`schools`, `plans`)
have no policy — they are not tenant-scoped.

---

## 3. Entity relationship overview

```
                         schools (TENANT ROOT)
                            |
        +-------------------+--------------------+
        |                   |                    |
    campuses          academic_sessions        users
        |                   |                    |
        |                   |              user_roles -- roles -- role_permissions -- permissions
        |                   |
        +--------+----------+
                 |
            school_classes
                 |
        +--------+--------+
        |                 |
    sections          class_subjects -- subjects
        |                 |
        |                 +-- teacher_assignments -- staff
        |
      enrollments ----- students ----- student_guardian ----- guardians
        |                  |
        |                  +-- attendance_records
        |                  +-- invoices -- invoice_items -- fee_heads
        |                  |      |
        |                  |   payment_allocations -- payments
        |                  +-- student_concessions
        |                  +-- exam_results -- exam_schedules -- exams
        |
      timetable_entries
      notices / notifications
      audit_log
```

---

## 4. Platform tables (not tenant-scoped)

### `plans`
| Column | Type | Notes |
|---|---|---|
| id | BIGINT PK | |
| code | VARCHAR(30) UNIQUE | `FREE`, `STARTER`, `STANDARD`, `PREMIUM` |
| name | VARCHAR(60) | |
| price_minor | BIGINT | Price in minor units (paisa/cents) — integers, no rounding error |
| currency | CHAR(3) | ISO 4217 |
| max_students | INT NULL | NULL = unlimited |
| max_campuses | INT NOT NULL | |
| features | JSONB | Feature flags |
| is_active | BOOLEAN | |

### `schools` — the tenant root
| Column | Type | Notes |
|---|---|---|
| id | BIGINT PK | The tenant discriminator everywhere else |
| uuid | UUID UNIQUE | |
| name | VARCHAR(150) NOT NULL | |
| code | VARCHAR(20) UNIQUE NOT NULL | Short immutable code, used in document numbering |
| subdomain | VARCHAR(63) UNIQUE NOT NULL | DNS-safe slug |
| plan_id | BIGINT FK -> plans | |
| status | VARCHAR(20) | `TRIAL`, `ACTIVE`, `PAST_DUE`, `SUSPENDED`, `CANCELLED` |
| trial_ends_at | TIMESTAMPTZ NULL | |
| email, phone, address | | Contact |
| logo_url | VARCHAR(500) NULL | |
| timezone | VARCHAR(50) | Default `Asia/Karachi` |
| currency | CHAR(3) | Default `PKR` |
| locale | VARCHAR(10) | Default `en` |
| settings | JSONB | Grade bands, working days, numbering prefixes |
| created_at / updated_at | TIMESTAMPTZ | |

Indexes: `subdomain`, `code`, `status`.

### `audit_log`
Carries `school_id` but is **append-only**: no `UPDATE` or `DELETE` grant to the application
role. Columns: `id`, `school_id`, `user_id`, `action`, `entity_type`, `entity_id`,
`old_value JSONB`, `new_value JSONB`, `ip_address INET`, `user_agent`, `created_at`.
Indexed on `(school_id, created_at DESC)` and `(entity_type, entity_id)`.

---

## 5. Tenant tables

All of the following carry `school_id`, the audit columns, and an RLS policy. Only the
distinguishing columns are listed.

### 5.1 Structure

**`campuses`** — `name`, `code`, `address`, `phone`, `is_primary`, `is_active`.
Unique: `(school_id, code)`.

**`academic_sessions`** — `name` ("2026-2027"), `start_date`, `end_date`, `is_current`.
Unique: `(school_id, name)`.
Constraint: `end_date > start_date`.
**Partial unique index** enforcing exactly one current session per school:
```sql
CREATE UNIQUE INDEX uq_one_current_session
  ON academic_sessions(school_id) WHERE is_current;
```
This is the kind of rule people usually try to enforce in application code and get wrong
under concurrency. The database enforces it absolutely.

**`school_classes`** — `name` ("Grade 5"), `numeric_level` (for ordering and promotion),
`display_order`. Unique: `(school_id, campus_id, name)`.

**`sections`** — `class_id`, `name` ("A"), `capacity`, `class_teacher_id -> staff`.
Unique: `(school_id, class_id, name)`.

**`subjects`** — `name`, `code`, `type` (`CORE`/`ELECTIVE`/`ACTIVITY`).
Unique: `(school_id, code)`.

**`class_subjects`** — `class_id`, `subject_id`, `session_id`, `max_marks`,
`passing_marks`, `is_elective`. Unique: `(school_id, class_id, subject_id, session_id)`.

### 5.2 Identity and access

**`users`**
| Column | Type | Notes |
|---|---|---|
| uuid | UUID UNIQUE | |
| school_id | BIGINT NULL | **NULL only for SUPER_ADMIN** |
| email | VARCHAR(255) NOT NULL | |
| password_hash | VARCHAR(100) NOT NULL | BCrypt. Never selected into a DTO |
| first_name, last_name, phone | | |
| status | VARCHAR(20) | `PENDING`, `ACTIVE`, `SUSPENDED`, `LOCKED` |
| email_verified_at | TIMESTAMPTZ NULL | |
| last_login_at | TIMESTAMPTZ NULL | |
| failed_login_attempts | INT DEFAULT 0 | |
| locked_until | TIMESTAMPTZ NULL | |
| must_change_password | BOOLEAN DEFAULT FALSE | |

Unique: `(school_id, email)` — the same person may legitimately hold accounts at two
schools. Since `school_id` is nullable for super admins, a second partial unique index
covers `email WHERE school_id IS NULL`.

**`roles`** — `name`, `code`, `is_system` (system roles cannot be deleted), `description`.
Unique: `(school_id, code)`.

**`permissions`** — global, not tenant-scoped. `code` (`student:create`), `resource`,
`action`, `description`.

**`role_permissions`** — `(role_id, permission_id)` composite PK.

**`user_roles`** — `user_id`, `role_id`, `campus_id NULL` (NULL = all campuses).
Unique: `(user_id, role_id, campus_id)`.

**`refresh_tokens`** — `user_id`, `token_hash` (SHA-256 — **the raw token is never stored**),
`expires_at`, `revoked_at`, `replaced_by_id` (rotation chain), `ip_address`, `user_agent`.
Index on `token_hash`.

**`password_reset_tokens`** — `user_id`, `token_hash`, `expires_at`, `used_at`. Single-use.

### 5.3 People

**`students`**
| Column | Type | Notes |
|---|---|---|
| uuid | UUID UNIQUE | Exposed in the API |
| admission_number | VARCHAR(30) NOT NULL | Unique per school |
| first_name, last_name | VARCHAR(80) NOT NULL | |
| date_of_birth | DATE NOT NULL | CHECK: in the past |
| gender | VARCHAR(10) | CHECK in (`MALE`,`FEMALE`,`OTHER`) |
| blood_group, nationality, religion | | Optional |
| photo_url | VARCHAR(500) NULL | |
| address, city, phone, email | | Contact |
| admission_date | DATE NOT NULL | |
| status | VARCHAR(20) | `ACTIVE`, `INACTIVE`, `GRADUATED`, `TRANSFERRED`, `WITHDRAWN` |
| campus_id | BIGINT FK | |

Unique: `(school_id, admission_number)`.
Indexes: `(school_id, status)`; a trigram index on name for search;
`(school_id, campus_id, status)`.

**`guardians`** — `first_name`, `last_name`, `relationship`, `phone` (NOT NULL — the primary
communication channel), `alternate_phone`, `email`, `occupation`, `cnic_or_id`, `address`,
`user_id NULL` (set when the parent has a login).
Index: `(school_id, phone)`.

**`student_guardian`** — `student_id`, `guardian_id`, `relationship`, `is_primary`,
`is_emergency_contact`, `can_pickup`.
Composite PK `(student_id, guardian_id)`.
Partial unique index: exactly one primary guardian per student.

**`enrollments`** (V8) — `student_id`, `session_id`, `class_id`, `section_id`, `roll_number`,
`enrolled_on`, `status` (`ENROLLED`/`TRANSFERRED_OUT`/`COMPLETED`/`WITHDRAWN`).
Unique: `(school_id, student_id, session_id)` — one section per student per session (A7).
Partial unique index on `(school_id, section_id, session_id, roll_number)`
`WHERE roll_number IS NOT NULL`, so roll numbers are unique within a section but optional.
Indexes: `(section_id, session_id)`, `(class_id, session_id)`, `(student_id)`.
FKs to `school_classes` and `sections` are `ON DELETE RESTRICT`: a class or section with
students cannot be removed out from under its history.

`roll_number` lives here, not on `students`. A roll number is a position in a particular
register for a particular year, not a property of the child — it changes when they move
section and is meaningless outside a session.

`class_id` is **deliberately denormalised** — a section already knows its class. "How many
students in Grade 5?" is a common question, and answering it through a join on every
attendance and fee query is wasted work. `Enrollment.moveTo()` updates both columns together
so they cannot drift apart.

**`staff`** — `employee_number` (unique per school), name fields, `date_of_birth`, `gender`,
`phone`, `email`, `photo_url`, `designation`, `department`, `type` (`TEACHING`/
`NON_TEACHING`/`ADMIN`), `joining_date`, `qualification`, `experience_years`,
`basic_salary NUMERIC(12,2)`, `status`, `user_id NULL`, `campus_id`.

**`teacher_assignments`** (V8) — `staff_id`, `section_id`, `subject_id`, `session_id`.
Unique: `(school_id, staff_id, section_id, subject_id, session_id)`, plus
`uq_teacher_assignment_subject_slot` on `(school_id, section_id, subject_id, session_id)` —
at most **one** teacher owns a given subject in a given section, so two people can never hold
the same marks.
This table answers "which students may this teacher touch?" — it is the basis of
teacher-level authorisation, so it is queried on nearly every teacher request and is indexed
accordingly.

### 5.4 Attendance

**`attendance_records`**
| Column | Type | Notes |
|---|---|---|
| student_id | BIGINT FK NOT NULL | |
| section_id | BIGINT FK NOT NULL | Denormalised for fast register queries |
| session_id | BIGINT FK NOT NULL | |
| attendance_date | DATE NOT NULL | |
| status | VARCHAR(15) NOT NULL | `PRESENT`,`ABSENT`,`LATE`,`HALF_DAY`,`EXCUSED` |
| remarks | VARCHAR(255) NULL | |
| marked_by | BIGINT FK -> users | |
| marked_at | TIMESTAMPTZ | |

**Critical constraint (ATT-4):**
```sql
ALTER TABLE attendance_records
  ADD CONSTRAINT uq_attendance_student_date
  UNIQUE (school_id, student_id, attendance_date);
```
This is what makes ATT-3 (idempotent marking) achievable: the service uses an upsert
(`INSERT ... ON CONFLICT ... DO UPDATE`), and the database guarantees no duplicates even if
two teachers submit simultaneously.

Indexes: `(school_id, section_id, attendance_date)` for the register;
`(school_id, student_id, attendance_date DESC)` for a student's history.

> **Growth note.** This is the highest-volume table: students × school days.
> A 2,000-student school generates ~400,000 rows per year. Well within PostgreSQL's
> comfort zone with these indexes; monthly partitioning becomes worth considering
> somewhere around 50 million rows, which is a Phase 20 concern, not a Phase 9 one.

**`attendance_settings`** (V9) — exactly one row per school, enforced by a unique constraint
on `school_id`: `working_days SMALLINT[]` (ISO weekday numbers, 1 = Monday, default
`{1,2,3,4,5,6}`), `minimum_percentage NUMERIC(5,2)`, `notify_guardian_on_absence`,
`allow_holiday_override`.

An array rather than seven boolean columns, so changing the working week is data rather than
a migration. The ISO numbering matches `DayOfWeek.getValue()` exactly, which keeps the Java
conversion a cast rather than a lookup table. `minimum_percentage` is advisory — nothing is
blocked on it, because what low attendance *means* is a school policy matter.

**`holidays`** (V9) — `holiday_date`, `name`, `holiday_type`
(`PUBLIC`/`RELIGIOUS`/`SCHOOL`/`EMERGENCY`), optional `campus_id`. Used by ATT-5. A null
campus means the whole school, so a multi-campus customer can close one campus without
declaring a holiday everywhere.

Uniqueness needs **two partial indexes**, not one constraint:
```sql
CREATE UNIQUE INDEX uq_holidays_school_wide
    ON holidays (school_id, holiday_date) WHERE campus_id IS NULL;
CREATE UNIQUE INDEX uq_holidays_per_campus
    ON holidays (school_id, campus_id, holiday_date) WHERE campus_id IS NOT NULL;
```
A plain `UNIQUE (school_id, campus_id, holiday_date)` would not work: NULLs do not compare
equal, so the same school-wide holiday could be declared any number of times.

### 5.5 Fees

The module where correctness matters most.

**`fee_heads`** — `name` ("Tuition"), `code`, `type` (`RECURRING`/`ONE_TIME`/`OPTIONAL`),
`default_amount`, `is_refundable`, `display_order`. Unique: `(school_id, code)`.

**`fee_structures`** — `session_id`, `class_id`, `campus_id NULL`, `name`, `is_active`.
Unique: `(school_id, session_id, class_id, campus_id)`.

**`fee_structure_items`** — `fee_structure_id`, `fee_head_id`, `amount NUMERIC(12,2)`,
`frequency` (`MONTHLY`/`QUARTERLY`/`ANNUAL`/`ONE_TIME`), `due_day_of_month`.
Unique: `(fee_structure_id, fee_head_id)`. CHECK `amount >= 0`.

**`student_concessions`** — `student_id`, `fee_head_id NULL` (NULL = applies to all heads),
`session_id`, `type` (`PERCENTAGE`/`FIXED`), `value`, `reason`, `approved_by`,
`valid_from`, `valid_to`.
CHECK: percentage concessions are between 0 and 100.

**`invoices`**
| Column | Type | Notes |
|---|---|---|
| uuid | UUID UNIQUE | |
| invoice_number | VARCHAR(30) NOT NULL | Human-readable, e.g. `INV-2026-000451` |
| student_id | BIGINT FK NOT NULL | |
| session_id, class_id, campus_id | FK | |
| billing_period | VARCHAR(20) NOT NULL | `2026-09` for monthly, or `2026-Q1` |
| issue_date, due_date | DATE NOT NULL | |
| gross_amount | NUMERIC(12,2) NOT NULL | Sum of line items |
| discount_amount | NUMERIC(12,2) NOT NULL DEFAULT 0 | Concessions |
| fine_amount | NUMERIC(12,2) NOT NULL DEFAULT 0 | Late fees |
| net_amount | NUMERIC(12,2) NOT NULL | gross - discount + fine |
| paid_amount | NUMERIC(12,2) NOT NULL DEFAULT 0 | |
| balance_amount | NUMERIC(12,2) NOT NULL | net - paid |
| status | VARCHAR(20) NOT NULL | `DRAFT`,`ISSUED`,`PARTIALLY_PAID`,`PAID`,`OVERDUE`,`VOID` |
| voided_at, void_reason | | Invoices are voided, never deleted |

Unique: `(school_id, invoice_number)`.
**Unique: `(school_id, student_id, billing_period, session_id)`** — this single constraint
is what delivers FEE-5 (idempotent generation). Re-running generation hits the conflict and
skips, rather than double-billing a parent. Getting this wrong is the kind of bug that loses
a customer.
Indexes: `(school_id, status, due_date)` for defaulters;
`(school_id, student_id, issue_date DESC)`.
CHECK: `net_amount = gross_amount - discount_amount + fine_amount`,
`balance_amount = net_amount - paid_amount`, all amounts `>= 0`.

**`invoice_items`** — `invoice_id`, `fee_head_id`, `description`, `amount`,
`discount_amount`, `net_amount`.

**`payments`**
| Column | Type | Notes |
|---|---|---|
| uuid | UUID UNIQUE | |
| receipt_number | VARCHAR(30) NOT NULL | Unique per school |
| student_id | BIGINT FK NOT NULL | |
| amount | NUMERIC(12,2) NOT NULL | CHECK > 0 |
| method | VARCHAR(20) NOT NULL | `CASH`,`CHEQUE`,`BANK_TRANSFER`,`CARD`,`ONLINE`,`WALLET` |
| reference_number | VARCHAR(80) NULL | Cheque no., transaction id |
| payment_date | DATE NOT NULL | |
| received_by | BIGINT FK -> users | |
| status | VARCHAR(20) | `COMPLETED`,`PENDING`,`FAILED`,`REVERSED` |
| reversal_of_id | BIGINT FK -> payments NULL | Compensating entry (FEE-12) |
| notes | VARCHAR(500) | |

**`payment_allocations`** — `payment_id`, `invoice_id`, `allocated_amount`.
This join table is what makes partial payments and one-payment-many-invoices work
(FEE-8, FEE-9). A payment is not "for an invoice"; it is distributed across invoices.
CHECK: `allocated_amount > 0`. The service asserts that the sum of allocations equals the
payment amount, inside the transaction.

> **On money.** Every amount is `NUMERIC(12,2)` and `BigDecimal` in Java. `double` cannot
> represent 0.1 exactly; in a fee ledger that produces balances that are off by a paisa and
> then diverge. Plan prices use `BIGINT` minor units for the same reason.

**`expenses`** (V10) — `category`, `description`, `amount`, `expense_date`, `payment_method`,
`vendor`, `reference_number`, `recorded_by`, `campus_id`. The outgoing side of the simple
ledger (assumption A5, **confirmed at the start of Phase 10**). `category` is free text, not an
enum: every school breaks its costs down differently.

#### What actually shipped in V10, and why

**`payments.amount` is signed.** A reversal carries the negative of what it undoes, so
`SUM(amount)` over a student is their true net payment with no status gymnastics in reports. A
CHECK ties the sign to `reversal_of_id`:
```sql
CONSTRAINT ck_payments_amount_sign CHECK (
    (reversal_of_id IS NULL AND amount > 0)
    OR (reversal_of_id IS NOT NULL AND amount < 0)
)
```
`uq_payments_reversal UNIQUE (reversal_of_id)` makes a double refund impossible even when two
clerks reverse the same receipt simultaneously.

**Derived totals are CHECK constraints, not conventions.** `ck_invoices_net` and
`ck_invoices_balance` verify `net = gross - discount + fine` and `balance = net - paid` on
every write, so code that computes them wrongly fails at the INSERT instead of quietly storing
a balance a parent will later dispute.

**`fee_structures` needs two partial unique indexes**, for the same reason `holidays` did: a
NULL `campus_id` means "all campuses", and NULLs do not compare equal in a plain UNIQUE, so the
school-wide structure could otherwise be created any number of times.

**`invoice_items.description` is copied, not joined.** Renaming a fee head next year must not
retroactively change what last year's invoices say they charged for — an issued invoice is a
historical document.

### 5.6 Exams and results

**`exams`** — `session_id`, `name` ("Mid-Term 2026"), `type` (`TEST`/`MIDTERM`/`FINAL`/
`QUIZ`), `weightage NUMERIC(5,2)`, `start_date`, `end_date`, `status`
(`DRAFT`/`SCHEDULED`/`ONGOING`/`COMPLETED`/`PUBLISHED`), `published_at`.

**`exam_schedules`** — `exam_id`, `class_id`, `subject_id`, `exam_date`, `start_time`,
`end_time`, `max_marks`, `passing_marks`, `room`.
Unique: `(school_id, exam_id, class_id, subject_id)`.
CHECK: `passing_marks <= max_marks`.

**`exam_results`** — `exam_schedule_id`, `student_id`, `marks_obtained NUMERIC(6,2) NULL`,
`is_absent BOOLEAN`, `grade VARCHAR(5)`, `remarks`, `entered_by`, `entered_at`.
Unique: `(school_id, exam_schedule_id, student_id)`.
CHECK (EXM-4): `is_absent = TRUE OR (marks_obtained >= 0)`. The upper bound against
`max_marks` requires the parent row, so it is enforced in the service and asserted in tests.

**`grade_bands`** — `min_percentage`, `max_percentage`, `grade`, `grade_point`, `remarks`.
Per school (EXM-6).

> **Deliberately not stored:** per-student totals, percentages, and ranks. These are derived
> from `exam_results` and would otherwise need invalidating on every marks edit — a classic
> source of stale data. If the computation becomes a performance issue we add a materialised
> view, which is refreshable and honest about being a cache.

#### What actually shipped in V11

**`exam_results` enforces "absent is not zero" with a CHECK**, not a convention:
```sql
CONSTRAINT ck_exam_results_absent CHECK (
    (is_absent = TRUE AND marks_obtained IS NULL)
    OR (is_absent = FALSE AND marks_obtained IS NOT NULL)
)
```
A row carrying both would make every aggregate ambiguous. The absent paper is then excluded
from both sides of the percentage, so a missed paper cannot look like a failure.

**The upper bound on marks is NOT a constraint.** `0 <= marks` is, but `marks <= max_marks`
needs `max_marks` from the parent `exam_schedules` row, which a CHECK cannot reach. It is
enforced in `MarksService` and asserted by tests — the one rule in this module the database
cannot guarantee on its own.

**`ck_exams_published`** requires `published_at` whenever the status is `PUBLISHED`, so the
two columns cannot disagree. "When were results released?" is a question schools get asked.

**`grade_bands` are validated as non-overlapping in the service**, not by a constraint: an
exclusion constraint over ranges would work, but the bands are a handful of rows edited once a
year and a clear error message matters more than the enforcement point. Overlapping bands
would make a child's grade depend on row order.

### 5.7 Timetable

**`period_slots`** — `period_number`, `start_time`, `end_time`, `is_break`.
Unique: `(school_id, campus_id, period_number)`.

**`timetable_entries`** — `session_id`, `section_id`, `day_of_week` (1–7),
`period_slot_id`, `subject_id`, `staff_id`, `room`.
Unique: `(school_id, session_id, section_id, day_of_week, period_slot_id)` — one subject per
slot per section.
**Partial unique index delivering TTB-3** (no teacher double-booking):
```sql
CREATE UNIQUE INDEX uq_teacher_slot
  ON timetable_entries(school_id, session_id, staff_id, day_of_week, period_slot_id)
  WHERE staff_id IS NOT NULL AND deleted_at IS NULL;
```
Again: a concurrency-sensitive business rule, enforced where it cannot be bypassed.

> **Built in Phase 13, with two corrections to the sketch above.**
>
> **`deleted_at` does not exist, and the index has no such predicate.** Timetable entries are
> hard-deleted. The sketch paired that predicate with a plain `UNIQUE` on the section-slot
> rule, and the two cannot both be right: a soft-deleted entry would keep its slot occupied
> forever. A timetable is current state, not a ledger — clearing a slot means the slot is
> free — so both rules are ordinary constraints and `uq_teacher_slot` is partial only on
> `staff_id IS NOT NULL`. The nulls are unstaffed periods, and any number of those may share
> a slot.
>
> **`period_slots` needs two indexes, not one.** `campus_id` is nullable — null means the
> schedule applies to the whole school — and in SQL `NULL <> NULL`, so a plain
> `UNIQUE (school_id, campus_id, period_number)` would accept period 1 twice on the
> school-wide schedule. `uq_period_slots_campus` (`WHERE campus_id IS NOT NULL`) and
> `uq_period_slots_schoolwide` (`WHERE campus_id IS NULL`) together enforce what was intended.
>
> Overlapping period *times* are checked in the service. That would need an `EXCLUDE`
> constraint over `btree_gist`, which this schema does not install; unlike double-booking it
> is not concurrency-sensitive, and losing that race costs a tidy-up rather than a teacher in
> two rooms.
>
> `day_of_week` is ISO-8601 (1 = Monday), matching `DayOfWeek.getValue()` and
> `attendance_settings.working_days`, so no translation table is needed anywhere.

### 5.8 Communication

**`notices`** — `title`, `content TEXT`, `audience` (`ALL`/`STAFF`/`TEACHERS`/`PARENTS`/
`STUDENTS`/`CLASS`/`SECTION`), `target_class_id NULL`, `target_section_id NULL`,
`publish_from`, `publish_until`, `status` (`DRAFT`/`PUBLISHED`/`ARCHIVED`),
`is_pinned`, `published_by`.
Index: `(school_id, status, publish_from DESC)`.

**`notifications`** — `user_id`, `type`, `title`, `body`, `link`, `entity_type`,
`entity_id`, `read_at NULL`, `created_at`.
Index: `(school_id, user_id, read_at)` — supports the unread badge (NOT-3).

**`notification_deliveries`** — `notification_id`, `channel` (`IN_APP`/`EMAIL`/`SMS`/
`WHATSAPP`), `status` (`PENDING`/`SENT`/`FAILED`/`SKIPPED`), `provider_message_id`, `error`,
`sent_at`. Unique on `(school_id, notification_id, channel)`, so re-running a fan-out cannot
double-send once a real provider exists.
Separating delivery from the notification is what lets a later phase add channels without
touching anything that creates notifications.

> **Built in Phase 12, with three constraints worth knowing about.**
>
> `ck_notification_deliveries_sent` requires `sent_at` whenever `status = 'SENT'`. That is
> what stops a future adapter recording success without evidence, and it is why the three
> unconfigured channels record `SKIPPED` rather than `SENT`.
>
> `ck_notices_target` makes `audience` and the target columns agree: a `SECTION` notice must
> carry a section, a `CLASS` notice a class, and anything else neither. Without it,
> "audience = SECTION, target_section_id = NULL" is storable and every reader has to guess.
>
> `ck_notifications_link` requires `link` to start with `/`. An absolute URL in a
> notification is an open redirect waiting to be clicked.
>
> `notifications` is deliberately denormalised — `title` and `body` are copied from the
> notice, not joined. A notification records what somebody was told at the time; a later edit
> must not rewrite history in forty inboxes. `idx_notifications_unread` is partial
> (`WHERE read_at IS NULL`) because the NOT-3 badge is polled on every page load and should
> cost what is unread, not what has ever been sent.

---

## 6. Document numbering

Invoices, receipts, admission numbers, and employee numbers need stable, gapless-looking,
human-readable, per-school sequences (see `REFERENCE_ANALYSIS.md` section 8).

A shared PostgreSQL `SEQUENCE` will not work: it is global, so School A and School B would
interleave and each would see gaps.

```sql
CREATE TABLE number_sequences (
  school_id   BIGINT  NOT NULL REFERENCES schools(id),
  sequence_key VARCHAR(40) NOT NULL,   -- 'INVOICE', 'RECEIPT', 'ADMISSION'
  prefix      VARCHAR(20) NOT NULL,
  current_value BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (school_id, sequence_key)
);
```

Allocation uses an atomic increment inside the caller's transaction:

```sql
UPDATE number_sequences
   SET current_value = current_value + 1
 WHERE school_id = :schoolId AND sequence_key = :key
RETURNING current_value;
```

The `UPDATE` takes a row lock, so concurrent fee collection at two counters cannot produce
duplicate receipt numbers. Formatting (`INV-2026-000451`) happens in the service from the
prefix plus the returned value.

**Trade-off, stated honestly:** because the number is allocated inside the transaction, a
rollback consumes the number and leaves a gap. That is the correct trade — gapless numbering
would require serialising all fee collection, which a busy counter cannot afford. If an
auditor requires gapless sequences, we revisit this with a different design.

---

## 7. Migration plan

Flyway, forward-only. A migration that has been applied anywhere is never edited.

Applied so far (this table records what shipped, not what was drafted — the numbering
diverged from the Phase 0 sketch as work landed, and Flyway numbers are immutable):

| Version | Contents | Phase |
|---|---|---|
| `V1__enable_extensions.sql` | `pg_trgm` extension | **1 (done)** |
| `V2__platform_tables.sql` | `plans`, `schools`, `number_sequences` | **2 (done)** |
| `V3__iam.sql` | `users`, `roles`, `permissions`, join tables, `refresh_tokens` | **3 (done)** |
| `V4__campuses_and_sessions.sql` | `campuses`, `academic_sessions` | **4 (done)** |
| `V5__tenant_isolation.sql` | `school_app` grants, RLS enable + policies | **4 (done)** |
| `V6__students_and_guardians.sql` | `students`, `guardians`, `student_guardian` + RLS | **6 (done)** |
| `V7__staff.sql` | `staff` + RLS | **7 (done)** |
| `V8__academics.sql` | `school_classes`, `sections`, `subjects`, `class_subjects`, `enrollments`, `teacher_assignments` + RLS on all six | **8 (done)** |
| `V9__attendance.sql` | `attendance_records`, `attendance_settings`, `holidays` + RLS on all three | **9 (done)** |
| `V10__fees.sql` | `fee_heads`, `fee_structures`, `fee_structure_items`, `student_concessions`, `invoices`, `invoice_items`, `payments`, `payment_allocations`, `expenses` + RLS on all nine | **10 (done)** |
| `V11__exams.sql` | `exams`, `exam_schedules`, `exam_results`, `grade_bands` + RLS on all four | **11 (done)** |
| `V12__communication.sql` | `notices`, `notifications`, `notification_deliveries` + RLS on all three | **12 (done)** |
| `V13__timetable.sql` | `period_slots`, `timetable_entries` + RLS on both | **13 (done)** |
| `V14__portal.sql` | `user_id` on `guardians` and `students`, `student_guardian.portal_access`; `PARENT` and `STUDENT` roles; `portal:*` permissions and grants. No new table, so no new policy | **Portal P1 (done)** |

**Phase 14 (reports) added no migration.** Reports are reads over what the earlier phases
already store, and the indexes they need were already in place — `idx_attendance_school_date`
for the attendance tally, `idx_invoices_defaulters` for ageing, `idx_payments_date` for the
collection register. There is no `V14` for reports; that number went to the portal.

Planned:

| Version | Contents | Phase |
|---|---|---|
| `V15__audit.sql` | audit_log | 17 |

RLS grants for tables created after V5 need no `GRANT` of their own: V5 sets
`ALTER DEFAULT PRIVILEGES` for `school_app`, so every table Flyway creates afterwards is
reachable automatically. Each feature migration still enables and forces RLS itself.

Each feature migration ends by enabling RLS on the tables it created. **A table without an
RLS policy is a security bug**, so `TenantIsolationTest.everyTenantTableIsProtected` fails the
build naming any table that carries `school_id` and has no policy. It is already in place and
covered the six tables V8 added without needing to be changed.

`spring.jpa.hibernate.ddl-auto` is `validate` in every profile. Hibernate never alters the
schema.

---

## 8. Seed data

| Data | Scope | When |
|---|---|---|
| Permission catalogue | Global | Repeatable migration |
| System roles + their permissions | Per school | At school creation |
| Default fee heads | Per school | At school creation, editable |
| Default grade bands | Per school | At school creation, editable |
| Default period slots | Per school | At school creation, editable |
| Plans | Global | `V1` |

**Demo data** (a fictional school with students, staff, and transactions) lives in a
`local`-profile-only seeder for development and screenshots. It is not a migration, is never
loaded in production, and never substitutes for a real API during development.

---

## 9. Performance notes

- Every FK used in a filter is indexed. PostgreSQL does **not** index foreign keys
  automatically — a frequent and expensive surprise.
- Composite indexes lead with `school_id`, since it appears in every query.
- Name search uses `pg_trgm` GIN indexes rather than `LIKE '%term%'`, which cannot use a
  B-tree index at all.
- Soft-delete tables get partial indexes (`WHERE deleted_at IS NULL`) — smaller and faster,
  because they exclude rows no query wants.
- List endpoints are always paginated; count queries are separate and cached where sensible.
- N+1 prevention via `@EntityGraph` or explicit fetch joins, verified by asserting query
  counts in tests rather than trusting inspection.
