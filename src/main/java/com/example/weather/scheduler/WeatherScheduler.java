package com.example.weather.scheduler;

import com.example.weather.collector.WeatherCollector;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "weather.collection", name = "enabled", havingValue = "true")
public class WeatherScheduler {
    private final WeatherCollector collector;

    public WeatherScheduler(WeatherCollector collector) {
        this.collector = collector;
    }

    @Scheduled(fixedDelayString = "${weather.collection.fixed-delay}")
    public void collect() {
        collector.collect();
    }
}
