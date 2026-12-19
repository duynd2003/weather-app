# Design — Weather Data Collector

Status: APPROVED — forecast-enhanced MVP with frontend and deployment preparation.

## Architecture
Single application. The scheduled write path and request-time read path are independent:

```mermaid
flowchart LR
  S[WeatherScheduler] --> C[WeatherCollector]
  C --> P[WeatherClient]
  P --> O[Open-Meteo Forecast API]
  C --> R[JsonWeatherRepository]
  R <--> F[(data/city-id.json)]
  U[Browser or Postman] --> A[WeatherController]
  A --> W[WeatherService]
  W --> R
```

- WeatherScheduler: initial collection and fixed delay between cycles; conditional enable switch.
- WeatherCollector: iterate configured cities, fetch, validate, map, persist, log per city; isolate expected failures.
- WeatherClient: RestClient with bounded timeout; provider request/query and typed response handling.
- JsonWeatherRepository: safe city-specific path, atomic write and typed read; storage unavailable reported explicitly.
- WeatherService: configured-city consultation and snapshot read policy; no provider HTTP.
- WeatherController: routing and local exception handlers for status and the common error payload.
- WeatherProperties: validated configuration via @ConfigurationProperties.
- DTOs: separate Open-Meteo parallel-array transport data from immutable application snapshot records. No JPA or database.

Package layout under com.example.weather: client, collector, config, controller, dto, exception, repository, scheduler, service. Only add packages when implementing a responsibility.

## Configuration defaults
| Key | Value |
|---|---|
| weather.provider.base-url | https://api.open-meteo.com |
| weather.provider.connect-timeout | 3s |
| weather.provider.read-timeout | 5s |
| weather.collection.enabled | true |
| weather.collection.fixed-delay | 30m |
| weather.storage.directory | data |
| weather.cities[0] | hanoi, Hà Nội, 21.0285, 105.8542 |
| weather.cities[1] | danang, Đà Nẵng, 16.0544, 108.2022 |
| weather.cities[2] | hochiminh, TP.HCM, 10.8231, 106.6297 |

Coordinates are illustrative city-center choices; configurable, not exact user location. City IDs unique, lowercase letters/digits/hyphens only (no path separators/dots), latitude/longitude valid ranges. Validate configuration at startup. Single application instance; no multi-process writer guarantee.

## Provider contract
GET /v1/forecast with city latitude/longitude, timezone=Asia/Ho_Chi_Minh, temperature_unit=celsius, wind_speed_unit=kmh, precipitation_unit=mm, forecast_days=7. Use these query variable lists:
- current: temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,is_day
- hourly: temperature_2m,relative_humidity_2m,precipitation_probability,weather_code
- daily: temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code,sunrise,sunset,uv_index_max

Request all three groups together per city. Open-Meteo current values are modeled data, not direct station measurements. Precipitation is accumulated over the returned current interval. Keep interval seconds for that value.

Provider hourly/daily have parallel time/value arrays. Verify all requested values are present and corresponding array lengths align before indexing. Reject null/non-numeric values, missing groups, malformed timestamps/interval, duplicate or unordered timestamps, and incorrect daily date coverage. For hourly select the first 24 hourly timestamps from the local hour containing current.time (inclusive); require consecutive hours. For daily use current local date plus the next six consecutive days. If insufficient required records, reject cycle for that city. Use zone Asia/Ho_Chi_Minh for provider time parsing, convert instant values to UTC. Daily date remains local; sunrise/sunset become UTC ISO-8601 instants. No unsupported provider variable invented. Record fetchedAt from injected Clock just after validation; never disguise old data as fresh.

Provider references:
- https://open-meteo.com/en/docs
- https://open-meteo.com/en/pricing
- https://docs.spring.io/spring-boot/3.5/reference/io/rest-client.html

## Storage/API data contract
Application owns a stable nested schema. All listed fields required, numeric data numbers (not strings), isDay boolean, weatherCode integer. Example fragment is synthetic; actual hourly and daily arrays must contain 24 and 7 entries respectively, not just one.

```json
{
  "cityId": "hanoi",
  "cityName": "Hà Nội",
  "source": "Open-Meteo",
  "fetchedAt": "2026-12-19T10:32:00Z",
  "timezone": "Asia/Ho_Chi_Minh",
  "current": {
    "weatherTime": "2026-12-19T10:30:00Z",
    "intervalSeconds": 900,
    "temperatureCelsius": 24.5,
    "feelsLikeCelsius": 25.1,
    "humidityPercent": 78,
    "precipitationMm": 0.0,
    "weatherCode": 3,
    "cloudCoverPercent": 90,
    "surfacePressureHpa": 1011.2,
    "windSpeedKmh": 12.5,
    "windDirectionDegrees": 90,
    "isDay": false
  },
  "hourlyForecast": [
    {
      "time": "2026-12-19T10:00:00Z",
      "temperatureCelsius": 24.5,
      "humidityPercent": 78,
      "precipitationProbabilityPercent": 20,
      "weatherCode": 3
    }
  ],
  "dailyForecast": [
    {
      "date": "2026-12-19",
      "maxTemperatureCelsius": 28.0,
      "minTemperatureCelsius": 20.0,
      "maxPrecipitationProbabilityPercent": 50,
      "weatherCode": 3,
      "sunrise": "2026-12-18T23:30:00Z",
      "sunset": "2026-12-19T10:20:00Z",
      "maxUvIndex": 5.2
    }
  ]
}
```

