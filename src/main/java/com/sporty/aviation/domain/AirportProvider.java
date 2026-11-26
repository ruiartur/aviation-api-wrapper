package com.sporty.aviation.domain;

import java.util.Optional;

/**
 * Port for fetching airport details from an external aviation data source.
 */
public interface AirportProvider {

    Optional<Airport> findByIcao(IcaoCode icaoCode);
}
