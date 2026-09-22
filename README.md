# School Management SaaS

A multi-tenant school management platform. Multiple schools use one deployment,
with each school's data isolated from every other school's.

**Status:** Phase 14 of 17 complete. Students, staff, academics, attendance, fees, exams,
notices, timetable and reports are built and working against the real API. Still to come:
the cross-cutting frontend pass, the security review and production preparation — so it is
not yet ready to deploy.

---

## Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript 6, Vite 8, Tailwind CSS 4, React Router 7, Axios, TanStack Query |
| Backend | Java 25, Spring Boot 4.1.1, Spring Data JPA, Hibernate 7, Bean Validation |
| Database | PostgreSQL 18, Flyway migrations |
| Testing | JUnit 5, MockMvc, Vitest, React Testing Library |

---

## Prerequisites

- JDK 25 (or 17+)
- Node.js 20+
- PostgreSQL 18, running, with a database named `school_management`
- Maven 3.9+ (or use the bundled `mvnw`)

---

## Setup

```bash
git clone <repo-url>
cd school-management-saas

cp .env.example .env
```

Edit `.env` and set `DB_PASSWORD` to your PostgreSQL password.

`.env` is git-ignored and must never be committed. `.env.example` holds
placeholders only.

The schema is created by Flyway on startup. **Do not create tables by hand.**

---

## Running

Two terminals.

**Backend** (port 8080):

```bash
cd backend
./mvnw spring-boot:run
```

**Frontend** (port 5173):

```bash
cd frontend
npm install     # first time only
npm run dev
```

Then open <http://localhost:5173>.

| URL | Purpose |
|---|---|
| <http://localhost:5173> | Application |
| <http://localhost:8080/api/v1/system/info> | Service metadata |
| <http://localhost:8080/actuator/health> | Health, including database |
| <http://localhost:8080/swagger-ui.html> | API docs (local profile only) |

---

## Testing

```bash
cd backend && ./mvnw test
cd frontend && npm test
```

---

## Project layout

```
school-management-saas/
├── .env                  git-ignored, real secrets
├── .env.example          committed, placeholders only
├── docker-compose.yml    PostgreSQL for CI; not needed locally
├── docs/                 architecture, database, API, plan, guide
├── backend/
│   └── src/main/
│       ├── java/com/schoolmanagement/
│       │   ├── common/   errors, DTOs, auditing
│       │   ├── config/   Spring configuration
│       │   └── system/   service metadata
│       └── resources/db/migration/   Flyway migrations
└── frontend/
    └── src/
        ├── api/          Axios client, typed endpoints
        ├── app/          router, query client
        ├── components/   ui primitives, layout
        ├── features/     one folder per feature
        └── lib/          helpers
```

---

## Documentation

| Document | Contents |
|---|---|
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | Why the system is built this way, plus decision records |
| [docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md) | Tables, constraints, tenant isolation |
| [docs/API_DESIGN.md](docs/API_DESIGN.md) | Endpoints, error contract, conventions |
| [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) | Phase plan and progress |
| [docs/DEVELOPMENT_GUIDE.md](docs/DEVELOPMENT_GUIDE.md) | How to run, extend and troubleshoot |
| [docs/PRODUCT_REQUIREMENTS.md](docs/PRODUCT_REQUIREMENTS.md) | What the product should do |
| [docs/REFERENCE_ANALYSIS.md](docs/REFERENCE_ANALYSIS.md) | Analysis of the reference product |

---

## Security

Never commit secrets. `.env` is git-ignored; verify with `git status` before
committing. Full rules in
[docs/DEVELOPMENT_GUIDE.md](docs/DEVELOPMENT_GUIDE.md).

---

## Licence

Proprietary. All rights reserved.
