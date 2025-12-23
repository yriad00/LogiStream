package com.logistream.controller;

import com.logistream.model.PredictionResult;
import com.logistream.service.PipelineScheduler;
import com.logistream.service.QuotaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@RestController
@RequestMapping("/api/logistream")
@RequiredArgsConstructor
public class LogiStreamController {

    private final PipelineScheduler pipelineScheduler;
    private final QuotaService quotaService;

    // SSE sink for broadcasting vehicle updates
    private final Sinks.Many<Map<String, Object>> vehicleSink = Sinks.many().multicast().onBackpressureBuffer();

    private final AtomicLong eventCounter = new AtomicLong(0);

    /**
     * SSE Stream endpoint for real-time vehicle data
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<Map<String, Object>>> streamVehicles() {
        log.info("New SSE client connected to /stream");

        // Combine manual events with periodic simulated data
        Flux<Map<String, Object>> periodicData = Flux.interval(Duration.ofSeconds(3))
                .map(tick -> generateSimulatedVehicle());

        Flux<Map<String, Object>> manualEvents = vehicleSink.asFlux();

        return Flux.merge(periodicData, manualEvents)
                .map(data -> ServerSentEvent.<Map<String, Object>>builder()
                        .id(String.valueOf(eventCounter.incrementAndGet()))
                        .event("vehicle-update")
                        .data(data)
                        .build())
                .doOnCancel(() -> log.info("SSE client disconnected"));
    }

    /**
     * Generate simulated vehicle data for demo purposes
     */
    private Map<String, Object> generateSimulatedVehicle() {
        Map<String, Object> vehicle = new HashMap<>();
        String[] callsigns = { "DLH1234", "AFR5678", "BAW9012", "UAE345", "SWR789" };
        String[] descriptions = { "Clear", "Partly cloudy", "Overcast", "Light rain", "Fog" };

        int index = (int) (eventCounter.get() % callsigns.length);
        boolean hasDelay = Math.random() < 0.2; // 20% chance of delay

        vehicle.put("vehicle_id", "V-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        vehicle.put("callsign", callsigns[index]);
        vehicle.put("latitude", 45.0 + Math.random() * 10);
        vehicle.put("longitude", 0.0 + Math.random() * 15);
        vehicle.put("velocity", 200 + Math.random() * 300);
        vehicle.put("altitude", 5000 + Math.random() * 10000);
        vehicle.put("delay", hasDelay ? (int) (Math.random() * 30) : 0);
        vehicle.put("delay_probability", hasDelay ? Math.random() * 0.5 + 0.3 : 0.05);
        vehicle.put("severity", hasDelay ? "MEDIUM" : "NONE");
        vehicle.put("weather_code", (int) (Math.random() * 10));
        vehicle.put("weather_description", descriptions[index]);
        vehicle.put("timestamp", Instant.now().toString());
        vehicle.put("on_ground", false);

        return vehicle;
    }

    /**
     * Push a critical alert to all connected SSE clients
     */
    @PostMapping("/push-alert")
    public Mono<ResponseEntity<Map<String, String>>> pushAlert(@RequestBody Map<String, Object> alertData) {
        log.info("Pushing alert to SSE clients: {}", alertData.get("vehicle_id"));

        alertData.put("timestamp", Instant.now().toString());
        vehicleSink.tryEmitNext(alertData);

        Map<String, String> response = new HashMap<>();
        response.put("status", "Alert pushed successfully");
        return Mono.just(ResponseEntity.ok(response));
    }

    /**
     * Manually trigger the data pipeline
     */
    @PostMapping("/trigger")
    public Mono<ResponseEntity<PredictionResult>> triggerPipeline() {
        log.info("Manual pipeline trigger requested");

        return pipelineScheduler.executePipeline()
                .map(ResponseEntity::ok)
                .onErrorResume(e -> {
                    log.error("Pipeline trigger failed: {}", e.getMessage());
                    return Mono.just(ResponseEntity.internalServerError()
                            .body(PredictionResult.builder()
                                    .errorMessage("Pipeline failed: " + e.getMessage())
                                    .build()));
                });
    }

    /**
     * Trigger pipeline for a specific region
     */
    @PostMapping("/trigger/region")
    public Mono<ResponseEntity<PredictionResult>> triggerPipelineForRegion(
            @RequestParam double latMin,
            @RequestParam double latMax,
            @RequestParam double lonMin,
            @RequestParam double lonMax,
            @RequestParam(defaultValue = "Custom") String region) {

        log.info("Pipeline trigger for region: {} ({},{}) to ({},{})",
                region, latMin, lonMin, latMax, lonMax);

        return pipelineScheduler.executePipeline(latMin, latMax, lonMin, lonMax, region)
                .map(ResponseEntity::ok)
                .onErrorResume(e -> {
                    log.error("Region pipeline trigger failed: {}", e.getMessage());
                    return Mono.just(ResponseEntity.internalServerError()
                            .body(PredictionResult.builder()
                                    .errorMessage("Pipeline failed: " + e.getMessage())
                                    .build()));
                });
    }

    /**
     * Get current API quota status
     */
    @GetMapping("/quota")
    public Mono<ResponseEntity<Map<String, Object>>> getQuotaStatus() {
        Mono<Integer> openSkyUsage = quotaService.getCurrentUsage("opensky");
        Mono<Integer> openSkyRemaining = quotaService.getRemainingQuota("opensky");
        Mono<Integer> openMeteoUsage = quotaService.getCurrentUsage("openmeteo");
        Mono<Integer> openMeteoRemaining = quotaService.getRemainingQuota("openmeteo");

        return Mono.zip(openSkyUsage, openSkyRemaining, openMeteoUsage, openMeteoRemaining)
                .map(tuple -> {
                    Map<String, Object> status = new HashMap<>();

                    Map<String, Object> openSky = new HashMap<>();
                    openSky.put("used", tuple.getT1());
                    openSky.put("remaining", tuple.getT2());
                    openSky.put("limit", 4000);
                    status.put("opensky", openSky);

                    Map<String, Object> openMeteo = new HashMap<>();
                    openMeteo.put("used", tuple.getT3());
                    openMeteo.put("remaining", tuple.getT4());
                    openMeteo.put("limit", 10000);
                    status.put("openmeteo", openMeteo);

                    return ResponseEntity.ok(status);
                });
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public Mono<ResponseEntity<Map<String, String>>> health() {
        Map<String, String> health = new HashMap<>();
        health.put("status", "UP");
        health.put("service", "LogiStream Backend");
        return Mono.just(ResponseEntity.ok(health));
    }
}
