package com.logistream.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PredictionResult {

    @JsonProperty("request_id")
    private String requestId;

    @JsonProperty("prediction_valid")
    private Boolean predictionValid;

    @JsonProperty("confidence_score")
    private Double confidenceScore;

    @JsonProperty("delay_prediction")
    private DelayPrediction delayPrediction;

    @JsonProperty("recommendations")
    private List<String> recommendations;

    @JsonProperty("gemini_analysis")
    private String geminiAnalysis;

    @JsonProperty("processing_time_ms")
    private Long processingTimeMs;

    @JsonProperty("timestamp")
    private String timestamp;

    @JsonProperty("error_message")
    private String errorMessage;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DelayPrediction {

        @JsonProperty("predicted_delay_minutes")
        private Integer predictedDelayMinutes;

        @JsonProperty("delay_probability")
        private Double delayProbability;

        @JsonProperty("severity")
        private String severity;

        @JsonProperty("affected_vehicles")
        private List<String> affectedVehicles;

        @JsonProperty("primary_cause")
        private String primaryCause;
    }
}
