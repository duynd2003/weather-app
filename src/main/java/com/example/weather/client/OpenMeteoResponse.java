package com.example.weather.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;



import java.util.List;

record OpenMeteoResponse(String timezone, Current current, Hourly hourly, Daily daily) {
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Current(
            String time, Integer interval,
            @JsonProperty("temperature_2m") Double temperature2m, Double apparentTemperature, @JsonProperty("relative_humidity_2m") Double relativeHumidity2m,
            Double precipitation, Integer weatherCode, Double cloudCover,
            Double surfacePressure, @JsonProperty("wind_speed_10m") Double windSpeed10m, @JsonProperty("wind_direction_10m") Double windDirection10m, Integer isDay) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Hourly(List<String> time, @JsonProperty("temperature_2m") List<Double> temperature2m,
                  @JsonProperty("relative_humidity_2m") List<Double> relativeHumidity2m, List<Double> precipitationProbability,
                  List<Integer> weatherCode) {}

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Daily(List<String> time, @JsonProperty("temperature_2m_max") List<Double> temperature2mMax, @JsonProperty("temperature_2m_min") List<Double> temperature2mMin,
                 List<Double> precipitationProbabilityMax, List<Integer> weatherCode,
                 List<String> sunrise, List<String> sunset, List<Double> uvIndexMax) {}
}
