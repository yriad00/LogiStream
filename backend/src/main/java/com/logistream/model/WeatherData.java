package com.logistream.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherData {

    @NotNull
    @JsonProperty("latitude")
    private Double latitude;

    @NotNull
    @JsonProperty("longitude")
    private Double longitude;

    @JsonProperty("temperature")
    private Double temperature;

    @JsonProperty("humidity")
    private Integer humidity;

    @JsonProperty("wind_speed")
    private Double windSpeed;

    @JsonProperty("wind_direction")
    private Integer windDirection;

    @JsonProperty("precipitation")
    private Double precipitation;

    @JsonProperty("weather_code")
    private Integer weatherCode;

    @JsonProperty("visibility")
    private Double visibility;

    @JsonProperty("cloud_cover")
    private Integer cloudCover;

    @JsonProperty("pressure")
    private Double pressure;

    @JsonProperty("timestamp")
    private Instant timestamp;

    @JsonProperty("weather_description")
    private String weatherDescription;
}
