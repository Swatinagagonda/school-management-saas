# Reference Analysis

**Status:** Draft for approval — Phase 0
**Last updated:** 2026-09-19

---

## 1. Purpose and legal boundary

This document records what we **observed** about the reference product, so that our own
product decisions are grounded in evidence rather than guesswork.

We are building an independent implementation. Specifically:

- We reproduce **functionality, workflows, and information architecture** — these are ideas,
  not protected expression.
- We do **not** copy source code, database dumps, markup, CSS, images, icons, fonts,
  document templates, logos, the name "OurSchoolSoftware", or any other branding.
- All product naming, branding, copy, and visual assets in our system are our own.
- Any screenshot or video frame from the reference is used here for **analysis only** and is
  not redistributed in our product.

No proprietary source code was accessed at any point. Everything below comes from the
vendor's own public marketing material.

---

## 2. Reference identity

| Field | Value |
|---|---|
| Video | `https://youtu.be/-CLz6F1dKts` |
| Video title | *School Management System DEMO - School Management Software In Pakistan* |
| Channel | `OurSchoolSoftware` (`@schoolmanagementsystem`) |
| Duration | 1418 s (approx. 23 min 38 s) |
| Product site | `ourschoolsoftware.com` |
| Vendor | "A project of EasySchoolin EdTech", F8 Markaz, Islamabad, Pakistan |
| Market | Pakistani K-12 private schools and academy chains |
| Claimed scale | 1,200+ schools, 13,560+ teachers, 32 cities, 13 years |
| Delivery | Cloud SaaS on AWS + a single shared Android/iOS app for all roles |

**Commercial model** (directly relevant to us, because we are also building a SaaS):

| Plan | Price | Students | Campuses |
|---|---|---|---|
| Free Forever | Rs. 0 | up to 100 | 1 |
| Starter | Rs. 3,000/mo (+Rs. 7,000 setup) | up to 300 | 1 |
| Standard | Rs. 5,000/mo (+Rs. 5,000 setup) | up to 800 | 2 |
| Premium | Rs. 10,000/mo | Unlimited | 5 |

Add-ons: branded white-label mobile app (Rs. 50,000 one-time), reseller programme
(10% recurring commission), bespoke build (from $5,000 USD).

**Takeaway for us:** the product is metered on **student count** and **campus count**.
Those two numbers must therefore be cheap to compute and enforce in our data model —
they are billing primitives, not just statistics.

---

## 3. Evidence and its limits

Being explicit about this matters, because several decisions below rest on inference
rather than direct observation.

| Source | Accessed | What it gave us |
|---|---|---|
| Video metadata (oEmbed + watch page) | Yes | Title, channel, duration, description |
| Video captions / transcript | **No** | Blocked — YouTube returned a bot-detection page for the `timedtext` API |
| Video frames / visual UI | **No** | No video decoding available in this environment |
| Vendor channel video catalogue (22 videos) | Yes | **Highest-value source.** Per-module demo titles |
| Vendor homepage (full text) | Yes | Feature grid, FAQ, pricing, document catalogue, security claims |
| Vendor blog: "What is school software & how it works" | Yes | Module taxonomy |
| Vendor mobile-app page | Yes | Thin — download links only |
| Third-party reviews / directories | Yes | Corroborated multi-campus, WhatsApp alerts, biometrics |

### The single most useful artefact

We could not watch the video, but the channel publishes **one demo video per module**.
That catalogue is effectively the product's own feature list, written by the vendor:

