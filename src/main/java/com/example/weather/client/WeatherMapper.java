package com.example.weather.client;

import com.example.weather.config.WeatherProperties.City;
import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.dto.WeatherSnapshot.Current;
import com.example.weather.dto.WeatherSnapshot.Day;
import com.example.weather.dto.WeatherSnapshot.Hour;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static com.example.weather.dto.WeatherSnapshot.*;

@Component
class WeatherMapper {
    private static final ZoneId ZONE = ZoneId.of(TIMEZONE);

    private final Clock clock;
    private final Validator validator;

    WeatherMapper(Clock clock, Validator validator) {
        this.clock = clock;
        this.validator = validator;
    }

    WeatherSnapshot map(City city, OpenMeteoResponse response) {
        if (response == null || !TIMEZONE.equals(response.timezone())
                || response.current() == null || response.hourly() == null || response.daily() == null) {
            throw new IllegalArgumentException("Missing forecast groups or unexpected timezone");
        }
        var input = response.current();
        if (input.isDay() == null || (input.isDay() != 0 && input.isDay() != 1)) {
            throw new IllegalArgumentException("Invalid current is_day");
        }
        var localTime = LocalDateTime.parse(required(input.time(), "current.time"));
        var current = validated(new Current(instant(localTime), input.interval(), input.temperature2m(),
                input.apparentTemperature(), input.relativeHumidity2m(), input.precipitation(), input.weatherCode(),
                input.cloudCover(), input.surfacePressure(), input.windSpeed10m(), input.windDirection10m(),
                input.isDay() == 1));
        var hours = hours(response.hourly(), localTime.truncatedTo(ChronoUnit.HOURS));
        var days = days(response.daily(), localTime.toLocalDate());
        return new WeatherSnapshot(city.id(), city.name(), SOURCE, clock.instant(), TIMEZONE, current, hours, days);
    }

    private List<Hour> hours(OpenMeteoResponse.Hourly input, LocalDateTime first) {
        int size = alignedSize(input.time(), input.temperature2m(), input.relativeHumidity2m(),
                input.precipitationProbability(), input.weatherCode());
        var selected = new ArrayList<Hour>(HOURS);
        LocalDateTime previous = null;
        for (int i = 0; i < size; i++) {
            var time = LocalDateTime.parse(input.time().get(i));
            if (!time.equals(time.truncatedTo(ChronoUnit.HOURS)) || (previous != null && !time.isAfter(previous))) {
                throw new IllegalArgumentException("Invalid hourly time series");
            }
            previous = time;
            var hour = validated(new Hour(instant(time), input.temperature2m().get(i),
                    input.relativeHumidity2m().get(i), input.precipitationProbability().get(i),
                    input.weatherCode().get(i)));
            if (!time.isBefore(first) && time.isBefore(first.plusHours(HOURS))) {
                if (!time.equals(first.plusHours(selected.size()))) {
                    throw new IllegalArgumentException("Gap in required hourly forecast");
                }
                selected.add(hour);
            }
        }
        if (selected.size() != HOURS) {
            throw new IllegalArgumentException("Incomplete hourly coverage");
        }
        return List.copyOf(selected);
    }

    private List<Day> days(OpenMeteoResponse.Daily input, LocalDate first) {
        int size = alignedSize(input.time(), input.temperature2mMax(), input.temperature2mMin(),
                input.precipitationProbabilityMax(), input.weatherCode(), input.sunrise(), input.sunset(),
                input.uvIndexMax());
        if (size != DAYS) {
            throw new IllegalArgumentException("Incomplete daily coverage");
        }
        var selected = new ArrayList<Day>(DAYS);
        for (int i = 0; i < size; i++) {
            var date = LocalDate.parse(input.time().get(i));
            if (!date.equals(first.plusDays(i))) {
                throw new IllegalArgumentException("Invalid daily date coverage");
            }
            selected.add(validated(new Day(date, input.temperature2mMax().get(i), input.temperature2mMin().get(i),
                    input.precipitationProbabilityMax().get(i), input.weatherCode().get(i),
                    instant(LocalDateTime.parse(input.sunrise().get(i))),
                    instant(LocalDateTime.parse(input.sunset().get(i))), input.uvIndexMax().get(i))));
        }
        return List.copyOf(selected);
    }

    private static int alignedSize(List<?> times, List<?>... values) {
        int size = required(times, "forecast times").size();
        for (List<?> series : values) {
            if (series == null || series.size() != size || series.stream().anyMatch(value -> value == null)) {
                throw new IllegalArgumentException("Incomplete or misaligned forecast series");
            }
        }
        if (times.stream().anyMatch(time -> time == null)) {
            throw new IllegalArgumentException("Missing forecast time");
        }
        return size;
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value;
    }

    private static Instant instant(LocalDateTime time) {
        return time.atZone(ZONE).toInstant();
    }

    private <T> T validated(T value) {
        var errors = validator.validate(value);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("Invalid forecast field: " + errors.iterator().next().getPropertyPath());
        }
        return value;
    }
}
