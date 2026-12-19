package com.example.weather;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "weather.collection.enabled=false")
class WeatherApplicationTests {

    @Test
    void contextLoads() {
    }
}
