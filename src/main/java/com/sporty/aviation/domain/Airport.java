package com.sporty.aviation.domain;

import java.util.List;

/**
 * Clean domain representation of an airport, decoupled from any external provider schema.
 */
public record Airport(
        IcaoCode icaoCode,
        String iataCode,
        String name,
        String state,
        String country,
        double latitude,
        double longitude,
        Integer elevationMeters,
        List<Runway> runways
) {
    public Airport {
        runways = runways == null ? List.of() : List.copyOf(runways);
    }
}
