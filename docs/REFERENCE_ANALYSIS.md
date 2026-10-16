# Reference Analysis

**Status:** Updated with evidence from the demo video's transcript
**Last updated:** 2026-10-02 (first drafted 2026-09-19 in Phase 0)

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
- The video's transcript was read for analysis only. It is **not** stored in this repository;
  everything below is our own paraphrase, with timestamps so each claim can be checked
  against the public video.

No proprietary source code was accessed at any point. Everything below comes from the
vendor's own public material.

---

## 2. Reference identity

| Field | Value |
|---|---|
| Video | `https://youtu.be/-CLz6F1dKts` |
| Video title | *School Management System DEMO - School Management Software In Pakistan* |
| Channel | `OurSchoolSoftware` (`@schoolmanagementsystem`) |
| Published | 16 December 2022 |
| Duration | 1418 s (approx. 23 min 38 s) |
| Narration | Urdu, one presenter logged in as the school's super admin |
| Product site | `ourschoolsoftware.com` |
| Vendor | "A project of EasySchoolin EdTech", F8 Markaz, Islamabad, Pakistan |
| Market | Pakistani K-12 private schools and academy chains (the narration calls it the country's leading system) |
| Claimed scale | 1,200+ schools, 13,560+ teachers, 32 cities, 13 years |
| Delivery | Cloud SaaS on AWS + a single shared Android/iOS app for all roles |

**Commercial model** (directly relevant to us, because we are also building a SaaS; as
recorded from the vendor's site on 2026-09-19):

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
they are billing primitives, not just statistics. (Done: `plans` carries both limits and the
admin dashboard reports usage against them.)

---

## 3. Evidence and its limits

| Source | Accessed | What it gave us |
|---|---|---|
| Video metadata (oEmbed + watch page) | Yes | Title, channel, duration, publish date, description |
| **Video transcript** | **Yes — 2026-09-28** | The full auto-generated transcript, 162 segments from 0:00 to 23:34, read in a real browser through the page's own "...more" → "Show transcript" panel. No login was used. |
| Video frames / visual UI | **Partly** | One frame: the paused player at 0:00 shows the admin sidebar, top bar and dashboard. Later frames were not decoded. |
| **Screen-by-screen report** (`School_SaaS_Reference_Screens.md`) | **Yes — 2026-09-28** | A frame-by-frame review of the same video at 1080p, supplied by the product owner: every screen's fields, table columns and buttons, with timestamps. Compared field by field in section 12. |
| Vendor channel video catalogue (22 videos) | Yes | Per-module demo titles |
| Vendor homepage (full text) | Yes | Feature grid, FAQ, pricing, document catalogue, security claims |
| Vendor blog: "What is school software & how it works" | Yes | Module taxonomy |
| Vendor mobile-app page | Yes | Thin — download links only |
| Third-party reviews / directories | Yes | Corroborated multi-campus, WhatsApp alerts, biometrics |

On 2026-09-19 the transcript API returned a bot-detection page, so the first draft of this
document had to infer the product from the vendor's video *titles*. Reading the transcript
in a browser worked, and it is now the primary evidence for everything this video shows.

### Limits that still apply

- **Auto-generated captions.** YouTube transcribed Urdu narration into Devanagari script,
  with the usual misrecognitions (the vendor's own domain name is mangled, and a few words
  are clearly mis-heard). The findings below are our reading of what the narration means,
  not a word-for-word record.
- **Fields and columns are now known; layouts stay theirs.** The owner's screen-by-screen
  report records each screen's fields, columns and buttons (section 12). Their visual
  layout, colours and artwork are still not something we copy. Where section 5 describes a
  screen's internals, that remains **our design**.
- **The presenter skips things.** Near the end (22:34) he says many features were left out
  to keep the video short, and that the mobile app gets its own video. Absence from this
  video is therefore not evidence of absence from the product.

### The vendor's per-module video catalogue

Still useful, because it covers modules this particular video does not demonstrate:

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

---

## 4. Module inventory and how our build compares

**Confidence:** **V** = shown in this demo video (timestamp given) · **A** = directly
evidenced elsewhere by the vendor · **B** = strongly implied · **C** = our inference.

**Ours** (as of 2026-09-28, checked against the code, not the plan): ✅ built ·
◐ partly built · ❌ not built · ⛔ deliberately out of scope.

### 4.1 Modules listed in the first draft

| # | Module | Conf. | Video | Ours |
|---|---|---|---|---|
| 1 | Admission management | V | 3:09–3:52 | ◐ Direct admission and enrolment. The enquiry and request pipeline is missing (rows 43–46). |
| 2 | Student information / profiles | V | 3:52–4:26 | ✅ Profiles, search and filters, edit, status, archive. The edit defect that erased nationality, religion and photo is fixed (STEP 1). |
| 3 | Student attendance | V | 7:18–8:30 | ◐ Manual daily register with section-level authorisation. Barcode and webcam capture of the ID card are missing. The reference sends an absence SMS to the child's guardian; we send an in-app alert to guardians with portal accounts and, since STEP 2G-a, a WhatsApp or SMS to the primary guardian (test mode until a provider is set up). |
| 4 | Staff attendance (biometric + geo-location) | V | 8:30 | ✅ STEP 2E-a: QR check-in from the staff ID card on an administrator's phone (Present, or Late after the school's cutoff), with a network or GPS check against proxy scans, and a register by hand as the fallback. No biometric device. |
| 5 | Fee structure & auto-generation | V | 9:18–9:44 | ✅ Per-class structures, monthly/quarterly/annual items, duplicate-safe runs. The reference stores a monthly fee on each student's admission form instead. |
| 6 | Fee vouchers & receipts | V | 11:17–12:07 | ✅ STEP 2C: printable receipt (parent and school copy, amount in words) and fee voucher (parent, bank and school copy, with bank details, UPI ID and the amount after the due date). No barcode, by decision. Three students to a page is not done. |
| 7 | Fee collection (counter) | V | 12:07–13:14 | ✅ Full and partial payments, oldest-invoice-first allocation, reversal by counter-entry. |
| 8 | Online fee payment | A | — | ✅ STEP 2C-b: UPI through each school's own Razorpay account, from a reminder's link or the portal; a normal receipt only on the gateway's signed confirmation. Test mode until live keys. |
| 9 | Parent wallet / family credit | V | 9:44–10:22 | ❌ The `WALLET` payment method is reserved; the feature is deferred. |
| 10 | Concessions, discounts, arrears | V | 11:46, 13:03 | ◐ Per-student concessions and arrears via invoices and defaulters. A discount given at the counter while taking payment is missing. STEP 2C: a late-fee rule, a one-off waiver per invoice, and concessions that exempt a student from late fees. |
| 11 | Accounting: income, expenses | V | 13:45–14:18, 15:53–16:14 | ◐ Simple ledger: expenses plus a billed/collected/outstanding summary for any date range. No day-by-day or month-by-month profit-and-loss view. |
| 12 | Settlement: day-end cash balance per accountant | V | 16:59–17:51 | ✅ STEP 2C: daily collection sheet by collector and method. STEP 2D-c: the day's expenses and staff loan repayments, and each person's cash for the day to hand over, with signature lines. |
| 13 | Staff / HR records | V | 5:37 | ✅ |
| 14 | Payroll: salary from attendance | V | 14:18–15:05 | ✅ STEP 2E-b: a slip per person per month from the staff register, with bonuses and deductions, issue, pay (recorded as an expense) and a printable slip. |
| 15 | Staff loans with instalments | V | 15:05–15:53 | ✅ STEP 2E-c: requested, approved by a school admin, deducted from salary each month, settled by hand. |
| 16 | Exam management & scheduling | V | 18:09–19:51 | ✅ Exams, papers, marks entry, publication gate. |
| 17 | Test management | V | 19:31–19:41 | ✅ Exam types include test and quiz. Combining several tests: STEP 2F-b (row 60). |
| 18 | Marks entry & marksheets | V | 18:45–19:13 | ✅ STEP 2F-a: printable marksheet per student or section, with the section's highest per subject, attendance and remarks; position by school setting. |
| 19 | Timetable (class + exam) | V | 8:58, 18:29 | ◐ Class timetable with database-enforced clash prevention. Exam papers carry dates and times, but there is no exam-timetable view and nothing prints. |
| 20 | Certificates | V | 19:51 | ❌ |
| 21 | Student & staff ID cards | V | 5:47–6:23 | ◐ STEP 2E-a: staff ID cards (photo, name, designation, employee number, check-in QR code), one or all active staff, ten to an A4 sheet. Student cards and card artwork are not done. |
| 22 | Shop / stock / inventory (point of sale) | V | 18:00 | ❌ |
| 23 | WhatsApp alerts | A | — | ◐ STEP 2G-a: absence, fee and result alerts by WhatsApp to a primary guardian who agreed to it, falling back to SMS. Test mode until a provider account exists. |
| 24 | WhatsApp virtual assistant | A | — | ⛔ Deferred until WhatsApp itself is mature. |
| 25 | SMS alerts | V | 7:37, 13:30, 20:58–21:35 | ◐ STEP 2G-a: absence, fee reminders and results to the primary guardian, with quiet hours and a daily limit. Test mode until a provider account exists. |
| 26 | Email alerts | V | 21:53 | ◐ Password-reset email only. |
| 27 | Reports | V | 15:53–16:59 | ◐ Thirteen reports. STEP 2D-b added expenses, paid invoices, discounts, salary, admissions and an accounts summary, and Excel and print beside CSV. No balance sheet per account. |
| 28 | Multi-campus management | V | 1:47–2:06, 22:02 | ◐ Campuses with plan limits. No campus switcher, no campus-scoped users, no campus transfer. |
| 29 | Role-based multi-portal | V | 0:34–1:11 | ✅ Admin, teacher, accountant and staff areas, plus the parent and student portal. |
| 30 | Mobile app for all roles | V | 4:53–5:37, 23:01 | ◐ Responsive PWA. Native apps are ⛔ for now (roadmap Phase 14 is preparation only). |
| 31 | Self-service signup + free trial | A | 23:18 | ✅ |
| 32 | Onboarding / setup wizard | A | — | ◐ A setup checklist on the admin dashboard. |
| 33 | Transport management | V | 10:22, 22:17 | ⛔ Removed from our roadmap. A school can still bill transport as a fee head. |
| 34 | Classes / sections / subjects | V | 7:09 | ✅ Plus per-class curriculum. |
| 35 | Academic sessions / years | V | 0:00 frame, 4:26 | ✅ |
| 36 | Parent records & parent-to-student links | V | 4:53 | ✅ One guardian links to several children, matched by phone number. We keep no parent ID number (owner decision). |
| 37 | Notices / announcements | V | 21:53 | ✅ Audiences and validity windows. Pictures on notices are missing. |
| 38 | Auth, users, roles, permissions | V | 0:34, 22:08 | ◐ Roles, permissions, lockout, password reset. No screen to add further administrators. |
| 39 | Audit trail | C | — | ❌ Payments record who received them; there is no general audit log. |
| 40 | Student promotion (year rollover) | V | 4:26 | ✅ STEP 2B: from a section's roster into next session's class and section; untick anyone held back; skips are listed with the reason. |

### 4.2 Additional capabilities the video shows

None of these was known when the first draft was written.

| # | Capability | Video | Ours |
|---|---|---|---|
| 41 | Global student search in the top bar, with quick actions | 1:20–1:37 | ◐ STEP 2A: search in the top bar by name, admission number or a parent's phone, opening the profile. No quick actions yet. |
| 42 | Interface language selector | 1:47 | ❌ Roadmap Phase 8. |
| 43 | Bulk admission of a whole class from a spreadsheet | 3:18 | ✅ STEP 2B-b: one section per Excel file, a sample to download, a preview of every problem by row and column before anything is saved, siblings and parents on file matched by phone, all or nothing. |
| 44 | Admission requests submitted by parents from the app or website | 3:26 | ❌ |
| 45 | Admission enquiries, converted to admissions in one step | 3:34 | ❌ |
| 46 | Print blank admission forms per class | 3:44 | ❌ |
| 47 | Export any list to Excel, CSV or PDF, or print it | 3:57 | ◐ CSV, Excel and print on five lists (STEP 2A) and on every report (STEP 2D-b). Other lists not yet. |
| 48 | Office resets a student's password on request | 4:16 | ✅ Also for guardians and staff, with a forced change at next sign-in. |
| 49 | Student birthdays: print a card or send a wish | 4:35 | ❌ |
| 50 | Transfer students between campuses | 4:44 | ❌ Transfers exist between sections only. |
| 51 | Online video classes | 8:39 | ❌ |
| 52 | Custom fee titles and fee types | 10:22 | ✅ One-time and optional fee heads. |
| 53 | Family fee view: every sibling's dues, paid together | 10:30, 12:15 | ❌ Payments are per student. |
| 54 | SMS all fee defaulters in a class | 10:58 | ❌ The defaulters report exists. |
| 55 | Bulk fee increase or decrease by percentage or amount | 11:08 | ❌ |
| 56 | Automatic payment receipt message to the parent | 13:30 | ❌ No payment event is published. |
| 57 | Admit cards generated from the exam timetable | 18:29 | ✅ STEP 2F-a: from the exam's papers, two to a sheet, with photo and roll number. |
| 58 | Tabulation sheet and position holders | 18:19 | ✅ STEP 2F-a: printable, landscape, with the top three (ties shared). |
| 59 | Send marks to parents | 18:38 | ❌ Parents get an in-app "results published" alert and can read results in the portal. |
| 60 | Combined result across several terms or tests, with remarks | 19:13–19:41 | ✅ STEP 2F-b: chosen published exams by weightage, per subject out of 100, with grade-band remarks, notes and a chart. Not yet in the portal. |
| 61 | Homework diary, in the parent and student apps | 20:02–20:23 | ❌ |
| 62 | Study material: documents, videos, video links | 20:33–20:49 | ❌ |
| 63 | Leave requests from parents, approved or rejected by the school | 5:27, 20:49 | ❌ |
| 64 | Messages and complaints from parents and the public | 7:00, 0:00 frame | ❌ |
| 65 | Editable SMS templates with name placeholders, plus send history | 21:07–21:35 | ◐ STEP 2G-a: send history with status and send again. Templates are fixed with fill-in fields (DLT needs them registered word for word). |
| 66 | Mobile push notifications | 21:35–21:53 | ❌ |
| 67 | School website management | 22:26 | ⛔ Out of scope. |
| 68 | Register biometric devices | 22:17 | ❌ Roadmap Phase 9 (design only). |
| 69 | Dashboard: gender split, class-wise strength and monthly collection per class | 2:06–3:00, 0:00 frame | ✅ STEP 2D-a: students and staff by gender, parents, a class-by-class table with today's register and the month's fees, twelve-month charts and a staff ring. |

### 4.3 Deliberately NOT in our current scope

Listed so their absence is a decision, not an oversight:

| Item | Why |
|---|---|
| School website builder / website management | Marketing bundle, not core product |
| Reseller programme | Business process, not software |
| Branded white-label mobile apps | Services offering |
| Native mobile apps | Responsive PWA first; the API is prepared for native later (roadmap Phase 14) |
| WhatsApp virtual assistant | Depends on a mature WhatsApp integration |
| Transport management | Removed from the roadmap by the product owner |
| Bus / GPS tracking | Removed from the roadmap by the product owner |

Biometric hardware was listed here in the first draft. It is now on the roadmap as a design
exercise (Phase 9), with no vendor chosen.

### 4.4 Marketing claims that are *operational*, not features

Worth separating, because it is easy to mistake these for things to "build":
256-bit TLS, AWS hosting, 30-minute backups, 99.9% uptime, DDoS/WAF protection.
These are deployment concerns, handled in `IMPLEMENTATION_PLAN.md`.

---

## 5. Screen inventory

**Read this section as the original design proposal, not a transcription.** Only one frame
of the reference was observable (see section 3). Each screen's *existence* is justified by an
evidenced module; its *contents* are our design. Some routes as built differ from this
proposal (for example, fee collection is `/fees`, not `/fees/collect`); `router.tsx` is the
source of truth.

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

The reference's header (frame at 0:00) has exactly this shape: student search, language
selector, campus selector, notification icons and the signed-in role.

### 5.3 Core authenticated screens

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

The reference's parent app (4:53–5:37) shows children, dues, attendance, payments,
timetable, marks, homework diary and leave requests. Ours covers the first six; the diary and
leave requests are rows 61 and 63.

### 5.5 Platform (our operator) screens

Not visible in the reference's customer-facing demo, but required to run a SaaS. **Not yet
built:** the platform operator account is bootstrapped, but there are no platform endpoints
or screens.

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

The demo narration repeats the campus claim (1:56): a super admin manages every campus from
one login, while each campus otherwise has its own database, users, teachers and students.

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

**Status:** school-level isolation is built and tested at three layers: Hibernate
`@TenantId`, PostgreSQL row-level security, and a test that fails the build for any tenant
table without a policy. Campus-level scoping of *users* (row 28) is not built.

---

## 7. Roles observed

The vendor states the role list twice, consistently:

> "Administrator, Teacher, Accountant, Management Staff, Parent, Student"
>
> "separate accounts for Teacher, Admin, Accountant, Student & Parent — each with their own tailored features and access permissions"

The demo confirms it (0:43): admin, teacher, accountant, parent and student logins. A
teacher's session is shown with a deliberately narrow menu (0:53): their class list,
attendance, marks entry, study material, diary and online classes. Several accountant
logins can coexist, including one per campus, and each payment records who received it
(6:50).

Mapped to our system:

| Our role | In reference | Seeded in our database? |
|---|---|---|
| `SUPER_ADMIN` | Yes — manages all campuses (1:56, 22:08) | ✅ |
| `SCHOOL_ADMIN` | Yes — Administrator | ✅ |
| `CAMPUS_ADMIN` | implied by multi-campus | ❌ Not yet — needs campus-scoped users (row 28) |
| `ACCOUNTANT` | Yes — Accountant | ✅ |
| `TEACHER` | Yes — Teacher | ✅ |
| `STAFF` | Yes — Management Staff | ✅ |
| `STUDENT` | Yes — Student | ✅ |
| `PARENT` | Yes — Parent | ✅ |

---

## 8. Printable documents

The reference sells these as a differentiator ("Real reports and designs"). They are
genuinely hard to retrofit, because they impose layout, numbering, and localisation
requirements on the data model.

From the vendor's catalogue: student marksheet · student ID card · fee voucher · fee
receipt · thermal-printer voucher · parent voucher (multi-child) · family fee report ·
leaving certificate · experience certificate · birthday card.

The demo adds detail on several:

| Document | Video | What it contains |
|---|---|---|
| Student / staff ID card | 5:47–6:23 | Generated for a whole class at once, with a barcode that later drives attendance; background configurable separately for student and staff cards |
| Fee voucher | 11:17–12:07 | Multi-copy, or three students to a page to save paper; month, previous arrears, subtotal, the school's bank details and a barcode for the bank |
| Admission form | 3:44 | Blank forms printed per class |
| Birthday card | 4:35 | For students with a birthday that day |
| Salary slip | 14:46–15:05 | With bonus and deductions |
| Admit card | 18:29 | Generated from the exam timetable |
| Tabulation sheet | 18:19 | Whole-class marks with position holders |
| Marksheet | 18:45–19:13 | Subject-wise percentage, pass/fail, grade and a chart |
| Combined result | 19:13–19:41 | Several terms together, with remarks and a chart |
| Certificates | 19:51 | Per student, for any class |
| Day-end balance sheet | 16:59–17:51 | Per accountant: income minus expenses equals cash in hand |

**Implication:** invoices, receipts, and certificates need **stable, human-readable,
per-school sequential numbers** (for example `INV-2026-000451`) generated server-side and
never reused. That is a schema decision, so it is made in `DATABASE_DESIGN.md`, not later.

**Status:** the numbering is built (`number_sequences`: admission, employee, invoice and
receipt numbers). None of the documents above can be printed yet; ID cards and report cards
are roadmap Phases 3 and 4.

We design our own layouts. We do not copy theirs.

---

## 9. What we intentionally do differently

| Reference | Ours | Why |
|---|---|---|
| Schema-per-tenant | Shared schema + Hibernate `@TenantId` + PostgreSQL RLS | Simpler to operate and test as a small team; isolation is still database-enforced. Migration path documented (ADR-002) |
| SMS as the default alert channel, via an Android-phone gateway | In-app notifications first; SMS, WhatsApp and email as adapters behind one channel port | The phone-gateway approach is fragile and does not scale, and an adapter can be swapped without touching what raises the alert |
| Monthly fee typed into each student's admission form | Per-class fee structures, with per-student concessions | One change to a structure reprices a class; per-student amounts drift |
| Mistakes corrected by editing payments (not shown otherwise) | Payments are never edited; a reversal posts a counter-entry | Money needs a trail a school can audit |
| Native mobile app | Responsive PWA first | One codebase; native only once revenue justifies it |
| Marketing-led security claims | Documented threat model + automated tenant-isolation tests | Claims we can actually prove |
| MySQL-era design (assumed) | PostgreSQL | RLS, partial indexes, `jsonb`, stronger constraints |

---

## 10. Open questions for the product owner

Raised by this analysis; status as of 2026-09-28.

1. **Market — still open, and now urgent.** Pakistan (Rs., Easypaisa/JazzCash, Urdu, local
   board result formats), or India / Gulf / global? The roadmap now names Kannada and Hindi and
   UPI, which points to India, but new schools still default to PKR and `Asia/Karachi`, the
   signup form cannot change either, and amounts display without a currency symbol in
   Western digit grouping. Needs deciding before i18n (Phase 8) and online payments (Phase 10).
2. **Campus isolation depth — still open.** Should a chain's head office see consolidated
   reporting across campuses, or is each campus fully walled off? The reference walls each
   campus off (section 6).
3. **Grading — answered.** Configurable per school through grade bands (EXM-6). But there is
   still no screen for a school to set its scale up; that is part of Phase 1.
4. **Accounting depth — answered for v1.** A simple income/expense ledger (built in Phase
   10). The reference goes further with day-end cash balancing per accountant (row 12).
5. **Payment gateway — answered (STEP 2C-b).** Razorpay, UPI only, each school its own
   account and keys; built and tested in test mode.

---

## 11. Summary of the comparison

Across the 69 capabilities in section 4, checked against the code on 2026-09-28:

| | Count |
|---|---|
| ✅ Built | 14 |
| ◐ Partly built | 16 |
| ❌ Not built | 36 |
| ⛔ Deliberately out of scope | 3 |

An earlier estimate, made from module names alone, put 18 of the first 40 as built. The
transcript shows sub-features inside several of those modules (barcode attendance, exam
timetables, extra administrators), so a few moved to partly built. That reflects better
evidence, not lost functionality.

Section 12 goes one level deeper, to individual fields and columns. It found two **dead
ends**: fee setup and grading scales exist in the backend but have no screen, so a school
set up through the UI can neither bill nor grade (section 12.2). Fixing those comes before
any new module.

### Covered by the current roadmap

ID cards (row 21) · printable marksheets and report cards (18) · online payment by UPI (8) ·
WhatsApp alerts (23) · staff attendance and biometric design (4, 68) · language selector (42) ·
mobile readiness (30).

### Not on the roadmap, highest value first

These appear in the reference and are missing from both our build and our plan:

1. **Payroll and staff loans** (rows 14, 15). The vendor gives them dedicated demo videos,
   and the demo spends about 90 seconds on them. They depend on staff attendance (row 4).
2. **Student promotion** (row 40). Every school needs it at year end.
3. **Parent engagement in the portal:** homework diary, study material and leave requests
   (rows 61–63). These are what give parents a reason to open the app daily.
4. **Admissions pipeline:** enquiries, requests and bulk spreadsheet admission (rows 43–46).
5. **SMS alerts and templates** (rows 25, 65). The reference relies on SMS for absence,
   payment and marks.
6. **Printable fee vouchers and family fee handling:** paying for siblings together, and
   bulk fee changes (rows 6, 53, 55).
7. **Certificates** (row 20). In Indian schools the Transfer Certificate is a legal document.
8. **Audit trail** (row 39). The original plan reserved a migration for it; that version
   number went to the portal instead.
9. **Global student search and export to Excel/PDF** (rows 41, 47).

### Where we are already ahead of the demo

- Payments are reversed by counter-entry rather than edited, so the ledger keeps its history.
- Tenant isolation is enforced by the database and tested in the build (section 6).
- A teacher cannot be double-booked in the timetable; the database refuses it.
- Grading is configurable per school, and unpublished results stay hidden from families.
- Password reset works by email, and the office can issue temporary passwords.

---

## 12. Screen-by-screen comparison: fields and columns

### 12.1 Source and method

**Reference:** `School_SaaS_Reference_Screens.md`, a frame-by-frame review of the same demo at
1080p, supplied by the product owner on 2026-09-28. It currently lives in the owner's
Downloads folder, not in this repository. The "§" numbers below are its section numbers.

**Ours:** read from the code on 2026-09-28, not from the plan:
- the fields each form renders and the columns each table renders;
- the fields each entity and API request carries;
- the columns each report produces.

**Legend:** ✅ we have it · ◐ partly · ❌ missing · ⛔ deliberately out of scope ·
🗄 stored in our database or accepted by our API, but **not shown on any screen**.

### 12.2 Two dead ends

Both follow the same pattern: the backend and the frontend API client support the feature,
but no page, route or menu item uses it.

> **STEP 1 (2026-09-28): both fixed.** Fee setup is at *Finance → Fee setup* (fee heads,
> class fees, concessions) and the grading scale at *Academics → Grading scale*, with CBSE
> and Karnataka State Board presets. The text below records what was found.

1. **Fee setup has no screen.** Fee heads, fee structures and concessions have endpoints
   and client functions, but nothing in the UI calls them. The Invoices page's empty state
   tells the user to set up fee structures first, and there is nowhere to do that. A school
   set up only through the UI therefore cannot generate a single invoice, so it has nothing
   to collect. This is the most likely cause of the fee problem reported in Phase 1: the
   Phase 1 diagnosis created its fee setup through the API, which skips this step.
2. **Grade bands have no screen** (found in the Phase 1 diagnosis), so grades never appear.

Holidays follow the same pattern: an API, but no screen.

### 12.3 Stored but never shown (the cheapest wins)

STEP 1 closed the rows marked **✅ STEP 1**; the rest remain.

| Data | Where it lives | What's missing |
|---|---|---|
| Guardian alternate phone, address, emergency-contact flag | `guardians` / `student_guardian`; accepted by the guardian API | ✅ STEP 1: alternate phone and address on Add guardian and on the student profile; parents on file are found by phone. Emergency-contact flag still not on the admit form. The guardian national ID was **removed** (owner decision; V17 drops the column). |
| Student nationality, religion and photo | `students` | ✅ STEP 1: nationality and religion in the form and profile. STEP 2B: photo upload on the profile, shown in the student list; not yet in the parent portal. |
| Staff photo | `staff` | ✅ STEP 2E-a: upload, replace and remove on the staff profile; shown on the ID card and on every scan. `photoUrl` is no longer accepted in the staff form request |
| School logo | `schools.logo_url` | ✅ STEP 1: upload, preview and remove on School profile (PNG/JPEG/WebP, 2 MB, served only to signed-in users of the school). Not yet on printouts. |
| Late fee on an invoice | `invoices.fine_amount` | ✅ STEP 2C: set by the school's late-fee rule (fixed or per day, grace days, cap), nightly and when the rule is saved; waivable per invoice with a reason. |
| Teacher remarks per mark | `exam_results.remarks` | ✅ STEP 1: a remark per student on marks entry; returned with results and shown in the parent/student portal |
| Who received each payment | `payments.received_by` | ✅ STEP 1: "received by" on receipts. STEP 2C: totals per collector on the daily collection sheet. |
| Expense vendor and reference number | `expenses` | The expense form doesn't ask for them |
| Invoice discount and paid amount | `invoices` | ✅ STEP 1: paid, discount and late fee on the invoice list when non-zero |
| Payment date | `payments.payment_date` | ✅ STEP 2C: "Date received" on the collection form, today by default, never in the future |
| Section, when generating invoices | Generation API | ✅ STEP 2C: section choice on the form |

### 12.4 Every reference screen, and what is missing

| # | Reference screen (§, time) | Ours | Missing |
|---|---|---|---|
| 1 | Top bar and shell (§0, 0:00) | ◐ | STEP 2A added student search, a campus selector (schools with more than one campus) and the current session (switchable by academics managers). Still missing: language selector, request/message/leave badges, school logo in the shell. |
| 2 | Standard list page (§0) | ◐ | STEP 2A: rows per page (10/25/50/100) and CSV, Excel and Print/PDF on Students, Staff, Invoices, Receipts and Defaulters. Students (2026-10-02, button 2026-10-03): one small "Actions" icon button per row in its own last column (view, edit, reset portal password), rather than a row of buttons, and sorting by name, admission no., class and age; compact columns on wide screens (2026-10-06): narrow Admission no., Class and Age, the spare width to Student and Primary guardian; coloured View, Edit and Reset password buttons when the table has room (words, then icons, then the "⋯" menu). Other lists are still to come. |
| 3 | Standard filter bar (§0) | ✅ | STEP 2A: Campus → Class → Section on Students, Invoices, Receipts and Defaulters (campus on Staff). |
| 4 | Running-session selector (§0) | ◐ | STEP 2A: the current session in the header, switchable by academics managers. Viewing a past session per user is not built. |
| 5 | Admin dashboard (§1, 2:06) | ✅ | STEP 2D-a; detail in 12.5.1 |
| 6 | Teacher dashboard (§1, 0:53) | ◐ | Class counts with gender split, latest admissions, present/absent chart, links to study material, diary, online classes, video tutorials and support chat |
| 7 | Accountant dashboard (§1, 6:32) | ◐ | Figures per accountant, today's income and expense, charts. Our figures are school-wide. |
| 8 | Global student search results (§2, 1:28) | ❌ | The whole screen: roll, photo, name, parent, class, section, campus, parent phone; Generate ID, Dues & Payments, View Profile, Actions |
| 9 | Admit student (§3, 3:18) | ◐ | Detail in 12.5.2 |
| 10 | Admit bulk students (§3, 3:26) | ✅ | STEP 2B-b: class and section, file upload, sample file with instructions, a preview, import. Parent portal logins are not created in bulk (owner decision). |
| 11 | Admission requests (§3) | ❌ | Requests from the app or website, approved here, with a count badge |
| 12 | Admission inquiries (§3) | ❌ | Saved enquiries, converted to an admission in one step, SMS to enquirers |
| 13 | Print admission forms (§3) | ❌ | Bulk print by campus, class, section and range |
| 14 | Student information (§4, 3:57) | ◐ | Detail in 12.5.3 |
| 15 | Student promotion (§4, 4:26) | ✅ | STEP 2B: class + section to class + section, list with ticks, confirm, result with skips |
| 16 | Student birthdays (§4, 4:35) | ❌ | Today's birthdays with photo, parent, class and section; wish by SMS; print a card |
| 17 | Student transfer between campuses (§4, 4:44) | ❌ | We transfer between sections only |
| 18 | Manage parent accounts (§5, 4:53) | ❌ | A list of every parent (ID, name, email, phone, profile, options) and Add New Parent. Parents are reachable only through each student today. We will not show a national ID column (owner decision). |
| 19 | Parent account requests (§5) | ❌ | Requests with a count badge |
| 20 | Sibling linking (§5 uses a national ID) | ✅ | STEP 1: siblings are linked by the parent's phone number, which the clerk confirms. No national ID (owner decision). |
| 21 | Parent mobile app (§5, 5:01) | ◐ | Online classes, homework diary, leave application. Our portal has due amount, children, attendance, payments, timetable, marks and notices. |
| 22 | ID card printing (§6, 5:47) | ❌ | Roadmap Phase 3. Front: logo, school name, photo, name, roll-ID barcode. Back: campus, class, student ID, father's name, emergency contact, school address/phone/email. A whole class at once, 4 cards per A4 page. |
| 23 | ID card settings (§6) | ❌ | Background artwork, separately for student and staff cards |
| 24 | Manual student attendance (§7, 7:18) | ◐ | A manual/digital type choice, and an automatic SMS to the absent child's parent. We send an in-app alert to guardians with portal accounts and a WhatsApp or SMS to the primary guardian (STEP 2G-a), when enabled. |
| 25 | Digital (barcode) attendance (§7, 8:14) | ◐ | STEP 2E-a, staff only: a phone camera reads the QR code on the ID card, continuously, with no save button. No USB scanner. Students stay manual (owner decision) |
| 26 | Staff attendance (§7, 8:39) | ◐ | STEP 2E-a: date; status per person (present, late, half day, absent, on leave); entry time and whether it was scanned; mark everyone not marked as absent. Campus and category filters and notifying late staff are not done |
| 27 | Online class management (§8, 8:49) | ❌ | Topic, start time, password, class, section, date, timing, created by, join, approve, delete, add |
| 28 | Timetable management (§8, 9:07) | ◐ | Printing. Section grid, teacher view and bell schedule exist, with clash prevention. |
| 29 | Fee types (fee heads) (§9) | ❌ 🗄 | The screen itself. The API exists (12.2). |
| 30 | Fee structures (§9) | ❌ 🗄 | The screen itself. The API exists (12.2). The reference stores the fee on each student instead. |
| 31 | Generate monthly fee (§9, 9:26) | ◐ | Detail in 12.5.4 |
| 32 | Generate custom / transport fee (§9, 10:22) | ❌ | Custom fees need fee heads, which have no screen. Transport is ⛔. |
| 33 | Family credit system (§9, 9:54) | ❌ | Per-parent credit, top-up, and automatic settlement of newly generated fees |
| 34 | Family fee calculator (§9, 10:39) | ❌ | Find every sibling's unpaid invoices by the guardian's ID, then pay or print them together |
| 35 | Direct payment (§9) | ❌ | We refuse a payment when there is no open invoice |
| 36 | SMS to fee defaulters (§9) | ❌ | A whole class at once |
| 37 | Daily balance sheet (§9, 17:16) | ✅ | STEP 2C: date and campus; payments by collector and method. STEP 2D-c: expenses, staff loan repayments, cash for the day per person to hand over, signature lines |
| 38 | Deleted fees (§9) | ◐ | Invoices are voided with a reason and never deleted, but no page lists them as an audit |
| 39 | Fee increment / decrement (§9) | ❌ | Bulk change by percentage or amount |
| 40 | Discounted students (§9) | ❌ 🗄 | Concessions exist in the API; no screen |
| 41 | Print fee vouchers (§9, 11:27) | ✅ | STEP 2C: one voucher, or every unpaid voucher for a month by campus, class or section |
| 42 | Fee payment (§9, 12:15) | ◐ | Detail in 12.5.5 |
| 43 | Expense management (§10, 13:54) | ✅ | Vendor and reference number are stored but not in the form |
| 44 | Staff salary management (§10, 14:27) | ◐ | STEP 2E-b: generate by month; slip number, photo, name, month, present, absent, late, half day, leave, basic, net, status; bonuses and deductions; issue, pay, cancel; print one or the month. Loan repayments deducted automatically (STEP 2E-c). No notice to the employee |
| 45 | Salary generation settings (§10) | ✅ | STEP 2E-b: a day's pay is basic ÷ days in the month or ÷ working days; optionally every N late arrivals cost a day |
| 46 | Teacher loan management (§10, 15:14) | ✅ | STEP 2E-c: requested, approved (school admins only), instalment, repaid, remaining, status, every deduction month by month; automatic deduction from salary, skip a month, repay by hand with a printed receipt. No staff self-service request |
| 47 | Reports hub (§11, 15:53) | ◐ | STEP 2D-b; detail in 12.5.6 |
| 48 | Accounts summary, day by day or month by month (§11) | ◐ | We total a date range; no rows per day or month and no profit/loss |
| 49 | Student attendance sheet (§11) | ◐ | Detail in 12.5.7 |
| 50 | Staff attendance report with entry time (§11) | ✅ | STEP 2E-d: in the report hub, a summary per person (present, late, half day, absent, leave, not marked, %, average entry time, scanned) and a day-by-day list with entry times; CSV export |
| 51 | Exam term list (§12) | ✅ | |
| 52 | Assign exam grades (§12) | ❌ 🗄 | The API exists; no screen (Phase 1) |
| 53 | Marks entry (§12) | ✅ | Teacher remarks |
| 54 | Teacher remarks (§12) | ✅ | Captured on marks entry (STEP 1); shown in the portal and printed on the marksheet (STEP 2F-a) |
| 55 | Exam timetable (§12) | ✅ | STEP 2F-a: a printable date sheet; papers take a time and a room |
| 56 | Tabulation sheet (§12) | ✅ | STEP 2F-a |
| 57 | Position holders (§12) | ✅ | STEP 2F-a: on the tabulation sheet |
| 58 | Print admit cards (§12) | ✅ | STEP 2F-a |
| 59 | Send marks by SMS (§12) | ❌ | Parents get an in-app "results published" alert and can read results in the portal |
| 60 | Print term marksheets (§12, 18:55) | ✅ | STEP 2F-a. Field detail in 12.5.8. |
| 61 | Final combined result card (§12, 19:13) | ✅ | STEP 2F-b: each exam's marks, combined, minimum, grade, remarks, result; total, percentage, position (school setting), attendance and a progress chart |
| 62 | Certificate printing and editable templates (§12, 19:51) | ❌ | Including a Transfer Certificate template for India |
| 63 | Daily homework diary (§13, 20:02) | ❌ | Campus, class, section, date; one entry per subject; shown in the portal; send to the class |
| 64 | Study materials – LMS (§13, 20:33) | ❌ | Code, title, description, subject, uploader, date, file type, file or link, view/download, delete |
| 65 | Leave management (§13, 20:49) | ❌ | Request ID, student, requested by, reason, from, to, status, approve/reject |
| 66 | SMS management and history (§13, 20:58) | ◐ | STEP 2G-a: history with status and send again, today against a daily limit and this month's count. Not yet: sending to any numbers, staff, or a balance check |
| 67 | SMS templates with tags (§13) | ❌ | One template per event, with name and class placeholders |
| 68 | Mobile app push notifications (§13, 21:35) | ❌ | We have the in-app inbox |
| 69 | Email alerts (§13) | ❌ | We send password-reset email only |
| 70 | School noticeboard (§13) | ◐ | Images on notices |
| 71 | Manage campuses (§13) | ✅ | |
| 72 | Admin roles management (§13, 22:08) | ◐ | An admin list with "admin of campus" and super/campus-admin type, reset password, Add New Admin. Today a staff member can be given the School administrator role from the staff form. |
| 73 | Public messages / complaints (§13, 7:00) | ❌ | |
| 74 | Transport (§13) | ⛔ | |
| 75 | Manage biometric devices (§13) | ❌ | Roadmap Phase 9 (design only) |
| 76 | Website management (§13) | ⛔ | |
| 77 | Stock and inventory with point of sale (§13, 18:00) | ❌ | Categories, products and stock, bulk add, barcodes, point of sale |

### 12.5 Field and column detail for the screens we have

#### 12.5.1 Admin dashboard (§1)

| Reference | Ours |
|---|---|
| Dues: count and amount | ✅ STEP 2D-a |
| Income today / this month / this year | ✅ STEP 2D-a; the year is the financial year from 1 April |
| Profit this month | ✅ STEP 2D-a, as "Net": collected minus spent, deliberately not called profit |
| Expense today / this month / this year | ✅ STEP 2D-a |
| Month-wise paid/unpaid chart | ✅ STEP 2D-a, twelve billing months |
| Total students, with boys/girls | ✅ STEP 2D-a |
| Parents registered | ✅ STEP 2D-a, with how many have a portal login |
| Staff, with male/female | ✅ STEP 2D-a |
| Present students today, with % | ✅ STEP 2D-a: students present of the strength, and classes not taken |
| Class-wise table: strength, present, absent, on leave, expected, generated, paid, balance, totals | ◐ STEP 2D-a: strength, present, absent, leave, not marked, billed, paid, balance, totals. No "expected" |
| Month-wise income chart; staff attendance donut | ✅ STEP 2D-a (collected against spent; today's staff ring) |
| Figures update after each payment or expense | ✅ Verified in Phase 1 |

Ours also shows collected against billed, collected by method, recent payments, the notice
board, a setup checklist, plan and usage, and five quick actions.

#### 12.5.2 Admit student form (§3)

| Reference field | Ours |
|---|---|
| Name | ✅ First and last name |
| Gender, date of birth | ✅ |
| Photo upload | ❌ 🗄 |
| Father's name | ◐ A guardian with a name and a relationship |
| Father's national ID | ⛔ Not kept (owner decision) |
| Father's email, father's phone | ✅ |
| Mother's phone | ◐ Add her as a second guardian |
| Religion | ❌ 🗄 |
| Home address | ✅ |
| Monthly fee | By design, no: fees come from the class fee structure (section 9). That structure needs a screen first (12.2). |
| Discounted student? | ❌ 🗄 Concessions have no screen |
| Transport route | ⛔ |
| Student code (automatic) | ✅ Admission number |
| Campus | ✅ |
| Class and section | ◐ Enrolment is a separate step on the section roster |

Ours also asks for admission date, blood group, city and the guardian's occupation.

#### 12.5.3 Student information list (§4)

| Reference | Ours |
|---|---|
| Filters: campus, class, section | ❌ |
| Filter: active / inactive | ✅ Five statuses. We also filter by gender and search by text. |
| Column: roll ID | ◐ Admission number. The roll number is stored on the enrolment but not shown. |
| Columns: photo, class, section | ❌ |
| Columns: name, parent name, parent phone | ✅ |
| Column: campus | ◐ Shown in the row, but not a filter |
| Row buttons: Generate ID | ❌ |
| Row buttons: Reset Password | ◐ On the profile's portal-access panel |
| Row buttons: View Profile | ✅ The row opens the profile |
| Row buttons: edit / delete / deactivate | ◐ On the profile only |

Ours also shows age and status.

#### 12.5.4 Generate monthly fee (§9)

| Reference field | Ours |
|---|---|
| Campus | ❌ |
| Class | ✅ |
| Section | ◐ The API accepts it; the form offers class only |
| Fee month and year | ✅ Billing period |
| Due date | ◐ Taken from the structure's due day, not entered |
| Late fee | ✅ STEP 2C: the school's rule, in Fee setup |
| Warning when already generated | ✅ |

Ours also asks for the issue date and reports how many invoices were generated, how many
students were already invoiced, and how many had no fee structure.

#### 12.5.5 Fee payment and fee vouchers (§9)

| Reference | Ours |
|---|---|
| Search by student name or roll | ✅ Name or admission number |
| Cross-campus search; search by guardian ID | ◐ Search covers every campus, and a parent's phone finds their children (STEP 2A). No guardian ID (owner decision). |
| Invoice columns: roll, parent | ❌ |
| Invoice column: student | ◐ The selected student, in the header |
| Invoice column: fee title | ◐ Billing period and invoice number |
| Invoice column: total | ✅ |
| Invoice columns: discount, late fee, paid | ◐ Late fee (or "waived") on each invoice at the counter (STEP 2C); discount and paid on the invoice list |
| Invoice columns: due, status | ✅ |
| Row button: Print Receipt | ✅ STEP 2C: after saving, on recent receipts, and on the Receipts list |
| Row button: Take Payment | ◐ One payment form per student, allocated oldest invoice first |
| Payments history | ✅ The six most recent receipts, with reversals marked |
| Take payment: total due, partial payment, method | ✅ Cash, cheque, bank transfer, card, online/UPI; parents can also pay by UPI online (STEP 2C-b) |
| Take payment: late fee, discount | ◐ The late fee comes from the rule, not typed at the counter; a counter discount is not done |
| Take payment: date | ✅ STEP 2C |
| Take payment: SMS yes/no | ❌ |
| Reference number | ✅ Ours only |
| Message to the parent after saving | ❌ |
| Dashboard updates after saving | ✅ |

**The printed voucher (STEP 2C).** Printed: parent, bank and school copies; logo, school
name and address; voucher number, month, issue and due dates; student, admission number,
class, section and roll; each fee line, subtotal, concession, late fee and amount already
paid; the balance in figures and in words; the amount payable from the first late day; the
late-fee rule in words; bank name, branch, account, IFSC and UPI ID; the school's own note;
depositor and stamp lines. Still missing: arrears on one voucher (older months stay separate
invoices), "valid till", and three students to a page. No barcode, by decision.

#### 12.5.6 Reports hub (§11)

| Reference report | Ours |
|---|---|
| Fee defaulter | ✅ Defaulters: admission no, student, class, guardian phone, invoices, total due, 0–30, 31–60, 61–90, over 90 days, oldest (days) |
| Income / detailed income | ✅ Fee collection: receipt no, date, admission no, student, method, reference, status, amount. Fee income only, and no "received by" column 🗄. |
| Expense | ✅ STEP 2D-b: every expense over a period with who recorded it; by category |
| List of paid invoices | ✅ STEP 2D-b: with the day each was settled; by class |
| Discount | ✅ STEP 2D-b: concessions and waived late fees with the reason (amounts kept from V25) |
| Accounts summary | ✅ STEP 2D-b: fees, loan repayments, expenses and net, month by month |
| Salary | ✅ STEP 2D-b: a month's slips with attendance and pay |
| Admission date | ✅ STEP 2D-b: admitted between two dates, with class and a parent's phone |
| Student information | ✅ Student list: admission no, name, class, section, roll no, gender, status, phone, admitted on |
| Attendance (students) | ✅ Attendance summary: present, absent, late, half day, excused, days counted, % |
| Attendance (staff) | ✅ Staff attendance summary, and day by day with entry time (STEP 2E-d) |
| Balance sheet per account | ❌ |
| Formats: Excel, CSV, PDF, Print | ✅ STEP 2D-b: CSV (every row), Excel and print or PDF (the rows on screen) |

Ours also has a result summary report: rank, marks, out of, %, grade, passed, failed,
absent, result.

#### 12.5.7 Student attendance sheet (§11)

| Reference | Ours (monthly register) |
|---|---|
| School header, campus | ❌ |
| Class, section, month | ✅ |
| Columns: roll, parent | ❌ |
| Columns: student, days 1–31 | ✅ |
| Codes P, A, L | ✅ |
| Code H = holiday | ✅ Resolved in STEP 1: half day is now **HD**, so H is free to mean holiday |
| Code S = Sunday / weekly off | ❌ |
| Present and absent day totals | ◐ A tally per status, plus % |
| Print | ❌ |

Ours also has E for excused.

#### 12.5.8 Term marksheet (§12), compared with our result data

| Reference | Ours |
|---|---|
| Student, class, section | ✅ |
| Roll | ✅ STEP 2F-a: roll number and admission number |
| Parent, campus, photo | ◐ STEP 2F-a: photo; parent and campus not printed |
| Session | ◐ Implied by the exam |
| Per subject: subject, obtained, total, minimum, percentage, pass/fail | ✅ |
| Per subject: highest in class | ✅ STEP 2F-a: highest in the section |
| Per subject: teacher remarks | ✅ STEP 2F-a: under "Teachers' remarks" |
| Per subject: attendance | ◐ STEP 2F-a: overall attendance for the session to the exam's end, not per subject |
| Summary: total obtained, total marks, percentage, status, final result | ✅ |
| Summary: position | ✅ Section and class rank |
| Summary: grade | ✅ Once grade bands exist (Phase 1) |
| Summary: passing marks overall | ❌ |
| Progress chart; stamp, signature, print date | ◐ STEP 2F-a: signature lines and print date; no chart or stamp |

### 12.6 The report's design ideas (§14): where we stand

| # | Idea | Ours |
|---|---|---|
| 1 | Academic-session selector scoping the whole app | ◐ STEP 2A: the current session is in the header, and an academics manager can switch it for the school (with a warning). Browsing a past session per user is not built. |
| 2 | One list component with export | ✅ STEP 2A: one DataTable with rows per page and CSV/Excel/Print-PDF export of every matching row (up to 5,000) |
| 3 | One filter-bar pattern | ✅ STEP 2A: Campus → Class → Section on Students, Invoices, Receipts and Defaulters (campus only on Staff); class and section mean the current enrolment everywhere |
| 4 | Monthly fee stored on the student | ⛔ By design we use class structures plus concessions (section 9); both now have a screen (STEP 1) |
| 5 | Guardian ID as the family key | ✅ STEP 1, adapted: the family key is the parent's mobile number (last ten digits, however typed), and the clerk confirms the link. No ID number is kept (owner decision). |
| 6 | Barcodes on ID cards and vouchers | ◐ Owner decision changed 2026-09-29: staff ID cards carry a QR code for check-in (STEP 2E-a). Student attendance stays manual; vouchers carry no barcode |
| 7 | Event SMS templates and per-action notify toggles | ◐ STEP 2G-a: a switch and a channel per alert; fixed templates |
| 8 | Per-accountant figures and a daily cash sheet | ✅ STEP 2C and 2D-c: per collector and method, then each person's cash for the day (fees and loan repayments in, expenses out), printable with signatures |
| 9 | Attendance drives salary; loans deducted automatically | ✅ Attendance drives salary (STEP 2E-b); loan instalments come off each slip (STEP 2E-c) |
| 10 | Audit-style pages ("Deleted Fees") | ◐ Voids keep a reason and reversals are counter-entries; there's no audit page or log |

### 12.7 The report's India changes (§15): where we stand

| Change | Ours |
|---|---|
| INR with Indian grouping (1,00,000) | ✅ STEP 1: new schools default to INR; every amount shows the school's symbol, rupees in lakh/crore grouping (₹1,00,000.00) |
| Asia/Kolkata time zone | ✅ STEP 1: the default for new schools (locale en-IN); existing schools keep theirs |
| UPI / Razorpay | ✅ STEP 2C-b (test mode) |
| Transfer Certificate template | ❌ |
| Guardian mobile or a non-Aadhaar ID instead of CNIC | ✅ Mobile number only. No ID number is recorded (owner decision, V17). |
| English / Hindi / Kannada | ❌ Roadmap Phase 8 |
| CBSE and state-board grade bands | ✅ STEP 1: Grading scale screen with CBSE 9-point and Karnataka State Board presets, editable per school |
