package com.example.weather.service;

public final class WeatherException {
    private WeatherException() {}

    public static final class CityNotFound extends RuntimeException {}

    public static final class Unavailable extends RuntimeException {}
}
