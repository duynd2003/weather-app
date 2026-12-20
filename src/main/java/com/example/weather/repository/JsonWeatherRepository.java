package com.example.weather.repository;

import com.example.weather.config.WeatherProperties;
import com.example.weather.config.WeatherProperties.City;
import com.example.weather.dto.WeatherSnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

@Repository
public class JsonWeatherRepository {
    private static final Logger log = LoggerFactory.getLogger(JsonWeatherRepository.class);
    private final Path directory;
    private final ObjectMapper mapper;
    private final Validator validator;

    public JsonWeatherRepository(WeatherProperties properties, ObjectMapper mapper, Validator validator) {
        this.directory = properties.storage().directory().toAbsolutePath().normalize();
        this.mapper = mapper;
        this.validator = validator;
    }

    public void save(City city, WeatherSnapshot snapshot) throws IOException {
        if (!isValid(city, snapshot)) {
            throw new IllegalArgumentException("Invalid snapshot");
        }
        Path destination = file(city);
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, city.id() + "-", ".tmp");
        try {
            mapper.writeValue(temp.toFile(), snapshot);
            Files.move(temp, destination, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Optional<WeatherSnapshot> read(City city) {
        try (var input = Files.newInputStream(file(city))) {
            var snapshot = mapper.readValue(input, WeatherSnapshot.class);
            if (isValid(city, snapshot)) {
                return Optional.of(snapshot);
            }
            log.warn("Invalid saved snapshot for {}", city.id());
        } catch (NoSuchFileException ignored) {
            // A city has no data until its first successful collection.
        } catch (IOException | IllegalArgumentException | DateTimeException e) {
            log.warn("Could not read saved snapshot for {} ({})", city.id(), e.getClass().getSimpleName());
        }
        return Optional.empty();
    }

    private boolean isValid(City city, WeatherSnapshot snapshot) {
        if (snapshot == null || !city.id().equals(snapshot.cityId())
                || !WeatherSnapshot.TIMEZONE.equals(snapshot.timezone())
                || !validator.validate(snapshot).isEmpty()) {
            return false;
        }
        if (WeatherSnapshot.WMO_SOURCE.equals(snapshot.source())) {
            return isWmoForecast(snapshot);
        }
        if (!WeatherSnapshot.SOURCE.equals(snapshot.source()) || snapshot.current() == null
                || snapshot.hourlyForecast().size() != WeatherSnapshot.HOURS
                || snapshot.dailyForecast().size() != WeatherSnapshot.DAYS) {
            return false;
        }
        var localTime = snapshot.current().weatherTime().atZone(ZoneId.of(WeatherSnapshot.TIMEZONE));
        var firstHour = localTime.truncatedTo(ChronoUnit.HOURS).toInstant();
        for (int i = 0; i < WeatherSnapshot.HOURS; i++) {
            if (!firstHour.plus(i, ChronoUnit.HOURS).equals(snapshot.hourlyForecast().get(i).time())) {
                return false;
            }
        }
        var firstDay = localTime.toLocalDate();
        for (int i = 0; i < WeatherSnapshot.DAYS; i++) {
            var day = snapshot.dailyForecast().get(i);
            if (!firstDay.plusDays(i).equals(day.date()) || day.weatherCode() == null
                    || day.maxPrecipitationProbabilityPercent() == null || day.sunrise() == null
                    || day.sunset() == null || day.maxUvIndex() == null) {
                return false;
            }
        }
        return true;
    }

    private boolean isWmoForecast(WeatherSnapshot snapshot) {
        if (snapshot.current() != null || !snapshot.hourlyForecast().isEmpty() || snapshot.forecastIssuedAt() == null) {
            return false;
        }
        var issueDate = snapshot.forecastIssuedAt().atZone(ZoneId.of(WeatherSnapshot.TIMEZONE)).toLocalDate();
        var previous = issueDate.minusDays(1);
        for (var day : snapshot.dailyForecast()) {
            if (!day.date().isAfter(previous) || day.date().isAfter(issueDate.plusDays(14))
                    || day.minTemperatureCelsius() > day.maxTemperatureCelsius()
                    || day.condition() == null || day.condition().isBlank()
                    || day.weatherCode() != null || day.maxPrecipitationProbabilityPercent() != null
                    || day.sunrise() != null || day.sunset() != null || day.maxUvIndex() != null) {
                return false;
            }
            previous = day.date();
        }
        return true;
    }

    private Path file(City city) {
        return directory.resolve(city.id() + ".json");
    }
}
