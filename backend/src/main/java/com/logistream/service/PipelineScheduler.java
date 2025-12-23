package com.logistream.service;

import com.logistream.model.EnrichedData;
import com.logistream.model.PredictionResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class PipelineScheduler {

    private final DataEnrichmentService dataEnrichmentService;
    private final AIPredictionService aiPredictionService;

    /**
     * Scheduled task to run the data pipeline at fixed intervals
     */
    @Scheduled(fixedRateString = "${scheduling.pipeline-interval:60000}")
    public void runPipeline() {
        log.info("=== Starting scheduled data pipeline ===");

        executePipeline()
                .doOnSuccess(result -> log.info("=== Pipeline completed successfully ==="))
                .doOnError(e -> log.error("=== Pipeline failed: {} ===", e.getMessage()))
                .subscribe();
    }

    /**
     * Execute the full data pipeline: fetch, enrich, and predict
     */
    public Mono<PredictionResult> executePipeline() {
        return dataEnrichmentService.fetchAndEnrichData()
                .flatMap(enrichedData -> {
                    log.info("Data enriched, sending to AI service...");

                    CompletableFuture<PredictionResult> future = aiPredictionService.predict(enrichedData);
                    return Mono.fromFuture(future);
                })
                .doOnNext(result -> {
                    if (Boolean.TRUE.equals(result.getPredictionValid())) {
                        log.info("Valid prediction received with confidence: {}",
                                result.getConfidenceScore());
                        logPredictionSummary(result);
                    } else {
                        log.warn("Invalid prediction or low confidence: {}",
                                result.getConfidenceScore());
                    }
                })
                .doOnError(e -> log.error("Pipeline error: {}", e.getMessage()));
    }

    /**
     * Execute pipeline for a specific region
     */
    public Mono<PredictionResult> executePipeline(
            double latMin, double latMax, double lonMin, double lonMax, String region) {

        return dataEnrichmentService.fetchAndEnrichData(latMin, latMax, lonMin, lonMax, region)
                .flatMap(enrichedData -> {
                    log.info("Data enriched for region: {}, sending to AI service...", region);

                    CompletableFuture<PredictionResult> future = aiPredictionService.predict(enrichedData);
                    return Mono.fromFuture(future);
                })
                .doOnNext(result -> logPredictionSummary(result))
                .doOnError(e -> log.error("Pipeline error for region {}: {}", region, e.getMessage()));
    }

    private void logPredictionSummary(PredictionResult result) {
        log.info("┌─────────────────────────────────────────────────┐");
        log.info("│           PREDICTION SUMMARY                    │");
        log.info("├─────────────────────────────────────────────────┤");
        log.info("│ Request ID: {}                                  │", result.getRequestId());
        log.info("│ Valid: {} | Confidence: {:.2%}                  │",
                result.getPredictionValid(), result.getConfidenceScore());

        if (result.getDelayPrediction() != null) {
            log.info("│ Delay: {} min | Severity: {}                   │",
                    result.getDelayPrediction().getPredictedDelayMinutes(),
                    result.getDelayPrediction().getSeverity());
        }

        if (result.getRecommendations() != null && !result.getRecommendations().isEmpty()) {
            log.info("│ Recommendations: {}                             │",
                    result.getRecommendations().size());
        }

        log.info("│ Processing Time: {} ms                          │", result.getProcessingTimeMs());
        log.info("└─────────────────────────────────────────────────┘");
    }
}
