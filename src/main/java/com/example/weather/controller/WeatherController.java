package com.example.weather.controller;

import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.service.WeatherException;
import com.example.weather.service.WeatherService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/v1/weather", produces = APPLICATION_JSON_VALUE)
public class WeatherController {
    private final WeatherService service;

    public WeatherController(WeatherService service) {
        this.service = service;
    }

    @GetMapping
    public List<WeatherSnapshot> findAll() {
        return service.findAll();
    }

    @GetMapping("/{cityId}")
    public WeatherSnapshot find(@PathVariable String cityId) {
        return service.find(cityId);
    }

    @ExceptionHandler(WeatherException.CityNotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorResponse cityNotFound() {
        return new ErrorResponse("CITY_NOT_FOUND", "City is not supported");
    }

    @ExceptionHandler(WeatherException.Unavailable.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    ErrorResponse unavailable() {
        return new ErrorResponse("WEATHER_UNAVAILABLE", "Weather data is not available");
    }

    record ErrorResponse(String code, String message) {}
}
