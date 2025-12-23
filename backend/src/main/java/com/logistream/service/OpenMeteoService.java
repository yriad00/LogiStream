package com.logistream.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.logistream.model.WeatherData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;

@Slf4j
@Service
public class OpenMeteoService {

    private final WebClient webClient;
    private final QuotaService quotaService;

    private static final String API_NAME = "openmeteo";

    // Weather code descriptions
    private static final Map<Integer, String> WEATHER_CODES = Map.ofEntries(
            Map.entry(0, "Clear sky"),
            Map.entry(1, "Mainly clear"),
            Map.entry(2, "Partly cloudy"),
            Map.entry(3, "Overcast"),
            Map.entry(45, "Fog"),
            Map.entry(48, "Depositing rime fog"),
            Map.entry(51, "Light drizzle"),
            Map.entry(53, "Moderate drizzle"),
            Map.entry(55, "Dense drizzle"),
            Map.entry(61, "Slight rain"),
            Map.entry(63, "Moderate rain"),
            Map.entry(65, "Heavy rain"),
            Map.entry(71, "Slight snow"),
            Map.entry(73, "Moderate snow"),
            Map.entry(75, "Heavy snow"),
            Map.entry(77, "Snow grains"),
            Map.entry(80, "Slight rain showers"),
            Map.entry(81, "Moderate rain showers"),
            Map.entry(82, "Violent rain showers"),
            Map.entry(85, "Slight snow showers"),
            Map.entry(86, "Heavy snow showers"),
            Map.entry(95, "Thunderstorm"),
            Map.entry(96, "Thunderstorm with slight hail"),
            Map.entry(99, "Thunderstorm with heavy hail"));

    public OpenMeteoService(
            @Qualifier("openMeteoWebClient") WebClient webClient,
            QuotaService quotaService) {
        this.webClient = webClient;
        this.quotaService = quotaService;
    }

    /**
     * Fetch current weather for a specific location
     */
    public Mono<WeatherData> getWeather(double latitude, double longitude) {
        return quotaService.canMakeRequest(API_NAME)
                .flatMap(allowed -> {
                    if (!allowed) {
                        log.warn("Open-Meteo API quota exceeded, returning default weather");
                        return Mono.just(createDefaultWeather(latitude, longitude));
                    }

                    return quotaService.incrementQuota(API_NAME)
                            .then(fetchWeather(latitude, longitude));
                });
    }

    /**
     * Fetch weather for the center of Europe (default region)
     */
    public Mono<WeatherData> getDefaultRegionWeather() {
        return getWeather(48.8566, 2.3522); // Paris as default center
    }

    private Mono<WeatherData> fetchWeather(double latitude, double longitude) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/forecast")
                        .queryParam("latitude", latitude)
                        .queryParam("longitude", longitude)
                        .queryParam("current",
                                "temperature_2m,relative_humidity_2m,precipitation,weather_code,cloud_cover,wind_speed_10m,wind_direction_10m,surface_pressure")
                        .queryParam("timezone", "auto")
                        .build())
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(response -> parseWeatherResponse(response, latitude, longitude))
                .doOnNext(weather -> log.info("Fetched weather for ({}, {}): {}°C, {}",
                        latitude, longitude, weather.getTemperature(), weather.getWeatherDescription()))
                .onErrorResume(WebClientResponseException.class, e -> {
                    log.error("Open-Meteo API error: {} - {}", e.getStatusCode(), e.getMessage());
                    return Mono.just(createDefaultWeather(latitude, longitude));
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("Error fetching weather data: {}", e.getMessage());
                    return Mono.just(createDefaultWeather(latitude, longitude));
                });
    }

    private WeatherData parseWeatherResponse(JsonNode response, double latitude, double longitude) {
        JsonNode current = response.path("current");

        Integer weatherCode = getIntValue(current, "weather_code");
        String weatherDescription = WEATHER_CODES.getOrDefault(weatherCode, "Unknown");

        return WeatherData.builder()
                .latitude(latitude)
                .longitude(longitude)
                .temperature(getDoubleValue(current, "temperature_2m"))
                .humidity(getIntValue(current, "relative_humidity_2m"))
                .windSpeed(getDoubleValue(current, "wind_speed_10m"))
                .windDirection(getIntValue(current, "wind_direction_10m"))
                .precipitation(getDoubleValue(current, "precipitation"))
                .weatherCode(weatherCode)
                .cloudCover(getIntValue(current, "cloud_cover"))
                .pressure(getDoubleValue(current, "surface_pressure"))
                .weatherDescription(weatherDescription)
                .timestamp(Instant.now())
                .build();
    }

    private WeatherData createDefaultWeather(double latitude, double longitude) {
        return WeatherData.builder()
                .latitude(latitude)
                .longitude(longitude)
                .temperature(15.0)
                .humidity(50)
                .windSpeed(10.0)
                .windDirection(180)
                .precipitation(0.0)
                .weatherCode(0)
                .cloudCover(25)
                .pressure(1013.25)
                .weatherDescription("Data unavailable - using defaults")
                .timestamp(Instant.now())
                .build();
    }

    private Double getDoubleValue(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asDouble();
    }

    private Integer getIntValue(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asInt();
    }
}
