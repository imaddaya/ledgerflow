# Recurring transfer verification - 25 December 2026

Recurring simulated requests use maker-scoped retry keys, pause/resume/cancel controls and transaction-locked generation. Every occurrence stays pending until a different administrator approves it. Nothing contacts a bank or moves real funds.

| Check | Result |
| --- | --- |
| H2/MockMvc | 17 tests passed |
| PostgreSQL 17.12 / Testcontainers | Four integration tests passed |
| Vitest | Four validation/local-time tests passed |
| Angular production build | Passed |
| Chromium with the actual API/PostgreSQL | Lost-response retry, edited failed request and scheduled generation/controls/reload passed |
| Desktop and 390px layouts | Captures reviewed; the wide table scrolls within its own container |
| Flyway upgrade retention | Existing ledger and V2 schedule fields retained; V3 creation-key/first-run fields backfilled; repeated migration is a no-op |
| Actual application upgrade/restart | Exact existing rows retained across nine tables, including password hashes, balances, transfers, journals, audits and schedules |
| Maven runtime OSV scan | 117 resolved dependencies; zero known advisories |
| npm audit, including development dependencies | Zero known advisories |

Tests race separate transactions and inspect persisted identities, status and journals. Concurrent creation replays one schedule; changed payloads with the same key conflict. Concurrent scheduler calls create one pending transfer and separate approval produces a balanced journal. API checks exercise authentication, CSRF, viewer restrictions and invalid intervals. Paused schedules do not execute; resume starts a fresh interval; cancellation is permanent.

The browser retry check lets the real backend commit its first creation, then discards that HTTP response. Retrying the unchanged form returns the same schedule. Another check edits a rejected request and successfully creates it with a fresh key. An Asia/Beirut context checks that the default first-run value represents tomorrow in the user's local time.

## Versions

The old Spring Boot 3.5 runtime scan identified affected dependencies. The release moves to **Spring Boot 4.0.11**, **Springdoc 3.0.3**, **Spring Framework 7.0.12**, **Spring Security 7.0.10**, **Tomcat 11.0.30** and **Testcontainers 2.0.5**. Versions follow the Spring Boot BOM, with H2 pinned to **2.3.232** within Flyway 11.14.1's verified range. The final resolved runtime scan found no known advisories.

Local checks used Java **25.0.4**, compiling to Java **21** bytecode, and Node **24.24.0**. The [GitHub workflow](https://github.com/imaddaya/ledgerflow/actions/workflows/ci.yml) separately runs Java 21 backend/PostgreSQL checks and browser workflows with an isolated H2 server. Angular framework/compiler **22.2.3**, CLI/build **22.2.4**, TypeScript **6.0.x**, Vitest **5.0.5** and Playwright **1.63.0** are locked. Vite **8.3.7** and semver **7.8.6** overrides retain compatible dependency fixes.

Compatibility references: [Spring Boot migration guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide), [Springdoc matrix](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot), [Angular requirements](https://angular.dev/reference/versions). Advisory scans are time-specific dependency checks, not a complete security assessment.

## Reproduce

```bash
cd backend
./mvnw -Ppostgres-tests verify
cd ../frontend
npm ci
npm test
npm run build
npx playwright install chromium
# Start backend/frontend as in README, then:
WEB_URL=http://127.0.0.1:4200 npm run test:browser
```

On Windows use `mvnw.cmd` and `npm.cmd`; set `$env:WEB_URL='http://127.0.0.1:4200'` before the browser command. Scripts use seeded synthetic accounts and write real demo schedules/transfers. Run against a dedicated demonstration database. Set `CAPTURE_DIR` to keep new recordings outside the repository. Existing README recordings remain actual captures from the initial feature verification; fresh release captures were also reviewed.

## Limits

The API checks schedules every 30 seconds while running. Recurrence uses fixed UTC day intervals, without banking holidays or daylight-saving calendar rules. Active overdue schedules catch up one occurrence per schedule per tick, up to 25 schedules per tick. Paused occurrences are skipped. V3 cannot recover an old schedule's original first run, so it backfills its current next-run time and uses its UUID as the legacy request key.

The schedule list is an unpaginated small-demo list. Phone-size checks are browser emulation. Real devices, other browsers, production deployment, application Docker-image startup, live payment providers and exhaustive accessibility/capacity testing were not verified. Default credentials and synthetic balances are for local demonstrations only.
