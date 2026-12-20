"use strict";

const api = "/api/v1/weather";
const city = document.querySelector("#city");
const refresh = document.querySelector("#refresh");
const dashboard = document.querySelector("#dashboard");
const status = document.querySelector("#status");
const number = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 1 });
const localTime = { timeZone: "Asia/Ho_Chi_Minh", hour: "2-digit", minute: "2-digit", hourCycle: "h23" };
const hourFormat = new Intl.DateTimeFormat("vi-VN", localTime);
const updatedFormat = new Intl.DateTimeFormat("vi-VN", {
    ...localTime, day: "2-digit", month: "2-digit", year: "numeric"
});
const dayFormat = new Intl.DateTimeFormat("vi-VN", {
    timeZone: "UTC", weekday: "short", day: "2-digit", month: "2-digit"
});
let activeRequest;
let shownCity;

function weather(code, isDay = true) {
    if (code === 0) return isDay ? ["Trời quang", "☀"] : ["Trời quang", "☾"];
    if (code === 1 || code === 2) return ["Có mây", "⛅︎"];
    if (code === 3) return ["Nhiều mây", "☁"];
    if ([45, 48].includes(code)) return ["Sương mù", "≋"];
    if ([51, 53, 55, 56, 57].includes(code)) return ["Mưa phùn", "☂"];
    if ([61, 63, 65, 66, 67, 80, 81, 82].includes(code)) return ["Có mưa", "☂"];
    if ([71, 73, 75, 77, 85, 86].includes(code)) return ["Có tuyết", "❄"];
    if ([95, 96, 99].includes(code)) return ["Dông", "ϟ"];
    return ["Chưa rõ điều kiện", "—"];
}

function element(tag, text, className) {
    const node = document.createElement(tag);
    node.textContent = text;
    if (className) node.className = className;
    return node;
}

function timeLabel(value, formatter) {
    const node = element("time", formatter.format(new Date(value)));
    node.dateTime = value;
    return node;
}

function forecastIcon(icon, label, className) {
    const node = element("span", icon, className);
    if (label) {
        node.setAttribute("role", "img");
        node.setAttribute("aria-label", label);
        node.title = label;
    } else {
        node.setAttribute("aria-hidden", "true");
    }
    return node;
}

function rainChance(chance) {
    const percent = number.format(chance) + "%";
    const node = element("span", "☂ " + percent, "rain");
    node.title = "Khả năng có mưa: " + percent;
    return node;
}

function hourlyItem(hour, daylight) {
    const time = Date.parse(hour.time);
    const isDay = daylight.some(([sunrise, sunset]) => time >= sunrise && time < sunset);
    const [label, icon] = weather(hour.weatherCode, isDay);
    const item = document.createElement("li");
    item.append(timeLabel(hour.time, hourFormat), forecastIcon(icon, label, "hourly-icon"),
        element("strong", number.format(hour.temperatureCelsius) + "°"), rainChance(hour.precipitationProbabilityPercent));
    return item;
}

function dailyItem(day) {
    const [label, icon] = weather(day.weatherCode);
    const item = document.createElement("li");
    const condition = element("span", "", "day-condition");
    if (day.weatherCode != null) condition.append(forecastIcon(icon, null, "day-icon"));
    condition.append(element("span", day.condition ?? label));
    const range = element("span", "", "range");
    range.append(element("span", number.format(day.minTemperatureCelsius) + "°", "low"),
        element("strong", number.format(day.maxTemperatureCelsius) + "°"));
    range.title = "Nhiệt độ thấp nhất và cao nhất";
    item.append(timeLabel(day.date, dayFormat), condition);
    if (day.maxPrecipitationProbabilityPercent == null) {
        item.classList.add("day-without-rain");
    } else {
        item.append(rainChance(day.maxPrecipitationProbabilityPercent));
    }
    item.append(range);
    return item;
}

function render(snapshot) {
    const set = (id, text) => { document.getElementById(id).textContent = text; };
    const current = snapshot.current;
    document.querySelector("#current-overview").hidden = !current;
    document.querySelector("#forecast-summary").hidden = !snapshot.forecastIssuedAt;
    if (snapshot.forecastIssuedAt) {
        set("forecast-city", snapshot.cityName);
        const issued = document.querySelector("#issued");
        issued.textContent = updatedFormat.format(new Date(snapshot.forecastIssuedAt));
        issued.dateTime = snapshot.forecastIssuedAt;
    }
    if (current) {
        const [label, icon] = weather(current.weatherCode, current.isDay);
        set("city-name", snapshot.cityName);
        set("temperature", number.format(current.temperatureCelsius));
        set("conditions", label);
        set("current-icon", icon);
        set("feels-like", number.format(current.feelsLikeCelsius) + " °C");
        set("humidity", number.format(current.humidityPercent) + "%");
        set("wind", number.format(current.windSpeedKmh) + " km/h");
        set("rain", number.format(current.precipitationMm) + " mm");
    }
    const updated = document.querySelector("#updated");
    updated.textContent = updatedFormat.format(new Date(snapshot.fetchedAt));
    updated.dateTime = snapshot.fetchedAt;
    const source = document.querySelector("#source-link");
    source.textContent = snapshot.source;
    source.href = snapshot.source === "Open-Meteo" ? "https://open-meteo.com/" : "https://worldweather.wmo.int/";
    document.querySelector("#source").hidden = false;
    const hourly = document.querySelector("#hourly");
    document.querySelector("#hourly-section").hidden = snapshot.hourlyForecast.length === 0;
    const daylight = snapshot.dailyForecast.map(day => [Date.parse(day.sunrise), Date.parse(day.sunset)]);
    hourly.replaceChildren(...snapshot.hourlyForecast.map(hour => hourlyItem(hour, daylight)));
    hourly.scrollLeft = 0;
    document.querySelector("#daily").replaceChildren(...snapshot.dailyForecast.map(dailyItem));
}

async function loadWeather() {
    activeRequest?.abort();
    const request = new AbortController();
    activeRequest = request;
    const selected = city.value;
    dashboard.hidden = shownCity !== selected;
    document.querySelector("#source").hidden = dashboard.hidden;
    refresh.disabled = true;
    status.removeAttribute("data-error");
    status.textContent = "Đang tải dữ liệu thời tiết…";
    try {
        const response = await fetch(api + "/" + encodeURIComponent(selected), {
            signal: request.signal, cache: "no-store"
        });
        if (request !== activeRequest) return;
        if (response.status === 503) {
            status.setAttribute("data-error", "");
            status.textContent = "Thành phố này chưa có dữ liệu. Vui lòng thử lại sau.";
            return;
        }
        if (response.status === 404) {
            status.setAttribute("data-error", "");
            status.textContent = "Thành phố này hiện chưa được hỗ trợ.";
            return;
        }
        if (!response.ok) throw new Error("Weather request failed");
        const snapshot = await response.json();
        if (request !== activeRequest) return;
        render(snapshot);
        shownCity = selected;
        dashboard.hidden = false;
        status.textContent = "";
    } catch {
        if (request !== activeRequest) return;
        status.setAttribute("data-error", "");
        status.textContent = "Không tải được dữ liệu thời tiết. Vui lòng thử lại.";
    } finally {
        if (request === activeRequest) refresh.disabled = false;
    }
}

city.addEventListener("change", loadWeather);
refresh.addEventListener("click", loadWeather);
loadWeather();