```
Fee Management & Vouchers
Easy FEE Payment
ONLINE FEE PAYMENT Via School Management Mobile App
Auto Student FEE & Staff SALARY Generation
Parent Wallet System
Easy Attendance Management
BARCODE ATTENDANCE MANAGEMENT SYSTEM
Connect Biometric Device With School Software
Teachers Geo Location Attendance
Staff Salary / Loan & Attendance Management FULL
FULL School EXAM & TEST Management System
Subject/Section Wise TEST MANAGEMENT SYSTEM
School Shop / Stock & Inventory Management
School Accounts Settlement / Balance Carryforward
Connect WhatsApp API With School Management System
School Assistant — WhatsApp Virtual Assistant for School
Connect SMS Service - Android SMS
Teacher's Mobile App DEMO
How To Start Guide
New Updates - February 2023
School Management System FULL DEMO 2023
School Management System DEMO   <-- our reference video
```

This is strong evidence: a vendor does not produce a dedicated demo video for a module
that does not exist.

> **Honest caveat.** Because the transcript and frames were unavailable, we know *which*
> modules exist with high confidence, but we do **not** know the reference's exact screen
> layouts, field-by-field forms, or click paths. Where this document describes a screen's
> internals, that is **our design**, informed by the module's purpose — not a transcription
> of the reference. This is flagged again in section 5.

---

## 4. Module inventory

Confidence key: **A** = directly evidenced (vendor names it) · **B** = strongly implied
(a named module cannot function without it) · **C** = our inference.

### 4.1 Confirmed — present in the reference

