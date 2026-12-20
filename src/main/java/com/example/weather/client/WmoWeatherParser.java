package com.example.weather.client;

import com.example.weather.config.WeatherProperties.City;
import com.example.weather.dto.WeatherSnapshot;
import com.example.weather.dto.WeatherSnapshot.Day;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class WmoWeatherParser {
    private static final ZoneId ZONE = ZoneId.of(WeatherSnapshot.TIMEZONE);
    private static final Pattern DATE = Pattern.compile("^([0-9]{1,2} [A-Za-z]{3})\\s*\\([A-Za-z]{3}\\)$");
    private static final Pattern TEMPERATURE = Pattern.compile("^(-?[0-9]+(?:\\.[0-9]+)?)\\s*°C$");
    private static final Pattern ISSUE = Pattern.compile("^Issued at (.+?) \\(Local Time\\) (.+)$");
    private static final DateTimeFormatter ISSUE_TIME = DateTimeFormatter.ofPattern("h:mm a MMM d, uuuu", Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter FORECAST_DATE = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT);

    private final Clock clock;

    public WmoWeatherParser(Clock clock) {
        this.clock = clock;
    }

    public WeatherSnapshot parse(City city, String html) {
        var page = Jsoup.parse(html);
        var issue = ISSUE.matcher(requiredText(page, ".city_forecast_issuetime"));
        if (!issue.matches()) {
            throw new IllegalArgumentException("Invalid WMO issue time");
        }
        var issuedAt = LocalDateTime.parse(issue.group(1) + " " + issue.group(2), ISSUE_TIME).atZone(ZONE);
        var days = new ArrayList<Day>();
        LocalDate previous = null;
        for (var row : page.select(".city_fc_block .city_forecast_day_object")) {
            var date = forecastDate(row, issuedAt.toLocalDate());
            if (previous != null && !date.isAfter(previous)) {
                throw new IllegalArgumentException("WMO forecast dates must be in ascending order");
            }
            double min = temperature(row, ".min_temp_box");
            double max = temperature(row, ".max_temp_icon");
            if (min > max) {
                throw new IllegalArgumentException("Invalid WMO temperature range");
            }
            var condition = requiredText(row, ".city_fc_desc");
            days.add(new Day(date, max, min, null, null, null, null, null, condition));
            previous = date;
        }
        if (days.isEmpty()) {
            throw new IllegalArgumentException("WMO page has no forecast rows");
        }
        return new WeatherSnapshot(city.id(), city.name(), WeatherSnapshot.WMO_SOURCE, clock.instant(),
                WeatherSnapshot.TIMEZONE, null, List.of(), List.copyOf(days), issuedAt.toInstant());
    }

    private static LocalDate forecastDate(Element row, LocalDate issueDate) {
        var text = DATE.matcher(requiredText(row, ".city_fc_date"));
        if (!text.matches()) {
            throw new IllegalArgumentException("Invalid WMO forecast date");
        }
        var monthDay = MonthDay.parse(text.group(1), FORECAST_DATE);
        int year = issueDate.getYear();
        if (monthDay.compareTo(MonthDay.from(issueDate)) < 0) {
            year++;
        }
        if (!monthDay.isValidYear(year)) {
            throw new IllegalArgumentException("Invalid WMO forecast year");
        }
        var date = monthDay.atYear(year);
        if (date.isAfter(issueDate.plusDays(14))) {
            throw new IllegalArgumentException("WMO forecast date is outside the expected horizon");
        }
        return date;
    }

    private static double temperature(Element row, String selector) {
        var value = TEMPERATURE.matcher(requiredText(row, selector));
        if (!value.matches()) {
            throw new IllegalArgumentException("Invalid WMO Celsius temperature");
        }
        return Double.parseDouble(value.group(1));
    }

    private static String requiredText(Element root, String selector) {
        var element = root.selectFirst(selector);
        if (element == null || element.text().isBlank()) {
            throw new IllegalArgumentException("Missing WMO forecast field: " + selector);
        }
        return element.text();
    }
}
