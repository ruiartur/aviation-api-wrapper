package com.sporty.aviation.infrastructure.aviationweather;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.AirportProvider;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.UpstreamServiceException;
import com.sporty.aviation.domain.UpstreamServiceException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.util.Optional;

/**
 * AviationWeather.gov implementation of {@link AirportProvider}.
 */
@Component
public class AviationWeatherClient implements AirportProvider {

    private static final Logger log = LoggerFactory.getLogger(AviationWeatherClient.class);

    private final RestClient restClient;
    private final AviationWeatherMapper mapper;

    public AviationWeatherClient(RestClient aviationWeatherRestClient, AviationWeatherMapper mapper) {
        this.restClient = aviationWeatherRestClient;
        this.mapper = mapper;
    }

    @Override
    public Optional<Airport> findByIcao(IcaoCode icaoCode) {
        try {
            ResponseEntity<AviationWeatherAirportDto[]> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/data/airport")
                            .queryParam("ids", icaoCode.value())
                            .queryParam("format", "json")
                            .build())
                    .retrieve()
                    .toEntity(AviationWeatherAirportDto[].class);

            if (response.getStatusCode() == HttpStatus.NO_CONTENT || response.getBody() == null
                    || response.getBody().length == 0) {
                return Optional.empty();
            }

            return Optional.of(mapper.toDomain(icaoCode, response.getBody()[0]));
        } catch (HttpStatusCodeException ex) {
            throw translateHttpException(icaoCode, ex);
        } catch (ResourceAccessException ex) {
            throw translateNetworkException(icaoCode, ex);
        }
    }

    private UpstreamServiceException translateHttpException(IcaoCode icaoCode, HttpStatusCodeException ex) {
        int status = ex.getStatusCode().value();
        if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
            log.warn("Upstream rate-limited request for ICAO={}", icaoCode);
            return new UpstreamServiceException(Reason.RATE_LIMITED,
                    "AviationWeather API rate limit exceeded", ex);
        }
        log.warn("Upstream HTTP error status={} for ICAO={}", status, icaoCode);
        return new UpstreamServiceException(Reason.UNAVAILABLE,
                "AviationWeather API returned HTTP " + status, ex);
    }

    private UpstreamServiceException translateNetworkException(IcaoCode icaoCode, ResourceAccessException ex) {
        if (isTimeout(ex)) {
            log.warn("Upstream timeout for ICAO={}", icaoCode);
            return new UpstreamServiceException(Reason.TIMEOUT,
                    "Timed out waiting for AviationWeather API", ex);
        }
        log.warn("Upstream I/O error for ICAO={}: {}", icaoCode, ex.getMessage());
        return new UpstreamServiceException(Reason.UNAVAILABLE,
                "Failed to reach AviationWeather API", ex);
    }

    private boolean isTimeout(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