Weather codes retained as provider numeric WMO codes; UI translations not an MVP requirement. Current group timestamp is model-valid time; fetch timestamp denotes retrieval, not observation. No silent defaults for missing fields (zero/false are valid only if explicitly received). For validation use boxed inbound numeric values, check finite values, percentages 0–100, wind direction 0–360, nonnegative speed/precipitation, positive interval; is_day must be 0/1; do not constrain temperature to arbitrary range. Unknown numeric weather codes may be preserved.

## Persistence and failure handling
1. Collect/validate complete snapshot without touching the existing file.
2. Create storage directory if absent. Create unique temp file in same directory; serialize full snapshot.
3. Atomic move to city-id.json with replacement, if supported by filesystem. If not supported or write fails, log and retain existing file; clean up temp file. No unsafe fallback.
4. API only reads paths derived from validated configured IDs, never raw untrusted URL inputs.
5. GET all: in configured order; skip missing/unreadable/corrupt snapshots; never fabricate data.
6. GET one: known city missing/unreadable/corrupt/mismatched ID -> 503.
7. No in-memory cache, no retries for MVP, no manual force refresh. A fixed-delay single cycle prevents overlap. First collection scheduled soon after startup, not a requirement to block app readiness until data exists.

## API endpoints
| Method | Path | Success |
|---|---|---|
| GET | /api/v1/weather | 200 JSON array of full available snapshots |
| GET | /api/v1/weather/{cityId} | 200 full snapshot |

Error object:
```json
{"code":"CITY_NOT_FOUND","message":"City is not supported"}
```
503 example:
```json
{"code":"WEATHER_UNAVAILABLE","message":"Weather data is not available"}
```
Do not expose filesystem paths, raw stack traces, or raw upstream payload as API errors. Always use application/json for API responses.

## Test design (lightweight)
- Happy path: use the synthetic full Open-Meteo response fixture `src/test/resources/fixtures/open-meteo-valid.json` with a fixed clock (`2026-12-19T10:32:00Z`); collect, write to a temp directory, and GET the result. Compare the structure and key values with `expected-weather-response.json`, including hourly 24 and daily 7 records.
- Important errors: simulate one failed upstream request (HTTP error or timeout), and remove a required field from the valid fixture for invalid data. Check previous valid data is preserved and other cities can still be processed.
- Simple API checks: unknown city -> 404, known city without a readable snapshot -> 503, list -> 200 (including empty when no snapshots). Use MockMvc or an equivalent simple Spring test.
- The scheduler and atomic move must follow the design; validate through a small repository test, code inspection, or shortened-interval smoke run. No concurrent stress harness or timing-heavy test suite is required.
- Disable scheduling for deterministic automated tests and trigger the collector explicitly. Run `mvn clean verify`, then optionally run the live app and use `requests/weather.http` if network permits. Record actual results in `docs/specs/verification.md`.

## Future ideas (not MVP)
Air Quality API, search cities via geocoding, historical snapshots/database and advanced data visualization. No business code for these before explicit approval.


## Static dashboard

Spring Boot serves `index.html`, `weather.css` and `weather.js` from its classpath. The dashboard offers the three default cities and uses same-origin `GET /api/v1/weather/{cityId}` for selection and reloading. If the configured city list is customized, align the dashboard options with it. Reload only reads the latest saved snapshot. Existing API routes, schemas and collection schedules are unchanged.

A request status region announces loading and errors. A city switch clears the prior view and aborts its outstanding request. A reload of the same city can keep its last displayed snapshot visible if the request fails. Dates and times display in `Asia/Ho_Chi_Minh` with Vietnamese labels. Forecast lists contain all returned entries and the hourly list scrolls within its panel.

## Container and Render

Build the Spring Boot JAR with Maven and Java 21 in a Docker build stage. Run it in a Java 21 runtime image. Spring resolves `server.port` from `PORT` with 8080 as the default and listens on all interfaces by default. The Render Docker Web Service uses `/` as its health check so it can start while weather data is unavailable.

The service uses one instance. Local storage defaults to `data/` relative to the working directory. For durable snapshots on Render, mount a persistent disk at `/var/data` and set `WEATHER_STORAGE_DIRECTORY=/var/data/weather`. Without the disk the service repopulates its snapshots on startup.
