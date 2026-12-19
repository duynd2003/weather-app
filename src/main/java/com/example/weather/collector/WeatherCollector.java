package com.example.weather.collector;

import com.example.weather.client.WeatherClient;
import com.example.weather.config.WeatherProperties;
import com.example.weather.repository.JsonWeatherRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.time.DateTimeException;

@Component
public class WeatherCollector {
    private static final Logger log = LoggerFactory.getLogger(WeatherCollector.class);
    private final WeatherProperties properties;
    private final WeatherClient client;
    private final JsonWeatherRepository repository;

    public WeatherCollector(WeatherProperties properties, WeatherClient client, JsonWeatherRepository repository) {
        this.properties = properties;
        this.client = client;
        this.repository = repository;
    }

    public void collect() {
        for (var city : properties.cities()) {
            try {
                var snapshot = client.fetch(city);
                repository.save(city, snapshot);
                log.info("Saved weather for {} at {}", city.id(), snapshot.fetchedAt());
            } catch (RestClientResponseException e) {
                log.warn("Weather collection failed for {}: upstream HTTP {}", city.id(), e.getStatusCode().value());
            } catch (RestClientException | IOException e) {
                log.warn("Weather collection failed for {} ({})", city.id(), e.getClass().getSimpleName());
            } catch (IllegalArgumentException | DateTimeException e) {
                log.warn("Weather collection rejected forecast for {}: {}", city.id(), e.getMessage());
            }
        }
    }
}
