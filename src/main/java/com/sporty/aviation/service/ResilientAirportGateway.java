package com.sporty.aviation.service;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.AirportNotFoundException;
import com.sporty.aviation.domain.AirportProvider;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.UpstreamServiceException;
import com.sporty.aviation.domain.UpstreamServiceException.Reason;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Wraps {@link AirportProvider} calls with Resilience4j Retry and CircuitBreaker.
 */
@Component
public class ResilientAirportGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientAirportGateway.class);

    private final AirportProvider airportProvider;

    public ResilientAirportGateway(AirportProvider airportProvider) {
        this.airportProvider = airportProvider;
    }

    @Retry(name = "aviationWeather")
    @CircuitBreaker(name = "aviationWeather", fallbackMethod = "fallbackLookup")
    public Airport fetchByIcao(IcaoCode icaoCode) {
        return airportProvider.findByIcao(icaoCode)
                .orElseThrow(() -> new AirportNotFoundException(icaoCode));
    }

    @SuppressWarnings("unused")
    private Airport fallbackLookup(IcaoCode icaoCode, CallNotPermittedException ex) {
        log.warn("Circuit breaker OPEN for aviationWeather; fast-failing ICAO={}", icaoCode);
        throw new UpstreamServiceException(
                Reason.UNAVAILABLE,
                "Upstream aviation provider circuit breaker is open; please retry later",
                ex);
    }

    @SuppressWarnings("unused")
    private Airport fallbackLookup(IcaoCode icaoCode, AirportNotFoundException ex) {
        throw ex;
    }

    @SuppressWarnings("unused")
    private Airport fallbackLookup(IcaoCode icaoCode, UpstreamServiceException ex) {
        throw ex;
    }
}
