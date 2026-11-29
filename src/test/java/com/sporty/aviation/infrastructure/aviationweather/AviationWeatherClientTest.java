package com.sporty.aviation.infrastructure.aviationweather;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.UpstreamServiceException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Optional;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AviationWeatherClientTest {

    private static WireMockServer wireMock;
    private AviationWeatherClient client;

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @BeforeEach
    void setUp() {
        wireMock.resetAll();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(500));
        factory.setReadTimeout(Duration.ofMillis(500));

        RestClient restClient = RestClient.builder()
                .baseUrl(wireMock.baseUrl())
                .requestFactory(factory)
                .build();

        client = new AviationWeatherClient(restClient, new AviationWeatherMapper());
    }

    @Test
    void shouldReturnAirportWhenUpstreamReturns200() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("KJFK"))
                .withQueryParam("format", equalTo("json"))
                .willReturn(okJson("""
                        [{"icaoId":"KJFK","iataId":"JFK","name":"NEW YORK/JOHN F KENNEDY INTL ","state":"NY","country":"US","lat":40.6399,"lon":-73.7787,"elev":4,"runways":[]}]
                        """)));

        Optional<Airport> result = client.findByIcao(IcaoCode.of("KJFK"));

        assertThat(result).isPresent();
        assertThat(result.get().iataCode()).isEqualTo("JFK");
        assertThat(result.get().name()).isEqualTo("NEW YORK/JOHN F KENNEDY INTL");
    }

    @Test
    void shouldReturnEmptyWhenUpstreamReturns204NoContent() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("ZZZZ"))
                .willReturn(noContent()));

        Optional<Airport> result = client.findByIcao(IcaoCode.of("ZZZZ"));

        assertThat(result).isEmpty();
    }

    @Test
    void shouldThrowRateLimitedWhenUpstreamReturns429() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(aResponse().withStatus(429)));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(UpstreamServiceException.Reason.RATE_LIMITED);
    }

    @Test
    void shouldExposeRetryAfterWhenUpstreamReturns429WithHeader() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "30")));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getRetryAfter())
                .isEqualTo(Optional.of(Duration.ofSeconds(30)));
    }

    @Test
    void shouldThrowInvalidResponseWhenUpstreamReturnsNon429ClientError() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(aResponse().withStatus(400)));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(UpstreamServiceException.Reason.INVALID_RESPONSE);
    }

    @Test
    void shouldThrowInvalidResponseWhenUpstreamBodyIsMalformed() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(okJson("{\"unexpected\": \"shape\"")));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(UpstreamServiceException.Reason.INVALID_RESPONSE);
    }

    @Test
    void shouldThrowUnavailableWhenUpstreamReturns503() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(serverError().withStatus(503)));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(UpstreamServiceException.Reason.UNAVAILABLE);
    }

    @Test
    void shouldThrowTimeoutWhenUpstreamExceedsReadTimeout() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .willReturn(okJson("[]").withFixedDelay(1000)));

        assertThatThrownBy(() -> client.findByIcao(IcaoCode.of("KJFK")))
                .isInstanceOf(UpstreamServiceException.class)
                .extracting(e -> ((UpstreamServiceException) e).getReason())
                .isEqualTo(UpstreamServiceException.Reason.TIMEOUT);
    }
}