| # | Module | Conf. | Evidence |
|---|---|---|---|
| 1 | Admission management (enquiry to admission test to enrolment to leaving certificate) | A | Blog module list; "Leaving Certificate Design" |
| 2 | Student information / profiles | A | Blog: personal, academic, family data; ID cards |
| 3 | Student attendance | A | 3 dedicated videos (barcode, webcam, mobile) |
| 4 | Staff attendance (biometric + geo-location) | A | "Connect Biometric Device", "Teachers Geo Location Attendance" |
| 5 | Fee structure & auto-generation | A | "Auto Student FEE & Staff SALARY Generation" |
| 6 | Fee vouchers & receipts | A | "Fee Management & Vouchers"; voucher/receipt designs |
| 7 | Fee collection (counter) | A | "Easy FEE Payment" |
| 8 | Online fee payment (Easypaisa, JazzCash, bank, card) | A | Homepage "Digital Payments"; dedicated video |
| 9 | Parent wallet / advance balance | A | "Parent Wallet System" |
| 10 | Concessions, discounts, arrears | A | Blog: "deductions/concessions", pending fees |
| 11 | Accounting: income, expenses, ledgers | A | Homepage "Full Accounting"; "Easy Reports" |
| 12 | Period settlement & balance carry-forward | A | "School Accounts Settlement / Balance Carryforward" |
| 13 | Staff / HR records | A | Blog "HR Management" |
| 14 | Payroll: salary generation | A | "Auto ... Staff SALARY Generation" |
| 15 | Staff loans & advances | A | "Staff Salary / Loan & Attendance Management FULL" |
| 16 | Exam management & scheduling | A | "FULL School EXAM & TEST Management System" |
| 17 | Test management (subject/section-wise) | A | "Subject/Section Wise TEST MANAGEMENT SYSTEM" |
| 18 | Marks entry & result cards / marksheets | A | "Student Marksheet Design" |
| 19 | Timetable (class + exam) | A | Blog "Timetable Management" |
| 20 | Certificates (leaving, experience) | A | Document design gallery |
| 21 | Student ID cards | A | "Student ID Card Designs" |
| 22 | Shop / stock / inventory | A | "School Shop / Stock & Inventory Management" |
| 23 | WhatsApp alerts + WhatsApp API integration | A | 2 videos + homepage feature |
| 24 | WhatsApp virtual assistant (parent self-service via chat) | A | "School Assistant" video |
| 25 | SMS alerts (incl. Android-phone SMS gateway) | A | "Connect SMS Service - Android SMS" |
| 26 | Email alerts | A | FAQ: "WhatsApp, SMS & Email" |
| 27 | Reports (financial, academic, attendance, family fee) | A | "Easy Reports", "Family Fee Report" |
| 28 | Multi-campus management | A | Pricing tiers; FAQ |
| 29 | Role-based multi-portal | A | Homepage "Multi Portal"; FAQ role list |
| 30 | Mobile app for all roles | A | Homepage; "Teacher's Mobile App DEMO" |
| 31 | Self-service school signup + free trial | A | "Create Trial Account", 3-day trial, checkout flow |
| 32 | Onboarding / setup wizard | A | "How To Start Guide" |
| 33 | Transport management (routes, vehicles, drivers, fare) | B | Blog lists it; absent from video catalogue — may be generic copy |
| 34 | Classes / sections / subjects | B | Prerequisite of #17 and #19; "Subject/Section Wise" |
| 35 | Academic sessions / years | B | Prerequisite of carry-forward (#12) and promotion |
| 36 | Parent records & parent-to-student links | B | "Family Fee Report", parent wallet, parent portal |
| 37 | Notices / announcements | B | FAQ: "any announcement" alert type |
| 38 | Auth, users, roles, permissions | B | Prerequisite of #29 |
| 39 | Audit trail | C | Required for money handling; not evidenced |
| 40 | Student promotion (year rollover) | C | Implied by the session model |

### 4.2 Deliberately NOT in our MVP

Listed so their absence is a decision, not an oversight:

| Item | Why deferred |
|---|---|
| Free school website builder | Marketing bundle, not core product |
| Reseller programme | Business process, not software |
| Branded white-label mobile apps | Services offering |
| Native mobile apps | We build a responsive PWA first; native is a later track |
| WhatsApp virtual assistant | Depends on a mature WhatsApp integration; Phase 13+ |
| Biometric / barcode hardware integration | Needs physical devices to test honestly |
| Transport management | Confidence B only; low value until customers ask |

### 4.3 Marketing claims that are *operational*, not features

Worth separating, because it is easy to mistake these for things to "build":
256-bit TLS, AWS hosting, 30-minute backups, 99.9% uptime, DDoS/WAF protection.
These are **Phase 19–20 deployment concerns**, handled in `IMPLEMENTATION_PLAN.md`.

---

## 5. Screen inventory

**Read this section as a design proposal, not a transcription.** The reference's actual
screens were not observable (see section 3). Each screen's *existence* is justified by an
evidenced module; its *contents* are our design.

Routes are our own. `:id` denotes a path parameter.

### 5.1 Public / unauthenticated

| Screen | Route | Purpose | Key elements |
|---|---|---|---|
| Login | `/login` | Authenticate | Email + password, remember me, forgot password, error state |
| School signup | `/signup` | Self-serve tenant creation (trial) | School name, subdomain, admin name/email/password, plan |
| Forgot / reset password | `/forgot-password`, `/reset-password` | Recovery | Token-based, single-use |

### 5.2 Application shell (wraps all authenticated screens)

- **Sidebar** — grouped navigation, collapsible, role-filtered (a Teacher never renders a Fees group)
- **Header** — campus switcher (multi-campus admins), academic-session selector, global search, notification bell, profile menu
- **Content area** — breadcrumb, page title, primary action button, body
- **Global states** — loading skeletons, empty states with a call to action, error states with retry, toasts

### 5.3 Core authenticated screens (MVP scope)

| Screen | Route | Roles | Purpose |
|---|---|---|---|
| Dashboard | `/` | All (role-specific widgets) | KPIs + today's snapshot, **all from live API** |
| Students list | `/students` | Admin, Teacher (read) | Paginated, searchable, filterable table |
| Student create / edit | `/students/new`, `/students/:id/edit` | Admin | Multi-section form |
| Student detail | `/students/:id` | Admin, Teacher | Tabs: Profile, Guardians, Attendance, Fees, Results, Documents |
| Admissions | `/admissions` | Admin | Enquiry to test to offer to enrol pipeline |
| Staff list / detail / form | `/staff`, `/staff/:id` | Admin | Mirrors students; adds employment + payroll tabs |
| Classes & sections | `/academics/classes` | Admin | Class-to-section tree, capacity, class teacher |
| Subjects | `/academics/subjects` | Admin | Subject catalogue, per-class mapping |
| Mark attendance | `/attendance/mark` | Teacher, Admin | Pick class+section+date, roster with P/A/L/H toggles, bulk save |
| Attendance register | `/attendance/register` | Admin, Teacher | Month-by-student grid, percentage column |
| Fee structures | `/fees/structures` | Admin, Accountant | Heads, amounts, frequency, per-class assignment |
| Fee generation | `/fees/generate` | Accountant | Bulk-generate invoices for a month / session |
| Invoices / vouchers | `/fees/invoices` | Accountant, Admin | List, filter by status, print voucher |
| Collect payment | `/fees/collect` | Accountant | Search student, show outstanding, part/full payment, receipt |
| Defaulters report | `/fees/defaulters` | Admin, Accountant | Arrears ageing |
| Exams | `/exams` | Admin, Teacher | Exam definitions + schedule |
| Marks entry | `/exams/:id/marks` | Teacher | Subject-wise grid entry, validated against max marks |
| Results / marksheet | `/exams/:id/results`, `/students/:id/results` | All | Computed totals, grade, position |
| Timetable | `/timetable` | Admin, Teacher | Weekly grid; clash detection |
| Notices | `/notices` | Admin | Compose, target audience, publish |
| Reports hub | `/reports` | Admin, Accountant | Report catalogue, parameters, run, export |
| Users & roles | `/settings/users`, `/settings/roles` | School Admin | Invite, deactivate, assign roles |
| School settings | `/settings/school` | School Admin | Profile, logo, campuses, sessions, grading scale, numbering |
| My profile | `/profile` | All | Details, change password |
| Notifications | `/notifications` | All | Inbox |

### 5.4 Role-specific portals

| Screen | Route | Role | Purpose |
|---|---|---|---|
| Parent dashboard | `/portal` | Parent | Per-child summary: attendance %, dues, latest result |
| Child fees | `/portal/fees` | Parent | Outstanding invoices, pay online, receipt history |
| Child attendance / results | `/portal/attendance`, `/portal/results` | Parent | Read-only |
| Student dashboard | `/portal` | Student | Own timetable, attendance, results, notices |
| Teacher home | `/` | Teacher | Today's periods, classes to mark, pending marks entry |

### 5.5 Platform (our operator) screens

Not visible in the reference's customer-facing demo, but required to run a SaaS:

| Screen | Route | Role | Purpose |
|---|---|---|---|
| Tenant list | `/platform/schools` | Super Admin | All schools, plan, usage, status |
| Tenant detail | `/platform/schools/:id` | Super Admin | Suspend, change plan, view limits |
| Platform metrics | `/platform` | Super Admin | Signups, active tenants, revenue |

### 5.6 Per-screen detail template

Every screen is specified to this depth in `PRODUCT_REQUIREMENTS.md` before it is built —
name, purpose, roles, route, navigation location, components, fields plus validation, table
columns, actions, API calls, entities touched, and cross-module relationships. Worked
examples for Login, Dashboard, and the Students screens are in that document. The rest are
filled in at the start of the phase that builds them, rather than speculatively up front.

---

## 6. Tenancy model observed in the reference

This is the most architecturally significant finding.

The vendor makes repeated, specific claims:

> "Isolated Private Database — Nobody else can see your data"
>
> "All data is stored in **isolated, dedicated database schemas** so no other school can ever access your data."
>
> "Every campus will have its **own database & users**."

So the reference appears to use **schema-per-tenant** (possibly database-per-tenant),
and — notably — isolation at the **campus** level, not merely the school level.

Two conclusions for us:

1. **Tenant isolation is a marketed, revenue-bearing feature**, not just an internal
   safeguard. Our design must be defensible to a paying principal, not only to a code reviewer.
2. **Campus is a first-class scope.** A user may belong to one campus, several, or all of
   a chain. Our model must carry `school_id` *and* `campus_id` from day one, or we will
   have to retrofit multi-campus later — expensive, because it touches every table.

Our own tenancy decision (a defence-in-depth shared-schema model, with a documented
migration path to schema-per-tenant for premium tiers) is specified with full reasoning in
`ARCHITECTURE.md` (ADR-002). We deliberately do **not** simply copy the reference here, and
the rationale is recorded there.

---

## 7. Roles observed

The vendor states the role list twice, consistently:

> "Administrator, Teacher, Accountant, Management Staff, Parent, Student"
>
> "separate accounts for Teacher, Admin, Accountant, Student & Parent — each with their own tailored features and access permissions"

Mapped to our system (plus the two the reference cannot show in a customer demo):

| Our role | In reference | Note |
|---|---|---|
| `SUPER_ADMIN` | implied | Vendor-side platform operator |
| `SCHOOL_ADMIN` | Yes — Administrator | Full access within one school |
| `CAMPUS_ADMIN` | implied by multi-campus | Scoped to one campus |
| `ACCOUNTANT` | Yes — Accountant | Fees, payments, accounting; no academic write access |
| `TEACHER` | Yes — Teacher | Own classes: attendance, marks |
| `STAFF` | Yes — Management Staff | Non-teaching; narrow permissions |
| `STUDENT` | Yes — Student | Own data, read-only |
| `PARENT` | Yes — Parent | Linked children only; can pay |

Justification for the two additions is in `PRODUCT_REQUIREMENTS.md`, Roles section.

---

## 8. Printable documents

The reference sells these as a differentiator ("Real reports and designs"). They are
genuinely hard to retrofit, because they impose layout, numbering, and localisation
requirements on the data model:

Student marksheet · Student ID card · Fee voucher · Fee receipt · Thermal-printer voucher ·
Parent voucher (multi-child) · Family fee report · Leaving certificate · Experience
certificate · Birthday card

**Implication:** invoices, receipts, and certificates need **stable, human-readable,
per-school sequential numbers** (for example `INV-2026-000451`) generated server-side and
never reused. That is a schema decision, so it is made now in `DATABASE_DESIGN.md`, not later.

We design our own layouts. We do not copy theirs.

---

## 9. What we intentionally do differently

| Reference | Ours | Why |
|---|---|---|
| Schema-per-tenant | Shared schema + Hibernate `@TenantId` + PostgreSQL RLS | Simpler to operate and test as a small team; isolation is still database-enforced. Migration path documented (ADR-002) |
| Android-phone SMS gateway | Provider API behind an abstraction port | The phone-gateway approach is fragile and does not scale |
| Native mobile app | Responsive PWA first | One codebase; native only once revenue justifies it |
| Marketing-led security claims | Documented threat model + automated tenant-isolation tests | Claims we can actually prove |
| MySQL-era design (assumed) | PostgreSQL | RLS, partial indexes, `jsonb`, stronger constraints |

---

## 10. Open questions for the product owner

Carried into `PRODUCT_REQUIREMENTS.md`; listed here because they arose from this analysis.

1. **Market.** Pakistan (Rs., Easypaisa/JazzCash, Urdu, local board result formats), or
   India / Gulf / global? This drives currency, payment gateways, i18n, and report formats.
2. **Campus isolation depth.** Should a chain's head office see consolidated reporting
   across campuses, or is each campus fully walled off?
3. **Grading.** Percentage, GPA, letter grades, or configurable per school? Affects the
   results schema.
4. **Accounting depth.** Simple income/expense ledger, or double-entry with a chart of
   accounts? This is the single biggest scope variable in the product.
5. **Payment gateway.** Which provider, and do you have (or can you obtain) a merchant
   account? Until then, Phase 10 ships counter and manual payments only.
