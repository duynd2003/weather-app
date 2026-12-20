package com.example.weather.collector;

import com.example.weather.client.WmoBrowser;
import com.example.weather.client.WmoWeatherParser;
import com.example.weather.config.WeatherProperties;
import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.repository.JsonWeatherRepository;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Clock;
import java.time.DateTimeException;

@Component
public class WeatherCollector {
    private static final Logger log = LoggerFactory.getLogger(WeatherCollector.class);
    private final WeatherProperties properties;
    private final WmoBrowser browser;
    private final WmoWeatherParser parser;
    private final JsonWeatherRepository repository;
    private final Clock clock;

    public WeatherCollector(WeatherProperties properties, WmoBrowser browser, WmoWeatherParser parser,
                            JsonWeatherRepository repository, Clock clock) {
        this.properties = properties;
        this.browser = browser;
        this.parser = parser;
        this.repository = repository;
        this.clock = clock;
    }

    public void collect() {
        var now = clock.instant();
        var cutoff = now.minus(properties.collection().fixedDelay());
        var due = properties.cities().stream().filter(city -> repository.read(city)
                .filter(saved -> WeatherSnapshot.WMO_SOURCE.equals(saved.source()))
                .map(saved -> !saved.fetchedAt().isAfter(cutoff) || saved.fetchedAt().isAfter(now))
                .orElse(true)).toList();
        if (due.isEmpty()) {
            log.info("Reusing recent WMO forecasts from disk");
            return;
        }
        WebDriver driver;
        try {
            driver = browser.open();
        } catch (WebDriverException e) {
            log.warn("Could not start the WMO crawler ({})", e.getClass().getSimpleName());
            return;
        }
        try {
            for (var city : due) {
                try {
                    var snapshot = parser.parse(city, browser.loadForecast(driver, city));
                    repository.save(city, snapshot);
                    log.info("Saved {} WMO forecast days for {} at {}", snapshot.dailyForecast().size(),
                            city.id(), snapshot.fetchedAt());
                } catch (WebDriverException | IOException e) {
                    log.warn("Weather collection failed for {} ({})", city.id(), e.getClass().getSimpleName());
                } catch (IllegalArgumentException | DateTimeException e) {
                    log.warn("Weather collection rejected WMO forecast for {}: {}", city.id(), e.getMessage());
                }
            }
        } finally {
            try {
                driver.quit();
            } catch (WebDriverException e) {
                log.warn("Could not close the WMO crawler ({})", e.getClass().getSimpleName());
            }
        }
    }
}
