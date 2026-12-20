package com.example.weather;

import com.example.weather.client.WmoBrowser;
import com.example.weather.collector.WeatherCollector;
import com.example.weather.config.WeatherProperties;
import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.repository.JsonWeatherRepository;
import com.example.weather.scheduler.WeatherScheduler;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "weather.collection.enabled=false")
@AutoConfigureMockMvc
class WeatherFlowTests {
    private static final String API = "/api/v1/weather";
    private static final Instant FIRST_FETCH = Instant.parse("2026-12-31T10:32:00Z");
    private static final Instant SECOND_FETCH = FIRST_FETCH.plusSeconds(6 * 3600);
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
    @Autowired AtomicReference<Instant> now;
    @MockitoBean WmoBrowser browser;
    WebDriver driver;

    @BeforeEach
    void reset() throws IOException {
        now.set(FIRST_FETCH);
        driver = mock(WebDriver.class);
        for (var city : properties.cities()) {
            Files.deleteIfExists(storage.resolve(city.id() + ".json"));
        }
    }

    @Test
    void collectsAllCitiesAndServesVariableForecastLengths() throws Exception {
        var fixture = fixture("wmo-forecast.html");
        expectSuccessForAll(fixture);
        int secondRow = fixture.indexOf("<div class=\"city_forecast_day_object\">", fixture.indexOf("Cloudy"));
        int endOfForecast = fixture.indexOf("<p class=\"city_forecast_issuetime\">");
        var oneDay = fixture.substring(0, secondRow) + "</div>" + fixture.substring(endOfForecast);
        when(browser.loadForecast(driver, properties.cities().get(1))).thenReturn(oneDay);
        collector.collect();
        verify(browser).open();
        verify(driver).quit();

        try (var files = Files.list(storage)) {
            assertThat(files.map(path -> path.getFileName().toString()))
                    .containsExactlyInAnyOrder("hanoi.json", "danang.json", "hochiminh.json");
        }
        mvc.perform(get(API + "/hanoi")).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.current").value(nullValue()))
                .andExpect(jsonPath("$.source").value(WeatherSnapshot.WMO_SOURCE))
                .andExpect(jsonPath("$.forecastIssuedAt").value("2026-12-31T08:30:00Z"))
                .andExpect(jsonPath("$.fetchedAt").value(FIRST_FETCH.toString()))
                .andExpect(jsonPath("$.hourlyForecast").isEmpty())
                .andExpect(jsonPath("$.dailyForecast[*].date").value(contains("2026-12-31", "2027-01-01", "2027-01-02")))
                .andExpect(jsonPath("$.dailyForecast[2].minTemperatureCelsius").value(12.5))
                .andExpect(jsonPath("$.dailyForecast[2].condition").value("Light Rain"))
                .andExpect(jsonPath("$.dailyForecast[2].maxPrecipitationProbabilityPercent").value(nullValue()));
        mvc.perform(get(API + "/danang")).andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyForecast.length()").value(1));
        mvc.perform(get(API)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].cityId").value(contains("hanoi", "danang", "hochiminh")));
    }

    @Test
    void usesFreshDiskSnapshotsAndOnlyCrawlsMissingCities() throws Exception {
        expectSuccessForAll(fixture("wmo-forecast.html"));
        collector.collect();
        var saved = Files.readAllBytes(storage.resolve("hanoi.json"));
        clearInvocations(browser, driver);
        now.set(FIRST_FETCH.plusSeconds(1800));

        collector.collect();
        verifyNoInteractions(browser, driver);

        Files.delete(storage.resolve("danang.json"));
        collector.collect();
        verify(browser).open();
        verify(browser).loadForecast(driver, properties.cities().get(1));
        verifyNoMoreInteractions(browser);
        verify(driver).quit();
        assertThat(Files.readAllBytes(storage.resolve("hanoi.json"))).isEqualTo(saved);
        mvc.perform(get(API + "/danang")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(now.get().toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"timeout", "missing-field", "misaligned-row", "invalid-date", "invalid-temperature"})
    void keepsPriorBytesAndStillCollectsOtherCities(String failure) throws Exception {
        var good = fixture("wmo-forecast.html");
        expectSuccessForAll(good);
        collector.collect();
        var previous = Files.readAllBytes(storage.resolve("hanoi.json"));
        now.set(SECOND_FETCH);

        var hanoi = properties.cities().getFirst();
        if (failure.equals("timeout")) {
            when(browser.loadForecast(driver, hanoi)).thenThrow(new TimeoutException("synthetic timeout"));
        } else {
            String invalid = switch (failure) {
                case "missing-field" -> good.replace("12°C", "");
                case "misaligned-row" -> good.replace("1 Jan<br>(Fri)", "31 Dec<br>(Thu)");
                case "invalid-date" -> good.replace("31 Dec<br>(Thu)", "31 Feb<br>(Thu)");
                case "invalid-temperature" -> good.replace("12°C", "unknown");
                default -> throw new IllegalArgumentException(failure);
            };
            when(browser.loadForecast(driver, hanoi)).thenReturn(invalid);
        }
        collector.collect();

        assertThat(Files.readAllBytes(storage.resolve("hanoi.json"))).isEqualTo(previous);
        verify(driver, times(2)).quit();
        mvc.perform(get(API + "/hanoi")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(FIRST_FETCH.toString()));
        mvc.perform(get(API + "/danang")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(SECOND_FETCH.toString()));
        mvc.perform(get(API + "/hochiminh")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fetchedAt").value(SECOND_FETCH.toString()));
    }

    @Test
    void readEndpointsIgnoreMissingInvalidAndUnconfiguredFilesAndServeLegacyContract() throws Exception {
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
            mvc.perform(get(API + "/hanoi")).andExpect(status().isOk())
                    .andExpect(content().json(saved, STRICT));
            mvc.perform(get(API + "/unknown")).andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                    .andExpect(jsonPath("$.code").value("CITY_NOT_FOUND"));
            mvc.perform(get(API + "/danang")).andExpect(status().isServiceUnavailable());
            mvc.perform(get(API + "/hochiminh")).andExpect(status().isServiceUnavailable());
            mvc.perform(get(API)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].cityId").value(contains("hanoi")));
            verifyNoInteractions(browser);
        } finally {
            Files.deleteIfExists(unknownFile);
        }
    }

    @Test
    void failedAtomicMoveLeavesDestinationAndCleansTempFile() throws Exception {
        var city = properties.cities().getFirst();
        var snapshot = json.readValue(fixture("expected-weather-response.json"), WeatherSnapshot.class);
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
        when(browser.open()).thenReturn(driver);
        when(browser.loadForecast(eq(driver), any())).thenReturn(body);
    }

    private static String fixture(String name) throws IOException {
        try (var input = WeatherFlowTests.class.getResourceAsStream("/fixtures/" + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Dependencies {
        @Bean
        AtomicReference<Instant> fixtureTime() {
            return new AtomicReference<>(FIRST_FETCH);
        }

        @Bean
        @Primary
        Clock fixtureClock(AtomicReference<Instant> time) {
            var clock = mock(Clock.class);
            when(clock.instant()).thenAnswer(ignored -> time.get());
            when(clock.getZone()).thenReturn(ZoneOffset.UTC);
            return clock;
        }
    }
}
