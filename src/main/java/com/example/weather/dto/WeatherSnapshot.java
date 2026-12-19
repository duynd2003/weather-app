package com.example.weather.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record WeatherSnapshot(
        @NotBlank String cityId, @NotBlank String cityName, @NotBlank String source,
        @NotNull Instant fetchedAt, @NotBlank String timezone, @NotNull @Valid Current current,
        @NotNull @Size(min = HOURS, max = HOURS) List<@NotNull @Valid Hour> hourlyForecast,
        @NotNull @Size(min = DAYS, max = DAYS) List<@NotNull @Valid Day> dailyForecast) {

    public static final int HOURS = 24;
    public static final int DAYS = 7;
    public static final String TIMEZONE = "Asia/Ho_Chi_Minh";
    public static final String SOURCE = "Open-Meteo";

    public record Current(
            @NotNull Instant weatherTime, @NotNull @Positive Integer intervalSeconds,
            @NotNull Double temperatureCelsius, @NotNull Double feelsLikeCelsius,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double humidityPercent,
            @NotNull @PositiveOrZero Double precipitationMm, @NotNull Integer weatherCode,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double cloudCoverPercent,
            @NotNull Double surfacePressureHpa, @NotNull @PositiveOrZero Double windSpeedKmh,
            @NotNull @DecimalMin("0") @DecimalMax("360") Double windDirectionDegrees,
            @NotNull Boolean isDay) {
        public Current {
            requireFinite(temperatureCelsius, feelsLikeCelsius, humidityPercent, precipitationMm,
                    cloudCoverPercent, surfacePressureHpa, windSpeedKmh, windDirectionDegrees);
        }
    }

    public record Hour(
            @NotNull Instant time, @NotNull Double temperatureCelsius,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double humidityPercent,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double precipitationProbabilityPercent,
            @NotNull Integer weatherCode) {
        public Hour {
            requireFinite(temperatureCelsius, humidityPercent, precipitationProbabilityPercent);
        }
    }

    public record Day(
            @NotNull LocalDate date, @NotNull Double maxTemperatureCelsius, @NotNull Double minTemperatureCelsius,
            @NotNull @DecimalMin("0") @DecimalMax("100") Double maxPrecipitationProbabilityPercent,
            @NotNull Integer weatherCode, @NotNull Instant sunrise, @NotNull Instant sunset,
            @NotNull Double maxUvIndex) {
        public Day {
            requireFinite(maxTemperatureCelsius, minTemperatureCelsius, maxPrecipitationProbabilityPercent, maxUvIndex);
        }
    }

    private static void requireFinite(Double... values) {
        for (Double value : values) {
            if (value != null && !Double.isFinite(value)) {
                throw new IllegalArgumentException("Non-finite weather value");
            }
        }
    }
}
