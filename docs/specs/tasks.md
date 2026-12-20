# Tasks — Weather Data Collector

Status: APPROVED — forecast-enhanced MVP with frontend and deployment preparation.
Estimated 100–150 minutes for the lightweight implementation and checks, depending on environment.

- [x] T0: Scaffold Spring Boot and draft specs; add two synthetic JSON fixtures, HTTP requests and a short verification checklist. No weather implementation yet.
- [x] T1: Confirm approved scope; verify Java 21 and Maven/dependencies; add validated application configuration.
- [x] T2: Implement provider DTOs, RestClient and transformation/validation for current + hourly + daily. Use the supplied fixtures rather than guessing the response contract.
- [x] T3: Implement safe local JSON persistence, preserving the last complete snapshot on failure.
- [x] T4: Implement per-city collection, logging and configurable fixed-delay scheduling.
- [x] T5: Implement weather service/controller and consistent API errors (200/404/503).
- [x] T6: Write a small set of focused offline tests (happy path, upstream failure / invalid payload, basic endpoint statuses). Use fixed clock, HTTP mock, and temporary storage. Do not create a complex testing framework.
- [x] T7: Run `mvn clean verify`; if network is available, smoke test with `requests/weather.http`. Update README and verification.md with observed results and blockers.

Dependency order: T0 -> T1 -> T2 -> T3 -> T4 -> T5 -> T6 -> T7. Tests can be written alongside implementation. Avoid adding features or speculative abstractions.

## Definition of Done
- User approved the scope and required behavior implemented.
- Build and focused automated tests pass; use manual verification/inspection for smaller low-risk details.
- README has run/test commands and provider attribution.
- verification.md records actual commands/results; explicitly disclose unverified live access or other blockers.
- No out-of-scope services, complex testing infrastructure, mandatory coverage target, or speculative abstractions.


## Frontend and deployment extension

- [x] T8: Update requirements, design and tasks for the approved extension before implementing it.
- [x] T9: Implement the static Vietnamese dashboard with city selection, forecasts, refresh and request states.
- [x] T10: Add `PORT` configuration, Dockerfile, .dockerignore and Render instructions in README.
- [x] T11: Run the existing Maven checks and smoke test the dashboard, API and container where available. Record actual results and blockers in verification.md.

## WMO collection

- [x] T12: Confirm WMO city pages and rendered forecast data and approve a variable forecast count.
- [x] T13: Crawl rendered WMO forecasts and preserve old snapshots through the existing API.
- [x] T14: Adapt dashboard and Docker to WMO and verify offline, locally, and in a container.
- [ ] T15: Deploy the WMO revision to Render and verify the three public city responses.
