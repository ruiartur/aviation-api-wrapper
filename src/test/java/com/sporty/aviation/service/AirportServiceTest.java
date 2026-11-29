package com.sporty.aviation.service;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.AirportNotFoundException;
import com.sporty.aviation.domain.AirportProvider;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.UpstreamServiceException;
import com.sporty.aviation.domain.UpstreamServiceException.Reason;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "resilience4j.retry.instances.aviationWeather.max-attempts=3",
        "resilience4j.retry.instances.aviationWeather.wait-duration=10ms",
        "resilience4j.circuitbreaker.instances.aviationWeather.sliding-window-size=4",
        "resilience4j.circuitbreaker.instances.aviationWeather.minimum-number-of-calls=4",
        "resilience4j.circuitbreaker.instances.aviationWeather.failure-rate-threshold=50"
})
class AirportServiceTest {

    @Autowired
    private AirportService airportService;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @Autowired
    private RetryRegistry retryRegistry;

    @MockitoBean
    private AirportProvider airportProvider;

    @BeforeEach
    void setUp() {
        var cache = cacheManager.getCache("airports");
        if (cache != null) {
            cache.clear();
        }
        circuitBreakerRegistry.circuitBreaker("aviationWeather").reset();
    }

    @Test
    void shouldCacheSuccessfulAirportLookup() {
        IcaoCode kjfk = IcaoCode.of("KJFK");
        Airport expected = sampleAirport(kjfk);
        when(airportProvider.findByIcao(kjfk)).thenReturn(Optional.of(expected));

        Airport first = airportService.getByIcao(kjfk);
        Airport second = airportService.getByIcao(kjfk);

        assertThat(first).isEqualTo(expected);
        assertThat(second).isEqualTo(expected);
        verify(airportProvider, times(1)).findByIcao(kjfk);
    }

    @Test
    void shouldNotRetryWhenAirportNotFound() {
        IcaoCode zzzz = IcaoCode.of("ZZZZ");
        when(airportProvider.findByIcao(zzzz)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> airportService.getByIcao(zzzz))
                .isInstanceOf(AirportNotFoundException.class);

        verify(airportProvider, times(1)).findByIcao(zzzz);
    }

    @Test
    void shouldRetryTransientUpstreamFailuresAndSucceed() {
        IcaoCode sbgr = IcaoCode.of("SBGR");
        Airport expected = sampleAirport(sbgr);
        when(airportProvider.findByIcao(sbgr))
                .thenThrow(new UpstreamServiceException(Reason.UNAVAILABLE, "503", null))
                .thenThrow(new UpstreamServiceException(Reason.TIMEOUT, "timeout", null))
                .thenReturn(Optional.of(expected));

        Airport result = airportService.getByIcao(sbgr);

        assertThat(result).isEqualTo(expected);
        verify(airportProvider, times(3)).findByIcao(sbgr);
    }

    @Test
    void shouldOpenCircuitBreakerAfterRepeatedFailures() {
        IcaoCode egll = IcaoCode.of("EGLL");
        when(airportProvider.findByIcao(egll))
                .thenThrow(new UpstreamServiceException(Reason.UNAVAILABLE, "down", null));

        // Sliding window = 4 -> trips after 4 failed attempts (during the 2nd call's retries)
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> airportService.getByIcao(egll))
                    .isInstanceOf(UpstreamServiceException.class);
        }

        // Next call must fail fast via circuit breaker fallback without invoking provider
        assertThatThrownBy(() -> airportService.getByIcao(egll))
                .isInstanceOf(UpstreamServiceException.class)
                .hasMessageContaining("circuit breaker");

        assertThat(circuitBreakerRegistry.circuitBreaker("aviationWeather").getState())
                .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN);
        verify(airportProvider, times(4)).findByIcao(egll);
    }

    @ParameterizedTest
    @EnumSource(value = Reason.class, names = {"RATE_LIMITED", "INVALID_RESPONSE"})
    void shouldNotRetryNonTransientUpstreamFailures(Reason reason) {
        IcaoCode lfpg = IcaoCode.of("LFPG");
        when(airportProvider.findByIcao(lfpg))
                .thenThrow(new UpstreamServiceException(reason, "non-transient", null));

        assertThatThrownBy(() -> airportService.getByIcao(lfpg))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(reason);

        verify(airportProvider, times(1)).findByIcao(lfpg);
    }

    @Test
    void shouldFailFastWithoutRetryingWhenCircuitIsOpen() {
        IcaoCode kord = IcaoCode.of("KORD");
        circuitBreakerRegistry.circuitBreaker("aviationWeather").transitionToOpenState();
        var retryMetrics = retryRegistry.retry("aviationWeather").getMetrics();
        long retriedBefore = retryMetrics.getNumberOfFailedCallsWithRetryAttempt();
        long notRetriedBefore = retryMetrics.getNumberOfFailedCallsWithoutRetryAttempt();

        assertThatThrownBy(() -> airportService.getByIcao(kord))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(Reason.CIRCUIT_OPEN);

        assertThat(retryMetrics.getNumberOfFailedCallsWithRetryAttempt()).isEqualTo(retriedBefore);
        assertThat(retryMetrics.getNumberOfFailedCallsWithoutRetryAttempt()).isEqualTo(notRetriedBefore + 1);
        verify(airportProvider, times(0)).findByIcao(kord);
    }

    private Airport sampleAirport(IcaoCode icao) {
        return new Airport(icao, "TST", "TEST AIRPORT", "SP", "BR", 0.0, 0.0, 100, List.of());
    }
}
