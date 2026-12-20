package com.example.weather.client;

import com.example.weather.config.WeatherProperties;
import com.example.weather.config.WeatherProperties.City;
import org.openqa.selenium.By;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeDriverService;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Map;

@Component
public class WmoBrowser {
    private static final String HOST = "worldweather.wmo.int";
    private static final By FORECAST_ROW = By.cssSelector(".city_fc_block .city_forecast_day_object");
    private static final By ISSUE_TIME = By.cssSelector(".city_forecast_issuetime");

    private final WeatherProperties.Browser settings;

    public WmoBrowser(WeatherProperties properties) {
        this.settings = properties.browser();
    }

    public WebDriver open() {
        var options = new ChromeOptions();
        options.setPageLoadStrategy(PageLoadStrategy.EAGER);
        options.addArguments("--headless", "--disable-dev-shm-usage", "--lang=en-US");
        options.setExperimentalOption("prefs", Map.of("profile.managed_default_content_settings.images", 2));
        if (settings.noSandbox()) {
            options.addArguments("--no-sandbox");
        }
        if (settings.binary() != null && !settings.binary().isBlank()) {
            options.setBinary(settings.binary());
        }
        var service = new ChromeDriverService.Builder();
        if (settings.driver() != null) {
            service.usingDriverExecutable(settings.driver().toFile());
        }
        var driver = new ChromeDriver(service.build(), options);
        try {
            driver.manage().timeouts().pageLoadTimeout(settings.pageTimeout());
            return driver;
        } catch (RuntimeException failure) {
            try {
                driver.quit();
            } catch (WebDriverException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    public String loadForecast(WebDriver driver, City city) {
        driver.get("https://" + HOST + "/en/city.html?cityId=" + city.wmoId());
        if (!HOST.equals(URI.create(driver.getCurrentUrl()).getHost())) {
            throw new IllegalArgumentException("Unexpected WMO page destination");
        }
        new WebDriverWait(driver, settings.forecastTimeout()).until(page ->
                !page.findElements(FORECAST_ROW).isEmpty() && page.findElements(ISSUE_TIME).stream()
                        .anyMatch(element -> !element.getText().isBlank()));
        return driver.getPageSource();
    }
}
