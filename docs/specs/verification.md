# MVP verification

Status: verified on 2026-12-19 (Asia/Ho_Chi_Minh).

| Check | Evidence | Result |
|---|---|---|
| Build and offline tests (AC-14) | `mvn clean verify` on Windows with Java 21.0.5 and Maven 3.9.9 | BUILD SUCCESS. 9 tests passed, 0 failures, 0 errors, 0 skipped. Packaged `target/weather-app-0.0.1-SNAPSHOT.jar`. |
| Provider response, persistence and API contract (AC-01, AC-02, AC-12) | Mock HTTP, supplied provider fixture, temp directory and fixed fetch time `2026-12-19T10:32:00Z` | Three city files created. The full Hanoi response matched the expected JSON fixture, including the 24 hourly and 7 daily records. |
| Unknown, missing and corrupt data (AC-03, AC-04, AC-11) | MockMvc with empty storage, malformed JSON, wrong city ID, and an unconfigured file | Unknown city returned 404 and `CITY_NOT_FOUND`. Missing, malformed, or mismatched snapshots returned 503 for their configured cities. The list returned an empty array or only the available configured snapshots in order. |
| Preservation and per-city isolation (AC-05, AC-06, AC-07, AC-09) | Mocked HTTP 500 and four bad payloads: missing field, misaligned array, invalid timestamp and numeric string | After each simulated failure, Hanoi's file was byte-for-byte unchanged. The other two cities were still collected and their files served the later fetch time. |
| Atomic replacement (AC-08) | Code inspection, offline move failure test, and repeated successful replacement in the tests and smoke run | The repository writes a complete temp file in the destination directory before requesting an atomic move. The failed move left its destination intact and cleaned up the temp file. Reader behavior during the move was checked by inspection of the atomic move path. |
| Runtime and scheduling (AC-13) | Packaged JAR with live Open-Meteo and a 3-second delay. Offline context with scheduling disabled. | The scheduler started a cycle automatically and ran again after the shortened delay. The offline context had no scheduler bean. |
| Restart with upstream unavailable (AC-10) | Restarted the same JAR against an unavailable loopback endpoint with the previously populated directory | Startup logged fetch failures for all three cities. GET still returned the three saved snapshots. |

The automated tests use mocked HTTP and temporary directories. The JSON fixtures are synthetic.

## Live smoke test

Ran the packaged app against Open-Meteo on loopback with a separate output directory:

```powershell
java -jar target/weather-app-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1 --server.port=18080 --weather.storage.directory=target/weather-smoke --weather.collection.fixed-delay=3s
```

Executed all five GET requests from `requests/weather.http` with PowerShell `Invoke-WebRequest` and the local base URL above. The list returned 200 and all three cities in configured order. Each city returned 200 with 24 hourly and 7 daily entries. The unknown city returned 404 and `CITY_NOT_FOUND`. The first cycle finished at 19:12:46.271 local time and the first save of the next cycle was at 19:12:49.500. Repeated saves updated the same three files.

For the restart check, ran the same command with `--weather.provider.base-url=http://127.0.0.1:1` instead of the shortened delay setting. After all three startup fetches failed, the same five GET requests returned the same statuses and the saved data remained available.

The live check exercised the shortened interval. The 30-minute default was verified in configuration. The atomic move was exercised on the local Windows filesystem. Filesystems without atomic move support were not exercised.


## Frontend and deployment extension

| Check | Method | Result |
|---|---|---|
| Backend regression tests | `mvn clean verify` on Java 21.0.5 and Maven 3.9.9 | BUILD SUCCESS. All 9 existing tests passed with no failures, errors or skips. |
| JavaScript syntax | `node --check src/main/resources/static/weather.js` | Passed. |
| Dashboard and responsiveness (AC-15) | Playwright with headless Edge against the packaged app using live Open-Meteo data | Selected all three cities. Verified the update timestamp and 24 hourly and 7 daily items. Checked the desktop layout at 1280 px and the mobile layout at 375 px. Only the hourly forecast panel required horizontal scrolling on mobile. |
| Refresh and errors (AC-16) | Browser requests with live data, a delayed mock response, a simulated 503 and a simulated network failure | Refresh fetched the selected snapshot again. Loading appeared while a request was pending. Switching cities discarded the earlier request. Error text and retry worked. The last displayed snapshot stayed visible after a refresh network failure. |
| Port override and live backend (AC-17) | Set `PORT=18127`, started the packaged JAR with a fresh directory and repeated the GETs in `requests/weather.http` | The dashboard, CSS, JavaScript, list and all three city routes returned 200. The unknown city returned 404. The scheduler saved all three snapshots from Open-Meteo. |
| Container (AC-18) | `docker build -t weather-app:local .` and Docker Desktop on Linux/amd64. Ran with `PORT=10000`, a mapped loopback port, and mounted storage at `/var/data/weather`. | Image built successfully. The container served the dashboard, assets and API and collected all three city snapshots. A replacement container using the same mounted directory served those snapshots with collection disabled. All three file hashes matched. |

The [Render instructions](../../README.md#deploy-to-render) specify a single Docker Web Service. No Render service was created during this local verification.

## WMO HTML collection and disk cache

Verified on 2026-12-19. Earlier checks above describe prior releases.

| Check | Evidence |
|---|---|
| Build and offline tests | `mvn clean verify -B -ntp` with Maven 3.9.9 and Java 21.0.5 returned BUILD SUCCESS. 10 tests passed with none skipped. The workspace Maven installation failed to launch, so the final build used a separate Maven distribution checked against Maven Central's SHA-512 value. |
| Collection contracts | Synthetic rendered HTML with a fixed clock verified 1 and 3 daily rows, year rollover, Celsius data, condition text and the source issue timestamp. The mocked browser verified that an unusable page or timeout preserves the previous file, continues the other cities and closes Chromium. |
| Disk cache | A fresh WMO snapshot skipped the browser entirely. With two fresh city files and one missing file, the collector visited only the missing city. After expiry, the collection attempted each due city. |
| API and legacy storage | Tests checked 200, 404 and 503, unchanged old JSON output and atomic failure cleanup. API reads did not open a browser. |
| Live local smoke | Ran the packaged JAR on port 18127 against the WMO site using a separate storage directory. All three city endpoints and the list returned 200, and an unknown city returned 404. Each city had five daily rows. Edge at 375 px verified city selection, source attribution, issue time, hidden unavailable panels, refresh, and no horizontal overflow. |
| Docker and restart | `docker build -t weather-app:wmo-final .` succeeded. A container with a 512 MiB memory limit and `PORT=10000` crawled five days per city. A replacement container mounted the same directory, logged `Reusing recent WMO forecasts from disk`, and served all three forecasts. All three JSON files had identical SHA-256 hashes before and after replacement. |
| Render | The new revision was not deployed from this workspace. The public URL check for the existing service timed out. End-to-end validation on Render is pending. |
