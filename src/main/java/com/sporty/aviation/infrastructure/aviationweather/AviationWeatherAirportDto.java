package com.sporty.aviation.infrastructure.aviationweather;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AviationWeatherAirportDto(
        String icaoId,
        String iataId,
        String name,
        String state,
        String country,
        double lat,
        double lon,
        Integer elev,
        List<RunwayDto> runways
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RunwayDto(
            String id,
            String dimension,
            String surface,
            Integer alignment
    ) {
    }
}
