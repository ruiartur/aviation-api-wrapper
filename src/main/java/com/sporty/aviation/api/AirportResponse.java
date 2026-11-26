package com.sporty.aviation.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.Runway;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AirportResponse(
        String icao,
        String iata,
        String name,
        LocationResponse location,
        List<RunwayResponse> runways
) {
    public static AirportResponse from(Airport airport) {
        return new AirportResponse(
                airport.icaoCode().value(),
                airport.iataCode(),
                airport.name(),
                new LocationResponse(
                        airport.state(),
                        airport.country(),
                        airport.latitude(),
                        airport.longitude(),
                        airport.elevationMeters()
                ),
                airport.runways().stream().map(RunwayResponse::from).toList()
        );
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LocationResponse(
            String state,
            String country,
            double latitude,
            double longitude,
            Integer elevationMeters
    ) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RunwayResponse(
            String id,
            String dimension,
            String surface,
            Integer alignment
    ) {
        static RunwayResponse from(Runway runway) {
            return new RunwayResponse(
                    runway.id(),
                    runway.dimension(),
                    runway.surface(),
                    runway.alignment()
            );
        }
    }
}
