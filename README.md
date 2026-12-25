# LedgerFlow

[![Verify LedgerFlow](https://github.com/imaddaya/ledgerflow/actions/workflows/ci.yml/badge.svg)](https://github.com/imaddaya/ledgerflow/actions/workflows/ci.yml)

**A full-stack merchant payment management and reconciliation demo built with Java, Spring Boot, and Angular.**

LedgerFlow models a payment workflow from request to approval and ledger posting. It also supports statement reconciliation, allowing users to compare imported bank-style CSV records against transfers in the application.

The project runs locally with sample accounts and simulated transactions. It does **not** connect to a real bank or process real payments.

Start with the [five-minute demo walkthrough](docs/DEMO_WALKTHROUGH.md) and [verification record](docs/TESTING.md).

## Features

- **Role-based access:** Sign in as an operator, approver/administrator, or read-only viewer.
- **Transfer management:** Create, search, filter, and inspect payment requests.
- **Approval workflow:** Approve or reject pending transfers with separate user permissions.
- **Double-entry ledger:** Record balanced debit and credit entries for posted transfers.
- **Refunds:** Reverse eligible posted transfers with corresponding journal entries.
- **Reconciliation:** Import CSV statements and review matches and exceptions.
- **Dashboard:** View merchant balances, posted payment totals, pending requests, and reconciliation summaries.
- **Audit history:** Review recorded activity and payment history.
- **Recurring requests:** Schedule simulated transfers, pause/resume/cancel them, and approve each generated occurrence separately.

## Tech stack

| Area | Technologies |
| --- | --- |
| Backend | Java 21 target, Spring Boot 4.0, Maven |
| Frontend | Angular 22, TypeScript |
| Data | Spring Data JPA, Hibernate, H2 (local), PostgreSQL (optional) |
| Security | Spring Security, session authentication, role-based access |
| Database migrations | Flyway |
| Testing | JUnit, Spring Boot Test, MockMvc, Testcontainers, Vitest, Playwright |
| Tooling | IntelliJ IDEA, Git, GitHub Actions, Docker Compose (optional) |

## How it works

```
Angular interface
       |
       v
Spring Boot REST API
       |
       v
Business services (transfers, approvals, ledger, reconciliation)
       |
       v
JPA repositories + database
```

A typical transfer follows this flow:

1. An operator creates a payment request.
2. An authorized approver reviews the pending request.
3. When approved, the application records the transfer and balanced ledger entries.
4. A statement CSV can be imported to match records or identify exceptions.

## Getting started

### Requirements

- **JDK 21**
- **Node.js 24.15 or newer within Node 24** and npm
- **IntelliJ IDEA** (recommended, but not required)

The local setup uses H2, so PostgreSQL and Docker are **not** required to run the application.

### 1. Start the backend

Open the project in IntelliJ IDEA and import `backend/pom.xml` as a Maven project. In a terminal at the project root, run:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

On Linux/macOS, use `./mvnw spring-boot:run` from `backend/` instead. The Unix wrapper is executable in Git.

Keep this terminal running. The backend listens on **http://localhost:8080**.

Alternatively, run `LedgerFlowApplication.java` from IntelliJ and set its run configuration's **working directory to `backend`**.

### 2. Start the frontend

Open a **second terminal** at the project root:

```powershell
cd frontend
npm.cmd ci
npm.cmd start
```

On Linux/macOS, use `npm ci` and `npm start`. Open **http://127.0.0.1:4200/** in your browser.

### 3. Sign in with a demo account

| Role | Email | Password |
| --- | --- | --- |
| Operator | `operator@ledgerflow.demo` | `DemoPass123!` |
| Approver / administrator | `approver@ledgerflow.demo` | `DemoPass123!` |
| Viewer | `viewer@ledgerflow.demo` | `DemoPass123!` |

**These credentials are only for the local demo.** Do not use them for a public deployment.

## Try it step by step

The screenshots are captured from the running Angular application and Spring Boot backend using the seeded demonstration accounts and synthetic balances.

![Payment request and posting screen tour](docs/screenshots/walkthrough.gif)

### 1. Sign in as an operator

Choose **Operator**, then **Enter workspace**. The overview combines merchant balances, recent transfers and ledger health.

![Merchant operations overview](docs/screenshots/02-overview.png)

### 2. Create a payment request

Click **New transfer**, choose two different merchants, enter an amount and description, then click **Create request**. The transfer appears as **Pending**.

![Preparing a transfer request](docs/screenshots/03-transfer.png)

![The pending request in the transfer table](docs/screenshots/04-request.png)

### 3. Approve and inspect the journal

Sign out and choose **Approver**. Open the pending transfer and click **Approve & post**. Open **Journal** to inspect its balanced debit and credit lines.

![Journal after posting the example request](docs/screenshots/05-journal.png)

### 4. Reconcile a statement

Open **Reconciliation**, download the sample CSV and import it. Review matched rows and exceptions, then use the audit log to follow business actions.

[Complete demo walkthrough](docs/DEMO_WALKTHROUGH.md)

## Running tests

**Backend** (from the `backend` directory):

```powershell
.\mvnw.cmd test
```

**Frontend** (from the `frontend` directory):

```powershell
npm.cmd test
npm.cmd run build
```

The current backend suite includes **17 H2/MockMvc tests and four PostgreSQL Testcontainers tests**. With Docker running, use `./mvnw -Ppostgres-tests verify` from `backend/` (`.\mvnw.cmd` on Windows). The frontend has four validation/time tests. With both applications running, `WEB_URL=http://127.0.0.1:4200 npm run test:browser` checks schedule creation, a lost-response retry, corrected failed requests, scheduled generation and pause/resume/cancel persistence. On PowerShell set `$env:WEB_URL='http://127.0.0.1:4200'` before `npm.cmd run test:browser`. See the [current verification record](docs/VERIFICATION-UPGRADES.md) for results and limits.

## Project structure

```
ledgerflow/
├── backend/              # Spring Boot API, domain logic, and tests
├── frontend/             # Angular user interface
├── docs/                 # Setup guides and technical documentation
├── .github/workflows/    # Automated checks
├── compose.yml           # Optional container configuration
└── README.md
```

## Documentation

- [IntelliJ setup guide](docs/INTELLIJ_SETUP.md)
- [Architecture and design](docs/ARCHITECTURE.md)
- [Demo walkthrough](docs/DEMO_WALKTHROUGH.md)
- [Testing details](docs/TESTING.md)

## Project scope

LedgerFlow is an **educational fintech simulation** built around a local demo dataset. It demonstrates backend API development, payment workflows, transaction handling, access control, and full-stack integration. It is not a production banking or payment-processing system.


## Recurring simulated transfers

Open **Recurring** to schedule a synthetic transfer every 1–365 days with a first execution time. The API checks due schedules every 30 seconds while running. Each occurrence creates a **Pending** transfer; a different admin must approve that occurrence through Transfers before a balanced ledger posting happens. This is the fixed approval policy for every schedule. No bank, card or external payment service is connected.

Only the schedule maker or an admin can pause, resume or cancel it. Paused occurrences are skipped; Resume schedules the next run one complete interval from resumption. Cancel is permanent. Existing generated pending transfers remain available for approval/rejection. Active schedules catch up missed occurrences in order, one occurrence per schedule per tick, up to 25 schedules per tick.

A row lock serializes execution and the existing maker/request-key uniqueness identifies each scheduled occurrence. Creating the transfer, advancing the schedule and writing its audit event commit in one transaction. Concurrent scheduler instances/retries cannot create the same occurrence twice. Schedule creation also uses a maker-scoped request key: retrying an unchanged request after a lost response returns the existing schedule, including after its first occurrence. Changing a failed form creates a new request key. Approval, balances and refund rules reuse the existing ledger service.

![An actual synthetic recurring schedule](docs/screenshots/recurring/active-schedule.png)

[Watch generated-request and schedule controls](docs/screenshots/recurring/schedule-controls.webm)

Flyway migration V2 adds schedules without modifying existing ledger records. V3 adds creation request keys and the original first-run field; legacy schedules receive their UUID as a key and their current next-run time as the historical fallback. API endpoints are `GET/POST /api/recurring` and `POST /api/recurring/{id}/pause`, `/resume`, `/cancel`; creation requires `idempotencyKey` (8–80 letters, digits, underscores or hyphens). Existing authentication/CSRF and operator/admin roles apply. See [verification](docs/VERIFICATION-UPGRADES.md).
