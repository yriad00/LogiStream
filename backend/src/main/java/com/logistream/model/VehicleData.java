package com.logistream.model;

import com.fasterxml.jackson.annotation.JsonProperty;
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
public class VehicleData {

    @JsonProperty("icao24")
    private String icao24;

    @JsonProperty("callsign")
    private String callsign;

    @JsonProperty("origin_country")
    private String originCountry;

    @JsonProperty("time_position")
    private Long timePosition;

    @JsonProperty("last_contact")
    private Long lastContact;

    @NotNull
    @JsonProperty("longitude")
    private Double longitude;

    @NotNull
    @JsonProperty("latitude")
    private Double latitude;

    @JsonProperty("baro_altitude")
    private Double baroAltitude;

    @JsonProperty("on_ground")
    private Boolean onGround;

    @JsonProperty("velocity")
    private Double velocity;

    @JsonProperty("true_track")
    private Double trueTrack;

    @JsonProperty("vertical_rate")
    private Double verticalRate;

    @JsonProperty("geo_altitude")
    private Double geoAltitude;

    @JsonProperty("squawk")
    private String squawk;

    @JsonProperty("spi")
    private Boolean spi;

    @JsonProperty("position_source")
    private Integer positionSource;

    @JsonProperty("timestamp")
    private Instant timestamp;
}
