package com.example.weather.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WeatherProperties.class)
public class WeatherConfiguration {
    @Bean
    @Order(0)
    RestClientCustomizer weatherTimeouts(WeatherProperties properties) {
        return builder -> {
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(properties.provider().connectTimeout());
            factory.setReadTimeout(properties.provider().readTimeout());
            builder.requestFactory(factory);
        };
    }

    @Bean
    Clock weatherClock() {
        return Clock.systemUTC();
    }
}
