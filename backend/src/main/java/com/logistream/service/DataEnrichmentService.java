package com.logistream.service;

import com.logistream.model.EnrichedData;
import com.logistream.model.VehicleData;
import com.logistream.model.WeatherData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataEnrichmentService {

    private final OpenSkyService openSkyService;
    private final OpenMeteoService openMeteoService;

    /**
     * Fetch and merge vehicle and weather data into an enriched payload
     */
    public Mono<EnrichedData> fetchAndEnrichData() {
        return fetchAndEnrichData(35.0, 60.0, -10.0, 30.0, "Europe");
    }

    /**
     * Fetch and merge data for a specific region
     */
    public Mono<EnrichedData> fetchAndEnrichData(
            double latMin, double latMax, double lonMin, double lonMax, String region) {

        String requestId = UUID.randomUUID().toString();
        log.info("Starting data enrichment for request: {}, region: {}", requestId, region);

        // Calculate center point for weather
        double centerLat = (latMin + latMax) / 2;
        double centerLon = (lonMin + lonMax) / 2;

        // Fetch vehicle and weather data in parallel
        Mono<List<VehicleData>> vehiclesMono = openSkyService.getVehicleStates(latMin, latMax, lonMin, lonMax);
        Mono<WeatherData> weatherMono = openMeteoService.getWeather(centerLat, centerLon);

        return Mono.zip(vehiclesMono, weatherMono)
                .map(tuple -> {
                    List<VehicleData> vehicles = tuple.getT1();
                    WeatherData weather = tuple.getT2();

                    double qualityScore = calculateDataQualityScore(vehicles, weather);

                    EnrichedData enrichedData = EnrichedData.builder()
                            .requestId(requestId)
                            .vehicles(vehicles)
                            .weather(weather)
                            .enrichmentTimestamp(Instant.now())
                            .dataQualityScore(qualityScore)
                            .region(region)
                            .build();

                    log.info("Data enrichment completed for request: {}, vehicles: {}, quality: {:.2f}",
                            requestId, vehicles.size(), qualityScore);

                    return enrichedData;
                })
                .doOnError(e -> log.error("Error during data enrichment: {}", e.getMessage()));
    }

    /**
     * Calculate a quality score based on data completeness
     */
    private double calculateDataQualityScore(List<VehicleData> vehicles, WeatherData weather) {
        double score = 1.0;

        // Reduce score if no vehicles
        if (vehicles == null || vehicles.isEmpty()) {
            score -= 0.3;
        } else {
            // Check vehicle data completeness
            long completeVehicles = vehicles.stream()
                    .filter(v -> v.getVelocity() != null && v.getBaroAltitude() != null)
                    .count();
            double vehicleCompleteness = (double) completeVehicles / vehicles.size();
            score -= (1 - vehicleCompleteness) * 0.2;
        }

        // Check weather data completeness
        if (weather == null) {
            score -= 0.3;
        } else {
            int weatherFields = 0;
            if (weather.getTemperature() != null)
                weatherFields++;
            if (weather.getWindSpeed() != null)
                weatherFields++;
            if (weather.getPrecipitation() != null)
                weatherFields++;
            if (weather.getVisibility() != null)
                weatherFields++;
            if (weather.getCloudCover() != null)
                weatherFields++;

            double weatherCompleteness = weatherFields / 5.0;
            score -= (1 - weatherCompleteness) * 0.2;
        }

        return Math.max(0.0, Math.min(1.0, score));
    }
}
