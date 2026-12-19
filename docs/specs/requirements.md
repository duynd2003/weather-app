# Requirements — Weather Data Collector

Status: APPROVED — forecast-enhanced MVP with frontend and deployment preparation.

## Goal
Build a small but realistic backend project to practice REST clients, scheduled jobs, DTO mapping, JSON persistence, REST controllers, and automated tests. Target implementation time: about 3 hours, not a guarantee.

## MVP
- Java 21; Spring Boot 3.5.x; Maven; one runnable monolith.
- Provider: Open-Meteo Weather Forecast API (HTTP JSON, not HTML scraping).
- Three predefined/configurable cities: Hanoi, Da Nang, Ho Chi Minh City.
- Latest weather, 24 hourly forecast records and 7 daily forecast records.
- One latest valid JSON file per city, updated on startup and then on fixed delay of 30 minutes.
- REST API exposes stored JSON only.
- Air quality is a possible next feature; excluded unless explicitly approved. Spring Boot serves the frontend in the same application. No database, history archive, login or manual collection endpoint.

## Functional requirements
| ID | Behavior |
|---|---|
| FR-01 | Fetch current, hourly and daily data from the forecast provider for each configured city. |
| FR-02 | Initiate one scheduled collection cycle at startup; run subsequent cycles 30 minutes after the previous cycle completes. Interval configurable. |
| FR-03 | Validate the provider response and map it to the application's own contract. Include data time, fetch time, source attribution, city ID and display name. |
| FR-04 | Store each city's complete latest snapshot in a JSON file; create the storage directory if needed. Replace only after valid data is fully written. |
| FR-05 | GET /api/v1/weather returns an array of all readable configured snapshots, possibly empty. GET /api/v1/weather/{cityId} returns one snapshot. |
| FR-06 | If a city's fetch, validation, or persistence fails, retain the prior valid snapshot and log the failure; continue with other cities. |
| FR-07 | Unknown city returns 404 with CITY_NOT_FOUND; known city without readable snapshot returns 503 with WEATHER_UNAVAILABLE. |
| FR-08 | Make city list/coordinates, provider base URL, collection interval, scheduling enable switch, timeouts, and data directory configurable. |

## Non-functional requirements
- No outbound HTTP on API GET. Backend is useful even during temporary upstream outages.
- HTTP connect/read timeouts (proposed defaults: 3s/5s).
- Atomic replacement within the same directory; do not silently fall back to unsafe truncating writes.
- Store instant timestamps as ISO-8601 UTC; local calendar day in Asia/Ho_Chi_Minh for daily forecasts.
- One city failure must not cancel remaining city fetches in the cycle. No overlapping collection cycles in the single-instance MVP.
- A small set of focused automated tests uses HTTP mocks and temporary files, not live weather. Other low-risk behaviors may be checked by inspection or a short smoke run. No exhaustive test coverage requirement.
- Single Render Web Service. No production-level SLA.

## Acceptance criteria
These specify intended behavior, not a requirement for one automated test per row. Use the focused checks in verification.md.
| ID | Given / when | Expected |
|---|---|---|
| AC-01 | Empty data directory; mocked valid provider responses; trigger a cycle | Three correctly named valid JSON snapshots created. |
| AC-02 | Valid saved snapshot; GET for its city | 200 with specified current/hourly/daily contract. |
| AC-03 | Unknown city ID | 404 and CITY_NOT_FOUND; no filesystem traversal or external call. |
| AC-04 | Configured city without a readable valid snapshot | 503 and WEATHER_UNAVAILABLE. |
| AC-05 | Prior valid file; provider times out or returns HTTP failure | Previous bytes remain unchanged; failure logged. |
| AC-06 | Provider required field absent/null, mismatched series lengths, or invalid time | Reject entire new snapshot; old file unchanged. |
| AC-07 | Two successful cycles at different fetch times | File contains the newer snapshot and fetchedAt; latest only. |
| AC-08 | Reader accesses file during replacement | Reader sees complete old or complete new valid JSON; write failure preserves old file. |
| AC-09 | One city fails during a cycle | Other cities still collected. |
| AC-10 | Existing file; provider unavailable after restart | GET serves prior stored snapshot. |
| AC-11 | GET all with some/no readable snapshots | 200, only readable configured snapshots; empty array if none. |
| AC-12 | Valid forecast input spanning 7 dates | Exactly 24 ascending hourly records from current forecast hour (inclusive) and 7 ascending local daily dates from current local date (inclusive). |
| AC-13 | Scheduling enabled / disabled and configuration changed | Initial cycle + fixed-delay behavior when enabled; none when disabled. Test without long waits. |
| AC-14 | Run automated tests | Pass without real external HTTP calls, touching only test directories. |

## Scope decision
The user approved current weather, 24 hourly records and 7 daily records. AQI is excluded.


## Frontend and deployment extension

| ID | Behavior |
|---|---|
| FR-09 | Serve a responsive Vietnamese dashboard at `/` using plain HTML, CSS and JavaScript in `src/main/resources/static/`. Users can select a city and see current weather, the next 24 forecast hours and 7 forecast days. |
| FR-10 | Show the selected snapshot's update time, loading state and readable errors. Refresh reloads the saved snapshot using the existing REST API. |
| FR-11 | Package the same Spring Boot application with a Dockerfile and .dockerignore. Read HTTP port from `PORT`, defaulting to 8080. |
| FR-12 | Document deploying one Docker Web Service on Render, including how to preserve snapshots across restarts with a persistent disk. |

| ID | Given / when | Expected |
|---|---|---|
| AC-15 | Open the dashboard on desktop or mobile and select a city with data | Current weather and 24 hourly and 7 daily items render in Vietnamese, with the fetch time in Vietnam time. |
| AC-16 | Reload or select a city whose API is slow or unavailable | A loading state appears. An unavailable response produces a readable error and the user can retry. A late response from a previously selected city cannot replace the new selection. |
| AC-17 | Start the packaged app with a custom `PORT` | The dashboard, its static resources and existing REST API respond on that port. |
| AC-18 | Build the supplied Dockerfile and run the resulting image | The same dashboard and API are served by one process. README documents the Render service settings and storage options. |
