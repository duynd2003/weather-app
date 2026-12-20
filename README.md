# Weather App

Weather App collects daily forecasts from the WMO World Weather Information Service pages for Hà Nội, Đà Nẵng and TP.HCM. It keeps one JSON snapshot per city in `data/` and runs at startup and six hours after each completed cycle. The dashboard displays the forecast count provided by WMO. If a restart finds a WMO snapshot younger than the configured interval on disk, the crawler reuses that file. Refresh reads local files. Existing Open-Meteo files remain available with their original attribution until successfully replaced.

## Run and test

Use Java 21 and Maven. Local live collection also needs Chrome or Chromium. Selenium Manager can find a driver for Chrome. Set `WEATHER_BROWSER_BINARY` and `WEATHER_BROWSER_DRIVER` if using a different installation. From the project directory:

```bash
mvn clean verify
mvn spring-boot:run
```

Open `http://localhost:8080` for the Vietnamese dashboard. It displays the latest saved snapshot for the selected city. **Làm mới** reloads that snapshot through the API. Set `PORT` to change the HTTP port. Use [requests/weather.http](requests/weather.http) in an HTTP client to try the endpoints.

| Request | Response |
|---|---|
| `GET /api/v1/weather` | `200` with available snapshots, or `[]` if none are available |
| `GET /api/v1/weather/{cityId}` | `200` with a saved snapshot, `404` for an unknown city, or `503` for a configured city without a readable snapshot |

The default IDs are `hanoi`, `danang` and `hochiminh`. The API reads files only, so GET requests cannot trigger a new forecast fetch. Configuration for the cities, WMO IDs, browser timeouts, scheduling and storage lives in [application.yml](src/main/resources/application.yml). To start without contacting the provider, run the packaged JAR with `--weather.collection.enabled=false`.

Automated tests mock the browser and use synthetic rendered HTML and legacy JSON fixtures in temporary storage. See [verification.md](docs/specs/verification.md) for observed results.


## Docker

Build and run the same JAR and static dashboard in one container. The image includes Chromium and ChromeDriver:

```sh
docker build -t weather-app .
docker run --rm -p 8080:8080 -v weather-data:/app/data weather-app
```

Open [http://localhost:8080](http://localhost:8080). The named volume keeps snapshots across container replacements. To use a different internal port, pass `-e PORT=10000` and map the host port to 10000, for example `-p 8080:10000`.

## Deploy to Render

1. Push the project to a Git repository available to your Render account. In the Render Dashboard, create a **Web Service** and connect that repository and branch.
2. Choose **Docker** as the runtime. Use the repository root as the build context and `./Dockerfile` as the Dockerfile path. Leave the Docker Command blank to use the image entrypoint.
3. In **Advanced**, set the health check path to `/`. Render provides `PORT` and Spring reads it automatically. Use one service instance.
4. For durable weather files, select an instance that supports persistent disks, add a disk mounted at `/var/data`, and set `WEATHER_STORAGE_DIRECTORY=/var/data/weather` in the service environment. With ephemeral storage, snapshots can be lost on restart or redeploy and the startup collection must populate them again.
5. Deploy and open the public service URL. Check `/` for the dashboard and `/api/v1/weather` for available snapshots. If the page reports that data is unavailable, check the startup collection logs and try **Làm mới** after collection completes.

See the Render guides for [Docker deploys](https://render.com/docs/docker), [Web Services](https://render.com/docs/web-services) and [persistent disks](https://render.com/docs/disks).

## Weather data attribution

Forecast data from [WMO World Weather Information Service](https://worldweather.wmo.int/), following its [forecast data guidelines](https://worldweather.wmo.int/en/dataguide.html). Previously saved snapshots identify [Open-Meteo](https://open-meteo.com/) as their source.

## Specification

[Requirements](docs/specs/requirements.md) · [Design](docs/specs/design.md) · [Tasks](docs/specs/tasks.md)

