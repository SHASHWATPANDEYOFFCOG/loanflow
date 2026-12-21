# LoanFlow

**A loan application and approval tracker with FairScore: explainable, cash-flow-based credit assessment for people who are new to credit.**

[![CI](https://github.com/SHASHWATPANDEYOFFCOG/loanflow/actions/workflows/ci.yml/badge.svg)](https://github.com/SHASHWATPANDEYOFFCOG/loanflow/actions/workflows/ci.yml) ![Java 17](https://img.shields.io/badge/Java-17-orange) ![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6db33f) ![Angular 20](https://img.shields.io/badge/Angular-20-dd0031) ![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791) ![Redis 7](https://img.shields.io/badge/Redis-7-d82c20) ![License MIT](https://img.shields.io/badge/license-MIT-blue)

![Applicant overview](docs/screenshots/02-applicant-overview.png)

## The problem

Millions of people in India earn regularly but have no credit bureau history. That includes students, gig and delivery workers, freelancers and small shop owners, and their income often arrives through UPI. Banks reject them, or push them towards risky instant-loan apps, usually without saying why.

## What LoanFlow does

| | |
|---|---|
| **FairScore** | Scores an applicant from 300 to 900 using cash-flow behaviour in a bank statement (CSV upload or a mock Account Aggregator fetch). It looks at income regularity, bill payments, savings, bounces, risky spending and EMI burden. |
| **Explainable** | Every score lists its factors, each factor's contribution in points, and a plain-language summary. |
| **Path to Yes** | A rejected applicant sees exactly what would make them eligible: the maximum affordable amount, the shortest affordable tenure, or the co-applicant income needed. |
| **What-if simulator** | Sliders for amount, tenure and co-applicant income. The EMI updates instantly, and eligibility and a simulated FairScore refresh from the API. |
| **Fair by design** | Gender, religion, caste, marital status, age and pincode are never collected for scoring. Every score is written to an audit log with its model version and inputs. |
| **Workflow** | A state machine with role-based transitions. Loans above ₹10,00,000 need a second, manager approval. |
| **No silent applications** | Every bank-side status has an SLA. A scheduler marks breaches, alerts staff, and reassigns work after twice the budget. |
| **Operations** | Officer review queue with server-side filters and sort, a manager dashboard, an SLA monitor, and admin screens for products, users and the audit log. |

## Architecture

```mermaid
flowchart LR
  subgraph Browser
    A[Angular 20 SPA<br/>standalone + signals]
  end
  subgraph Frontend container
    N[nginx<br/>static files + /api proxy]
  end
  subgraph Backend container
    C[REST controllers<br/>JWT + role checks]
    S[Services<br/>workflow, SLA, dashboard]
    F[FairScore engine<br/>categoriser + scorer + Path to Yes]
    M[LoanStateMachine]
    E[Async events<br/>notifications + email]
  end
  A --> N --> C
  C --> S
  S --> M
  S --> F
  S --> E
  S --> P[(PostgreSQL 16<br/>Flyway migrations)]
  S --> R[(Redis<br/>5-min cache)]
  E --> H[MailHog SMTP]
```

**Backend:** Spring Boot 3.5, Java 17, Spring Security with stateless JWT, Spring Data JPA (Hibernate 6), Flyway, Redis cache, MapStruct, Lombok, springdoc OpenAPI, Commons CSV. Tests use JUnit 5, Mockito, `@WebMvcTest`/`@DataJpaTest` slices, Testcontainers and JaCoCo.

**Frontend:** Angular 20 with standalone components, signals, OnPush change detection, the new control flow, lazy routes, functional guards and interceptors, Angular Material (menus, snackbars, tooltips), ng2-charts/Chart.js, and a custom SCSS design system. Tests use Karma and Jasmine.

**Delivery:** multi-stage Dockerfiles, a single `docker compose` stack (Postgres, Redis, MailHog, backend, frontend), and GitHub Actions CI that runs backend tests, the frontend tests and build, and the Docker builds.

### Loan workflow

```mermaid
stateDiagram-v2
  [*] --> DRAFT
  DRAFT --> SUBMITTED: applicant submits
  SUBMITTED --> UNDER_REVIEW: officer picks up
  UNDER_REVIEW --> MORE_INFO_REQUIRED: officer requests info
  MORE_INFO_REQUIRED --> SUBMITTED: applicant resubmits
  UNDER_REVIEW --> OFFICER_APPROVED: officer approves
  UNDER_REVIEW --> REJECTED: officer rejects
  OFFICER_APPROVED --> DISBURSED: manager disburses (≤ ₹10L)
  OFFICER_APPROVED --> MANAGER_APPROVED: manager approves (> ₹10L)
  OFFICER_APPROVED --> REJECTED: manager rejects (> ₹10L)
  MANAGER_APPROVED --> DISBURSED: manager disburses
  DISBURSED --> [*]
  REJECTED --> [*]
```

All transitions live in one class, `LoanStateMachine`. Each rule names its source and target status, the roles that may perform it, and an amount condition. An invalid move returns `409 INVALID_STATUS_TRANSITION`. The API also returns `allowedActions` for the current user, so the UI shows only the buttons that will work. Approvals need a comment, and rejections need a reason code.

SLA budgets (in the `sla_policies` table): SUBMITTED 24h, UNDER_REVIEW 48h, OFFICER_APPROVED 24h, MANAGER_APPROVED 48h.

### FairScore

```mermaid
flowchart LR
  CSV[Bank statement CSV<br/>or Account Aggregator] --> CAT[Categoriser<br/>salary, gig, UPI, rent,<br/>utility, EMI, betting…]
  CAT --> MET[Monthly metrics]
  MET --> SC[9 weighted factors<br/>piecewise-linear curves]
  SC --> OUT[Score 300–900 + band<br/>+ factor contributions<br/>+ plain-language summary]
  OUT --> ELIG{EMI ≤ 50%<br/>of income?}
  ELIG -- no --> P2Y[Path to Yes options]
  OUT --> AUD[(score_audit_log)]
```

`score = 600 + 300 × Σ(wᵢ·sᵢ) / Σwᵢ`, where each factor's normalised value sᵢ is between −1 and +1, so the score always lands between 300 and 900.

| Factor | Weight | | Band | Score |
|---|---|---|---|---|
| Payment bounces | 80 | | Excellent | ≥ 800 |
| Income consistency | 60 | | Good | ≥ 700 |
| Average monthly income | 50 | | Fair | ≥ 600 |
| Income stability | 50 | | Risky | < 600 |
| Bill payment regularity | 50 | | | |
| Risky spending (betting etc.) | 50 | | | |
| Savings ratio | 40 | | | |
| Existing EMI burden | 40 | | | |
| New EMI affordability | 40 | | | |

The weights, bands and categoriser keywords are configuration in `application.yml`, not code. The model version is stored with every score.

**Deliberately excluded:** gender, religion, caste, marital status, age, pincode and location. They are not fields on the scoring input, so they cannot leak into the score.

## Screenshots

| | |
|---|---|
| ![Login](docs/screenshots/01-login.png) | ![FairScore center](docs/screenshots/04-fairscore-center.png) |
| Sign in, with one-click demo accounts | FairScore center: gauge, factors, explanation |
| ![Wizard](docs/screenshots/19-wizard-fairscore-ready.png) | ![What-if](docs/screenshots/06-what-if.png) |
| Apply wizard: Account Aggregator fetch scored instantly | What-if simulator |
| ![Path to Yes](docs/screenshots/08-rejected-path-to-yes.png) | ![Timeline](docs/screenshots/22-applicant-timeline.png) |
| Rejected, with a Path to Yes | Application detail and timeline |
| ![Review queue](docs/screenshots/10-review-queue.png) | ![Review workspace](docs/screenshots/11-review-workspace.png) |
| Officer review queue | Officer review workspace |
| ![Manager dashboard](docs/screenshots/12-manager-dashboard.png) | ![SLA](docs/screenshots/14-sla-monitor.png) |
| Manager dashboard | SLA monitor |
| ![Admin audit](docs/screenshots/17-admin-audit.png) | <img src="docs/screenshots/18-mobile-overview.png" width="260" alt="Mobile"> |
| Admin score audit | Mobile layout |

More are in [docs/screenshots](docs/screenshots).

## Quick start (Docker)

You need Docker Desktop (or Docker Engine with the Compose plugin).

```bash
git clone https://github.com/SHASHWATPANDEYOFFCOG/loanflow.git
cd loanflow
cp .env.example .env
# edit .env: set DB_PASSWORD, and set JWT_SECRET to the output of: openssl rand -base64 48
docker compose up --build
```

| Service | URL |
|---|---|
| App | http://localhost:4200 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| MailHog (emails sent by the app) | http://localhost:8025 |

The first start runs Flyway migrations and seeds the demo data (`SEED_DEMO=true`).

### Demo accounts

The password for every demo account is **`Password@123`**. The login page also has one-click buttons.

| Email | Role | Story |
|---|---|---|
| `priya@loanflow.in` | Applicant | Salaried, strong cash flow, FairScore 864 (Excellent) |
| `arjun@loanflow.in` | Applicant | Gig worker with a draft; Account Aggregator fetch gives 780 (Good) |
| `karthik@loanflow.in` | Applicant | Irregular income and a stretched budget; once an officer rejects him, Path to Yes shows what would work |
| `officer@loanflow.in` | Loan officer | Review queue, pick up, approve, reject, request info |
| `officer2@loanflow.in` | Loan officer | Second officer, used for SLA reassignment |
| `manager@loanflow.in` | Manager | Dashboard, SLA monitor, second approval and disbursal |
| `admin@loanflow.in` | Admin | Products, users, audit log |

These are demo-only accounts that the seeder creates in a local database. Turn them off with `SEED_DEMO=false`.

## Local development

You need JDK 17+, Maven 3.9+ and Node 20+. Docker is not needed: the `dev` profile uses in-memory H2 in PostgreSQL mode and a simple in-memory cache.

```bash
# Backend: http://localhost:8080
cd backend
JWT_SECRET=$(openssl rand -base64 48) mvn spring-boot:run -Dspring-boot.run.profiles=dev

# Frontend: http://localhost:4200 (proxies /api to :8080)
cd frontend
npm ci
npm start
```

Useful environment variables (see [.env.example](.env.example)):

| Variable | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | none (required) | HMAC signing key, at least 32 bytes |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | none | PostgreSQL connection |
| `REDIS_HOST` | `localhost` | Cache |
| `CORS_ORIGINS` | `http://localhost:4200` | Allowed browser origins (comma-separated) |
| `SEED_DEMO` | `true` | Seed demo users and applications |
| `SPRING_PROFILES_ACTIVE=seed` + `SEED_RECORDS` | `50000` | Bulk-insert performance data |
| `PERF_BASELINE` | `false` | Run the original, unoptimised code paths (see [PERFORMANCE.md](PERFORMANCE.md)) |
| `SLA_SCHEDULER_ENABLED` | `true` | SLA check every 30 minutes |

## API

The full, interactive reference is Swagger UI at `/swagger-ui.html`, and the OpenAPI JSON is at `/v3/api-docs`. Every endpoint except auth, products and the EMI calculator needs `Authorization: Bearer <token>`.

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login`, `GET /api/auth/me`, `PUT /api/users/me` |
| Applications (applicant) | `POST /api/loans`, `PUT /api/loans/{id}`, `GET /api/loans/my`, `GET /api/loans/my/summary`, `GET /api/loans/{id}`, `GET /api/loans/{id}/history`, `POST /api/loans/{id}/submit` |
| Documents and statements | `POST/GET /api/loans/{id}/documents`, `GET /api/documents/{id}/download`, `POST /api/loans/{id}/statement` (CSV), `POST /api/loans/{id}/statement/account-aggregator` |
| FairScore | `GET /api/loans/{id}/fairscore`, `GET /api/loans/{id}/path-to-yes`, `POST /api/fairscore/what-if`, `GET /api/loans/emi`, `GET /api/loans/eligibility` |
| Workflow (staff) | `POST /api/loans/{id}/pick-up`, `/approve`, `/reject`, `/request-info`, `/disburse` |
| Review queue | `GET /api/review-queue` (filters: status, product, amount range, date range, free-text search, assignee or unassigned, SLA breached; server-side sort and paging) |
| Operations | `GET /api/dashboard/stats`, `GET /api/sla/overview`, `GET /api/sla/applications`, `POST /api/sla/check` |
| Notifications | `GET /api/notifications`, `GET /api/notifications/unread-count`, `POST /api/notifications/{id}/read`, `POST /api/notifications/read-all` |
| Reference data | `GET /api/products`, `GET /api/rejection-reasons`, `GET /api/meta/statuses` |
| Admin | `GET/POST/PUT/DELETE /api/admin/products`, `GET/POST /api/admin/users`, `PUT /api/admin/users/{id}/role`, `PUT /api/admin/users/{id}/status`, `GET /api/admin/audit/scores`, `GET /api/admin/audit/transitions` |

Errors share one shape: `{ timestamp, status, error, code, message, path, fieldErrors, details }`. Applicants get `404`, not `403`, for other people's applications, so IDs cannot be probed.

## Key design decisions

- **The workflow is data, not `if` statements.** One table of transition rules drives validation, the `allowedActions` the UI shows, and the audit trail. Adding a status means adding rules, not hunting through services.
- **The amount threshold belongs to the rule.** "Needs a manager" is a predicate on the rule, so the officer and manager screens can never disagree about it.
- **An explainable score over a black box.** The score uses weighted piecewise-linear factors, so every point can be traced to a factor and shown to the applicant. It is a believable first model that a credit team could tune through configuration.
- **Path to Yes is computed, not written as copy.** It searches amount and tenure against the same affordability rule the decision uses, so the advice is always consistent with the decision.
- **Read models for read-heavy screens.** The review queue uses a DTO projection with a single query, and the dashboard uses `GROUP BY` aggregates cached in Redis for 5 minutes. The cache is evicted on every status change.
- **Side effects off the request thread.** Notifications and emails are sent by an async listener after the transaction commits, so a slow SMTP server cannot slow down an approval.
- **The unoptimised versions are kept on purpose.** `PERF_BASELINE=true` switches back to the original implementations, so before-and-after numbers are measured on the same build.
- **Frontend bundle.** Every page is lazy-loaded, and Chart.js is registered only inside the dashboard route. The initial bundle is about 478 kB raw, 125 kB over the wire.
- **Security.** Stateless JWT, BCrypt passwords, role checks on every endpoint, ownership checks inside services, upload type and size limits, and no secrets in the repository: compose refuses to start without `JWT_SECRET` and `DB_PASSWORD`.

## Testing

```bash
cd backend && mvn verify          # unit, slice and integration tests, plus a JaCoCo report in target/site/jacoco
cd frontend && npm run test:ci    # Karma + Jasmine in headless Chrome, with coverage
```

- **Backend:** 138 tests. They cover the state machine (every allowed and forbidden transition), FairScore factors and bands, the categoriser, the EMI calculator, Path to Yes, the SLA service, controller slices with security, repository slices, and an end-to-end workflow test. The Testcontainers suite (PostgreSQL and Redis) runs only when Docker is available; without Docker, those 4 tests are skipped.
- **Frontend:** 15 tests, covering the EMI preview component and the apply wizard (step validation, amount clamping, saving drafts, the declaration gate).
- **CI:** [.github/workflows/ci.yml](.github/workflows/ci.yml) runs both suites, the production frontend build, and the Docker image builds on every push and pull request.

## Project layout

```
backend/    Spring Boot API (controllers, services, scoring, workflow, Flyway migrations)
frontend/   Angular SPA (core services, shared components, feature pages, SCSS design system)
samples/    Bank statement CSVs for the three applicant personas
docs/       Screenshots
```

More docs: [PERFORMANCE.md](PERFORMANCE.md) for the optimisation work and how to measure it, and [DEMO.md](DEMO.md) for a 3-minute walkthrough.

## License

[MIT](LICENSE)
