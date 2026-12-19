package com.example.weather.service;

import com.example.weather.config.WeatherProperties;
import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.repository.JsonWeatherRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class WeatherService {
    private final WeatherProperties properties;
    private final JsonWeatherRepository repository;

    public WeatherService(WeatherProperties properties, JsonWeatherRepository repository) {
        this.properties = properties;
        this.repository = repository;
    }

    public List<WeatherSnapshot> findAll() {
        return properties.cities().stream().map(repository::read).flatMap(Optional::stream).toList();
    }

    public WeatherSnapshot find(String cityId) {
        var city = properties.cities().stream().filter(candidate -> candidate.id().equals(cityId))
                .findFirst().orElseThrow(WeatherException.CityNotFound::new);
        return repository.read(city).orElseThrow(WeatherException.Unavailable::new);
    }
}
