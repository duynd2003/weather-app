package com.example.weather.client;

import com.example.weather.config.WeatherProperties;
import com.example.weather.config.WeatherProperties.City;
import com.example.weather.dto.WeatherSnapshot;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WeatherClient {
    private static final String CURRENT = "temperature_2m,apparent_temperature,relative_humidity_2m,"
            + "precipitation,weather_code,cloud_cover,surface_pressure,wind_speed_10m,wind_direction_10m,is_day";
    private static final String HOURLY = "temperature_2m,relative_humidity_2m,precipitation_probability,weather_code";
    private static final String DAILY = "temperature_2m_max,temperature_2m_min,precipitation_probability_max,"
            + "weather_code,sunrise,sunset,uv_index_max";

    private final RestClient client;
    private final WeatherMapper mapper;

    public WeatherClient(RestClient.Builder builder, WeatherProperties properties, WeatherMapper mapper) {
        this.client = builder.baseUrl(properties.provider().baseUrl().toString()).build();
        this.mapper = mapper;
    }

    public WeatherSnapshot fetch(City city) {
        var response = client.get().uri(uri -> uri.path("/v1/forecast")
                        .queryParam("latitude", city.latitude())
                        .queryParam("longitude", city.longitude())
                        .queryParam("timezone", WeatherSnapshot.TIMEZONE)
                        .queryParam("temperature_unit", "celsius")
                        .queryParam("wind_speed_unit", "kmh")
                        .queryParam("precipitation_unit", "mm")
                        .queryParam("forecast_days", WeatherSnapshot.DAYS)
                        .queryParam("current", CURRENT)
                        .queryParam("hourly", HOURLY)
                        .queryParam("daily", DAILY)
                        .build())
                .accept(MediaType.APPLICATION_JSON).retrieve().body(OpenMeteoResponse.class);
        return mapper.map(city, response);
    }
}
