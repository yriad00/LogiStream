package com.logistream.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.logistream.model.VehicleData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class OpenSkyService {

    private final WebClient webClient;
    private final QuotaService quotaService;
    private final ObjectMapper objectMapper;

    private static final String API_NAME = "opensky";

    public OpenSkyService(
            @Qualifier("openSkyWebClient") WebClient webClient,
            QuotaService quotaService,
            ObjectMapper objectMapper) {
        this.webClient = webClient;
        this.quotaService = quotaService;
        this.objectMapper = objectMapper;
    }

    /**
     * Fetch all aircraft states within a bounding box
     * Default: Europe region
     */
    public Mono<List<VehicleData>> getVehicleStates() {
        return getVehicleStates(35.0, 60.0, -10.0, 30.0); // Europe bounding box
    }

    /**
     * Fetch aircraft states within a specific bounding box
     */
    public Mono<List<VehicleData>> getVehicleStates(
            double latMin, double latMax, double lonMin, double lonMax) {

        return quotaService.canMakeRequest(API_NAME)
                .flatMap(allowed -> {
                    if (!allowed) {
                        log.warn("OpenSky API quota exceeded, returning empty list");
                        return Mono.just(new ArrayList<VehicleData>());
                    }

                    return quotaService.incrementQuota(API_NAME)
                            .then(fetchStates(latMin, latMax, lonMin, lonMax));
                });
    }

    private Mono<List<VehicleData>> fetchStates(
            double latMin, double latMax, double lonMin, double lonMax) {

        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/states/all")
                        .queryParam("lamin", latMin)
                        .queryParam("lamax", latMax)
                        .queryParam("lomin", lonMin)
                        .queryParam("lomax", lonMax)
                        .build())
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(this::parseStateResponse)
                .doOnNext(vehicles -> log.info("Fetched {} vehicles from OpenSky", vehicles.size()))
                .onErrorResume(WebClientResponseException.class, e -> {
                    log.error("OpenSky API error: {} - {}", e.getStatusCode(), e.getMessage());
                    return Mono.just(new ArrayList<>());
                })
                .onErrorResume(Exception.class, e -> {
                    log.error("Error fetching OpenSky data: {}", e.getMessage());
                    return Mono.just(new ArrayList<>());
                });
    }

    private List<VehicleData> parseStateResponse(JsonNode response) {
        List<VehicleData> vehicles = new ArrayList<>();

        if (response == null || !response.has("states")) {
            return vehicles;
        }

        JsonNode states = response.get("states");
        Instant timestamp = Instant.now();

        for (JsonNode state : states) {
            try {
                if (state.isArray() && state.size() >= 17) {
                    VehicleData vehicle = VehicleData.builder()
                            .icao24(getTextValue(state, 0))
                            .callsign(getTextValue(state, 1))
                            .originCountry(getTextValue(state, 2))
                            .timePosition(getLongValue(state, 3))
                            .lastContact(getLongValue(state, 4))
                            .longitude(getDoubleValue(state, 5))
                            .latitude(getDoubleValue(state, 6))
                            .baroAltitude(getDoubleValue(state, 7))
                            .onGround(getBooleanValue(state, 8))
                            .velocity(getDoubleValue(state, 9))
                            .trueTrack(getDoubleValue(state, 10))
                            .verticalRate(getDoubleValue(state, 11))
                            .geoAltitude(getDoubleValue(state, 13))
                            .squawk(getTextValue(state, 14))
                            .spi(getBooleanValue(state, 15))
                            .positionSource(getIntValue(state, 16))
                            .timestamp(timestamp)
                            .build();

                    // Only add vehicles with valid coordinates
                    if (vehicle.getLatitude() != null && vehicle.getLongitude() != null) {
                        vehicles.add(vehicle);
                    }
                }
            } catch (Exception e) {
                log.debug("Error parsing vehicle state: {}", e.getMessage());
            }
        }

        // Limit to first 50 vehicles to avoid overwhelming the AI service
        if (vehicles.size() > 50) {
            vehicles = vehicles.subList(0, 50);
        }

        return vehicles;
    }

    private String getTextValue(JsonNode array, int index) {
        JsonNode node = array.get(index);
        return node != null && !node.isNull() ? node.asText().trim() : null;
    }

    private Double getDoubleValue(JsonNode array, int index) {
        JsonNode node = array.get(index);
        return node != null && !node.isNull() && node.isNumber() ? node.asDouble() : null;
    }

    private Long getLongValue(JsonNode array, int index) {
        JsonNode node = array.get(index);
        return node != null && !node.isNull() && node.isNumber() ? node.asLong() : null;
    }

    private Integer getIntValue(JsonNode array, int index) {
        JsonNode node = array.get(index);
        return node != null && !node.isNull() && node.isNumber() ? node.asInt() : null;
    }

    private Boolean getBooleanValue(JsonNode array, int index) {
        JsonNode node = array.get(index);
        return node != null && !node.isNull() ? node.asBoolean() : null;
    }
}
