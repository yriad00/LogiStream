package com.logistream.service;

import com.logistream.model.EnrichedData;
import com.logistream.model.PredictionResult;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class AIPredictionService {

    private final WebClient webClient;

    @Value("${ai-service.predict-endpoint}")
    private String predictEndpoint;

    private static final String CIRCUIT_BREAKER_NAME = "aiService";

    public AIPredictionService(@Qualifier("aiServiceWebClient") WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * Send enriched data to AI service for prediction with Circuit Breaker
     * protection
     */
    @CircuitBreaker(name = CIRCUIT_BREAKER_NAME, fallbackMethod = "fallbackPredict")
    @TimeLimiter(name = CIRCUIT_BREAKER_NAME)
    public CompletableFuture<PredictionResult> predict(EnrichedData enrichedData) {
        log.info("Sending data to AI service for prediction, request: {}", enrichedData.getRequestId());

        return webClient.post()
                .uri(predictEndpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(enrichedData)
                .retrieve()
                .bodyToMono(PredictionResult.class)
                .doOnNext(result -> {
                    log.info("Received prediction for request: {}, valid: {}, confidence: {}",
                            result.getRequestId(),
                            result.getPredictionValid(),
                            result.getConfidenceScore());

                    if (Boolean.TRUE.equals(result.getPredictionValid())) {
                        logPredictionDetails(result);
                    }
                })
                .onErrorResume(WebClientResponseException.class, e -> {
                    log.error("AI Service error: {} - {}", e.getStatusCode(), e.getMessage());
                    return Mono.error(e);
                })
                .toFuture();
    }

    /**
     * Fallback method when Circuit Breaker is open or AI service is unavailable
     */
    public CompletableFuture<PredictionResult> fallbackPredict(EnrichedData enrichedData, Throwable t) {
        log.warn("AI Service unavailable, using fallback. Reason: {}", t.getMessage());

        PredictionResult fallbackResult = PredictionResult.builder()
                .requestId(enrichedData.getRequestId())
                .predictionValid(false)
                .confidenceScore(0.0)
                .delayPrediction(PredictionResult.DelayPrediction.builder()
                        .predictedDelayMinutes(0)
                        .delayProbability(0.0)
                        .severity("UNKNOWN")
                        .affectedVehicles(Collections.emptyList())
                        .primaryCause("AI service unavailable")
                        .build())
                .recommendations(
                        Collections.singletonList("AI service is currently unavailable. Please try again later."))
                .geminiAnalysis("Fallback response - AI service not reachable")
                .processingTimeMs(0L)
                .timestamp(Instant.now().toString())
                .errorMessage("Circuit breaker activated: " + t.getMessage())
                .build();

        return CompletableFuture.completedFuture(fallbackResult);
    }

    private void logPredictionDetails(PredictionResult result) {
        if (result.getDelayPrediction() != null) {
            log.info("Delay Prediction - Minutes: {}, Probability: {:.2f}, Severity: {}",
                    result.getDelayPrediction().getPredictedDelayMinutes(),
                    result.getDelayPrediction().getDelayProbability(),
                    result.getDelayPrediction().getSeverity());
        }

        if (result.getRecommendations() != null && !result.getRecommendations().isEmpty()) {
            log.info("Recommendations: {}", result.getRecommendations());
        }
    }
}
