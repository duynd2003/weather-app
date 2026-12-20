package com.example.weather.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WeatherProperties.class)
public class WeatherConfiguration {
    @Bean
    Clock weatherClock() {
        return Clock.systemUTC();
    }
}
