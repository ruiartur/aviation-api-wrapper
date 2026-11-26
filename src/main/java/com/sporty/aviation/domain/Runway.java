package com.sporty.aviation.domain;

/**
 * Runway metadata belonging to an airport.
 */
public record Runway(
        String id,
        String dimension,
        String surface,
        Integer alignment
) {
}
