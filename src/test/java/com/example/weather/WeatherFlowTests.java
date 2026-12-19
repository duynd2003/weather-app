package com.example.weather;

import com.example.weather.collector.WeatherCollector;
import com.example.weather.config.WeatherProperties;
import com.example.weather.repository.JsonWeatherRepository;
import com.example.weather.scheduler.WeatherScheduler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.MockServerRestClientCustomizer;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.Order;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "weather.collection.enabled=false")
@AutoConfigureMockMvc
class WeatherFlowTests {
    private static final String API = "/api/v1/weather";
    private static final Instant FIRST_FETCH = Instant.parse("2026-12-19T10:32:00Z");
    private static final Instant SECOND_FETCH = FIRST_FETCH.plusSeconds(1800);
    @TempDir static Path storage;

    @DynamicPropertySource
    static void configureStorage(DynamicPropertyRegistry registry) {
        registry.add("weather.storage.directory", () -> storage.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired WeatherCollector collector;
    @Autowired JsonWeatherRepository repository;
    @Autowired WeatherProperties properties;
    @Autowired ObjectMapper json;
    @Autowired ApplicationContext context;
    @Autowired MockServerRestClientCustomizer mockHttp;
    @Autowired AtomicReference<Instant> now;
    MockRestServiceServer upstream;

    @BeforeEach
    void reset() throws IOException {
        upstream = mockHttp.getServer();
        upstream.reset();
        now.set(FIRST_FETCH);
        for (var city : properties.cities()) {
            Files.deleteIfExists(storage.resolve(city.id() + ".json"));
        }
    }

    @Test
    void collectsAllCitiesAndServesTheFixtureContract() throws Exception {
        expectSuccessForAll(fixture("open-meteo-valid.json"));
        collector.collect();
        upstream.verify();
        try (var files = Files.list(storage)) {
            assertThat(files.map(path -> path.getFileName().toString()))
                    .containsExactlyInAnyOrder("hanoi.json", "danang.json", "hochiminh.json");
        }
        mvc.perform(get(API + "/hanoi")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(content().json(fixture("expected-weather-response.json"), STRICT));
        mvc.perform(get(API)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].cityId").value(contains("hanoi", "danang", "hochiminh")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http-error", "missing-field", "uneven-series", "invalid-time", "numeric-string"})
    void keepsPriorBytesAndStillCollectsOtherCities(String failure) throws Exception {
        var good = fixture("open-meteo-valid.json");
        expectSuccessForAll(good);
        collector.collect();
        upstream.verify();
        var previous = Files.readAllBytes(storage.resolve("hanoi.json"));
        upstream.reset();
        now.set(SECOND_FETCH);

        if (failure.equals("http-error")) {
            expectCity("21.0285").andRespond(withServerError());
        } else {
            var invalid = (ObjectNode) json.readTree(good);
            var current = (ObjectNode) invalid.get("current");
            switch (failure) {
                case "missing-field" -> current.remove("temperature_2m");
                case "uneven-series" -> ((ArrayNode) invalid.at("/hourly/weather_code")).remove(0);
                case "invalid-time" -> current.put("time", "2026-12-19T25:00");
                case "numeric-string" -> current.put("temperature_2m", "24.5");
                default -> throw new IllegalArgumentException(failure);
            }
            expectCity("21.0285").andRespond(withSuccess(invalid.toString(), APPLICATION_JSON));
        }
        expectCity("16.0544").andRespond(withSuccess(good, APPLICATION_JSON));
        expectCity("10.8231").andRespond(withSuccess(good, APPLICATION_JSON));
        collector.collect();
        upstream.verify();

        assertThat(Files.readAllBytes(storage.resolve("hanoi.json"))).isEqualTo(previous);
        mvc.perform(get(API + "/hanoi")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(FIRST_FETCH.toString()));
        mvc.perform(get(API + "/danang")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(SECOND_FETCH.toString()));
        mvc.perform(get(API + "/hochiminh")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(SECOND_FETCH.toString()));
    }

    @Test
    void readEndpointsIgnoreMissingInvalidAndUnconfiguredFiles() throws Exception {
        assertThat(context.getBeansOfType(WeatherScheduler.class)).isEmpty();
        mvc.perform(get(API)).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get(API + "/hanoi")).andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("WEATHER_UNAVAILABLE"));
        var saved = fixture("expected-weather-response.json");
        Files.writeString(storage.resolve("hanoi.json"), saved);
        Files.writeString(storage.resolve("danang.json"), "{");
        Files.writeString(storage.resolve("hochiminh.json"), saved);
        var unknownFile = storage.resolve("unknown.json");
        try {
            Files.writeString(unknownFile, saved);
            mvc.perform(get(API + "/unknown")).andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                    .andExpect(jsonPath("$.code").value("CITY_NOT_FOUND"));
            mvc.perform(get(API + "/danang")).andExpect(status().isServiceUnavailable());
            mvc.perform(get(API + "/hochiminh")).andExpect(status().isServiceUnavailable());
            mvc.perform(get(API)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].cityId").value(contains("hanoi")));
            upstream.verify();
        } finally {
            Files.deleteIfExists(unknownFile);
        }
    }

    @Test
    void failedAtomicMoveLeavesDestinationAndCleansTempFile() throws Exception {
        var city = properties.cities().getFirst();
        var snapshot = json.readValue(fixture("expected-weather-response.json"),
                com.example.weather.dto.WeatherSnapshot.class);
        Path destination = Files.createDirectory(storage.resolve("hanoi.json"));
        Path marker = Files.writeString(destination.resolve("marker"), "keep");
        try {
            assertThatThrownBy(() -> repository.save(city, snapshot)).isInstanceOf(IOException.class);
            assertThat(Files.readString(marker)).isEqualTo("keep");
            try (var files = Files.list(storage)) {
                assertThat(files).containsExactly(destination);
            }
        } finally {
            Files.deleteIfExists(marker);
            Files.deleteIfExists(destination);
        }
    }

    private void expectSuccessForAll(String body) {
        for (var city : properties.cities()) {
            expectCity(city.latitude().toString()).andRespond(withSuccess(body, APPLICATION_JSON));
        }
    }

    private org.springframework.test.web.client.ResponseActions expectCity(String latitude) {
        return upstream.expect(once(), request -> assertThat(request.getURI().getPath()).isEqualTo("/v1/forecast"))
                .andExpect(method(GET))
                .andExpect(queryParam("latitude", latitude))
                .andExpect(queryParam("timezone", "Asia/Ho_Chi_Minh"))
                .andExpect(queryParam("forecast_days", "7"));
    }

    private static String fixture(String name) throws IOException {
        try (var input = WeatherFlowTests.class.getResourceAsStream("/fixtures/" + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Dependencies {
        @Bean
        @Order(100)
        MockServerRestClientCustomizer mockUpstream() {
            return new MockServerRestClientCustomizer();
        }

        @Bean
        AtomicReference<Instant> fixtureTime() {
            return new AtomicReference<>(FIRST_FETCH);
        }

        @Bean
        @Primary
        Clock fixtureClock(AtomicReference<Instant> time) {
            return org.mockito.Mockito.mock(Clock.class, call -> {
                if (call.getMethod().getName().equals("instant")) {
                    return time.get();
                }
                return org.mockito.Answers.RETURNS_DEFAULTS.answer(call);
            });
        }
    }
}
