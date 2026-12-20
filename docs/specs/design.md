# Design — Weather App

Status: APPROVED — WMO collection replaces the Open-Meteo fetch path. The storage and HTTP read paths remain.

## Collection and storage

`WeatherScheduler → WeatherCollector → WmoBrowser → WmoWeatherParser → JsonWeatherRepository`

Before opening Chrome, the collector checks the files and skips cities with a valid WMO snapshot fetched within the configured interval. A cycle with nothing due opens no browser. The collector opens at most one Selenium ChromeDriver session per cycle, navigates sequentially to the public WWIS city pages, and closes the browser in a finally block. Navigation uses a 20-second page timeout. Wait up to 15 seconds for rendered forecast rows and the issue timestamp. Read the live DOM after JavaScript has loaded the forecast. No direct request to a private endpoint is needed. Follow the WWIS attribution and reproduction guidance. [WMO data guide](https://worldweather.wmo.int/en/dataguide.html) · [WMO notes for users](https://worldweather.wmo.int/en/note.html)

The parser uses Jsoup to isolate the forecast rows and issue timestamp. It checks the Celsius unit, finite temperatures, minimum at or below maximum, condition text, and ascending dates. A date without a year uses the local issue date to resolve year rollover and must fall within the issue date through the following 14 days. The provider’s forecast text is kept verbatim. Forecast dates are local and timestamp fields are UTC instants. The repository validates a whole snapshot before serializing it to a temp file and replacing the final file atomically.

## API and dashboard

- `GET /api/v1/weather` returns available snapshots. `GET /api/v1/weather/{cityId}` returns one snapshot or the existing 404/503 error JSON.
- Preserve the v1 field names. A WMO snapshot uses `source: "WMO World Weather Information Service"`, includes `forecastIssuedAt`, has `current: null`, and returns `hourlyForecast: []`. Each item in `dailyForecast` has date, Celsius high and low, and original `condition`. Unavailable legacy measurements are null.
- Legacy stored Open-Meteo snapshots must still pass the original source-specific validation, including current data and exact hourly/daily counts. Their output shape remains compatible.
- The dashboard toggles panels from the response, derives the forecast label from the returned count, and uses the snapshot’s attribution. Refresh only reads the latest file.

## Runtime defaults

| Setting | Default |
|---|---|
| `PORT` | 8080 |
| `weather.collection.enabled` | true |
| `weather.collection.fixed-delay` | 6h |
| `weather.browser.page-timeout` | 20s |
| `weather.browser.forecast-timeout` | 15s |
| `weather.storage.directory` | data |

City IDs and WMO location IDs are in application.yml. Local Selenium can find Chrome and its driver with Selenium Manager. Docker supplies Chromium and ChromeDriver from the same Debian repository and sets their paths explicitly. On Render, use one Docker Web Service and a `/` health check. To preserve files across deploys, mount a persistent disk at `/var/data` and set `WEATHER_STORAGE_DIRECTORY=/var/data/weather`.
