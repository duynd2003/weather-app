package com.example.weather.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties("weather")
public record WeatherProperties(
        @NotNull @Valid Browser browser,
        @NotNull @Valid Collection collection,
        @NotNull @Valid Storage storage,
        @NotEmpty List<@NotNull @Valid City> cities) {

    public WeatherProperties {
        if (cities != null && cities.stream().map(City::id).distinct().count() != cities.size()) {
            throw new IllegalArgumentException("City IDs must be unique");
        }
    }

    public record Browser(
            String binary, Path driver, boolean noSandbox,
            @NotNull @DurationMin(millis = 1) Duration pageTimeout,
            @NotNull @DurationMin(millis = 1) Duration forecastTimeout) {}

    public record Collection(boolean enabled, @NotNull @DurationMin(millis = 1) Duration fixedDelay) {}

    public record Storage(@NotNull Path directory) {}

    public record City(
            @NotBlank @Pattern(regexp = "[a-z0-9-]+") String id,
            @NotBlank String name, @NotNull @Positive Integer wmoId) {}
}
