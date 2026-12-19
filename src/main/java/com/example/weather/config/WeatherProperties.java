package com.example.weather.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

@Validated
@ConfigurationProperties("weather")
public record WeatherProperties(
        @NotNull @Valid Provider provider,
        @NotNull @Valid Collection collection,
        @NotNull @Valid Storage storage,
        @NotEmpty List<@NotNull @Valid City> cities) {

    @AssertTrue(message = "City IDs must be unique")
    public boolean isCityIdsUnique() {
        return cities == null || cities.stream().filter(java.util.Objects::nonNull)
                .map(City::id).distinct().count() == cities.size();
    }

    public record Provider(
            @NotNull URI baseUrl,
            @NotNull @DurationMin(millis = 1) Duration connectTimeout,
            @NotNull @DurationMin(millis = 1) Duration readTimeout) {

        @AssertTrue(message = "Provider base URL must be an absolute HTTP(S) URL without query or fragment")
        public boolean isHttpBaseUrl() {
            return baseUrl != null && baseUrl.getHost() != null
                    && ("https".equalsIgnoreCase(baseUrl.getScheme()) || "http".equalsIgnoreCase(baseUrl.getScheme()))
                    && baseUrl.getRawQuery() == null && baseUrl.getRawFragment() == null;
        }
    }

    public record Collection(boolean enabled, @NotNull @DurationMin(millis = 1) Duration fixedDelay) {}

    public record Storage(@NotNull Path directory) {}

    public record City(
            @NotBlank @Pattern(regexp = "[a-z0-9-]+") String id,
            @NotBlank String name,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
}
