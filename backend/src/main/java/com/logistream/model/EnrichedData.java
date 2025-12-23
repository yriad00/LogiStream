package com.logistream.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnrichedData {

    @JsonProperty("request_id")
    private String requestId;

    @NotNull
    @Valid
    @JsonProperty("vehicles")
    private List<VehicleData> vehicles;

    @NotNull
    @Valid
    @JsonProperty("weather")
    private WeatherData weather;

    @JsonProperty("enrichment_timestamp")
    private Instant enrichmentTimestamp;

    @JsonProperty("data_quality_score")
    private Double dataQualityScore;

    @JsonProperty("region")
    private String region;
}
