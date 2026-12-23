# Recurring verification — 23 December 2026

Java 25.0.4 / Maven wrapper 3.9.11 / Spring Boot 3.5.16: existing H2 payment tests **13 passed**, recurring H2 tests **2 passed**. Checks cover one pending occurrence under concurrent ticks, no automatic posting, maker/approver separation, pause/resume/cancel and foreign-maker controls. The recurring tests were rerun after runtime recovery.

`./backend/mvnw.cmd -f backend/pom.xml -Ppostgres-tests -Dtest=RecurringIntegrationTest verify -q` passed: **2 PostgreSQL 17.12 integration tests** applied both Flyway migrations and checked balanced posting plus concurrent recurring execution/retry producing one pending transfer and one approved ledger entry.

Node 24.21.0 / Angular 22.2 production build passed; Vitest **3 passed**. External font inlining failed during the first build, so the remote font import was removed and existing system fallbacks are used. Compatible Vite/semver/transitive fixes are pinned in the lockfile. Final production build and 3 UI tests passed; npm audit reported 0 vulnerabilities.

`cd frontend; node scripts/verify-recurring.mjs` passed against the actual API/PostgreSQL 18.6/UI on dedicated ports 5114/55461/3114. The browser created a weekly simulated schedule, waited for the running scheduler to generate its pending request, paused/resumed/cancelled and verified cancellation after reload. No real funds moved. Desktop screenshots were reviewed. The included 20-second WebM is cut from that actual browser recording.

The browser script expects seeded synthetic demo users/merchants in a clean dedicated database and writes actual schedule/transfer records. No external payment provider, email, paid API or hosted service was used. Schedules run only while this API process is running. Recurrence uses fixed UTC day intervals, not holiday calendars or local daylight-saving recurrence. Schedule history is a small unpaginated demo list.
