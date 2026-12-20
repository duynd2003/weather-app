# Requirements — Weather App

Status: APPROVED — WMO forecast collection, static dashboard and single-service deployment.

- **FR-01:** Crawl the English city pages of the WMO World Weather Information Service (WWIS) for Hà Nội (308), Đà Nẵng (656) and TP.HCM (309). Read the daily forecast from the rendered HTML. Collect the forecast issue time, local dates, high and low temperatures, and the published condition text.
- **FR-02:** Start collection on startup and wait six hours after each cycle by default. Keep scheduling configurable. Reuse WMO snapshots from disk within the configured collection interval, including after a restart. The number of daily entries follows the source and can vary by city and run.
- **FR-03:** Store one complete JSON snapshot per city, including its actual source and fetch time. Missing fields required for the WMO forecast reject that city’s update. Never invent unavailable values.
- **FR-04:** Keep the last valid file if a browser, page, validation or write fails. Continue processing the other cities when an individual city fails. Replace files atomically and prevent overlapping collection cycles.
- **FR-05:** The existing GET endpoints read disk only. The list returns the readable configured snapshots in configured order, possibly empty. Unknown cities return 404 with `CITY_NOT_FOUND`. A known city with no readable data returns 503 with `WEATHER_UNAVAILABLE`.
- **FR-06:** Existing valid Open-Meteo snapshots remain readable. They keep their original attribution, current weather and 24 hourly and 7 daily records until successfully replaced.
- **FR-07:** The Vietnamese dashboard shows all available rows and the true data source. For WMO snapshots, display the daily forecast, issue time and fetch time. Hide unavailable current and hourly panels and unavailable metrics. Keep the city picker, refresh, error and loading states.
- **FR-08:** Package one Java 21 Spring Boot application and headless Chromium in Docker for Render. Preserve configurable `PORT`, storage, scheduling and browser timeouts. Credit WMO WWIS as specified in its published data guide.

Acceptance includes a synthetic rendered HTML fixture for valid and malformed pages, variable date counts and a New Year rollover, preservation of a last good file, independent city failures, 200/404/503 responses, legacy JSON compatibility, and a live smoke test of the JAR and Docker image. Render verification requires access to the deployed revision and is recorded separately. Earlier Open-Meteo verification remains in [verification.md](verification.md).
