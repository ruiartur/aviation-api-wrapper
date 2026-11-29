package com.sporty.aviation.service;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.AirportNotFoundException;
import com.sporty.aviation.domain.AirportProvider;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.UpstreamServiceException;
import com.sporty.aviation.domain.UpstreamServiceException.Reason;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Wraps {@link AirportProvider} calls with Resilience4j Retry (outer) and CircuitBreaker (inner).
 * <p>
 * The only fallback is for an open circuit: it fails fast with {@link Reason#CIRCUIT_OPEN}, which the
 * retry predicate ({@link TransientUpstreamFailure}) never retries. Every other exception propagates
 * unchanged, because Resilience4j rethrows when no fallback matches the exception type.
 */
@Component
public class ResilientAirportGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientAirportGateway.class);

    static final String UPSTREAM = "aviationWeather";

    private final AirportProvider airportProvider;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public ResilientAirportGateway(AirportProvider airportProvider, CircuitBreakerRegistry circuitBreakerRegistry) {
        this.airportProvider = airportProvider;
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    @Retry(name = UPSTREAM)
    @CircuitBreaker(name = UPSTREAM, fallbackMethod = "fallbackLookup")
    public Airport fetchByIcao(IcaoCode icaoCode) {
        return airportProvider.findByIcao(icaoCode)
                .orElseThrow(() -> new AirportNotFoundException(icaoCode));
    }

    @SuppressWarnings("unused")
    private Airport fallbackLookup(IcaoCode icaoCode, CallNotPermittedException ex) {
        log.warn("Circuit breaker OPEN for aviationWeather; fast-failing ICAO={}", icaoCode);
        throw new UpstreamServiceException(
                Reason.CIRCUIT_OPEN,
                "Upstream aviation provider circuit breaker is open; please retry later",
                ex,
                openStateWaitDuration());
    }

    private Duration openStateWaitDuration() {
        long millis = circuitBreakerRegistry.circuitBreaker(UPSTREAM)
                .getCircuitBreakerConfig()
                .getWaitIntervalFunctionInOpenState()
                .apply(1);
        return Duration.ofMillis(millis);
    }
}
