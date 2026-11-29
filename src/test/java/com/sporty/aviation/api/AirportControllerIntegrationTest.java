package com.sporty.aviation.api;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "aviation.upstream.connect-timeout=300ms",
                "aviation.upstream.read-timeout=300ms",
                "resilience4j.retry.instances.aviationWeather.max-attempts=2",
                "resilience4j.retry.instances.aviationWeather.wait-duration=10ms",
                "resilience4j.circuitbreaker.instances.aviationWeather.sliding-window-size=10",
                "resilience4j.circuitbreaker.instances.aviationWeather.minimum-number-of-calls=10"
        }
)
class AirportControllerIntegrationTest {

    private static WireMockServer wireMock;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeAll
    static void startWireMock() {
        wireMock = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        wireMock.start();
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @DynamicPropertySource
    static void overrideUpstreamUrl(DynamicPropertyRegistry registry) {
        registry.add("aviation.upstream.base-url", () -> wireMock.baseUrl());
    }

    @BeforeEach
    void setUp() {
        wireMock.resetAll();
        var cache = cacheManager.getCache("airports");
        if (cache != null) {
            cache.clear();
        }
        circuitBreakerRegistry.circuitBreaker("aviationWeather").reset();
    }

    @Test
    void shouldReturnAirportDetailsAndServeSubsequentCallsFromCache() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("KJFK"))
                .willReturn(okJson("""
                        [{
                          "icaoId": "KJFK",
                          "iataId": "JFK",
                          "name": "NEW YORK/JOHN F KENNEDY INTL ",
                          "state": "NY",
                          "country": "US",
                          "lat": 40.6399,
                          "lon": -73.7787,
                          "elev": 4,
                          "runways": [
                            {"id": "04L/22R", "dimension": "12079x200", "surface": "C", "alignment": 31}
                          ]
                        }]
                        """)));

        ResponseEntity<AirportResponse> first = restTemplate.getForEntity("/api/v1/airports/kjfk", AirportResponse.class);
        ResponseEntity<AirportResponse> second = restTemplate.getForEntity("/api/v1/airports/KJFK", AirportResponse.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(first.getBody()).isNotNull();
        assertThat(first.getBody().icao()).isEqualTo("KJFK");
        assertThat(first.getBody().iata()).isEqualTo("JFK");
        assertThat(first.getBody().name()).isEqualTo("NEW YORK/JOHN F KENNEDY INTL");
        assertThat(first.getBody().location().country()).isEqualTo("US");
        assertThat(first.getBody().runways()).hasSize(1);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.OK);
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }

    @Test
    void shouldReturn400ForInvalidIcaoCodeWithoutCallingUpstream() {
        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/JFK", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Invalid ICAO code");
        wireMock.verify(0, getRequestedFor(anyUrl()));
    }

    @Test
    void shouldReturn404ForUnknownPathInsteadOf500() {
        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        wireMock.verify(0, getRequestedFor(anyUrl()));
    }

    @Test
    void shouldReturn405ForUnsupportedHttpMethodInsteadOf500() {
        ResponseEntity<ProblemDetail> response = restTemplate.exchange(
                "/api/v1/airports/KJFK", HttpMethod.POST, null, ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        wireMock.verify(0, getRequestedFor(anyUrl()));
    }

    @Test
    void shouldReturn404WhenUpstreamReturns204NoContent() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("ZZZZ"))
                .willReturn(noContent()));

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/ZZZZ", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Airport not found");
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }

    @Test
    void shouldReturn504WhenUpstreamTimesOut() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("KORD"))
                .willReturn(okJson("[]").withFixedDelay(800)));

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/KORD", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Upstream timeout");
        wireMock.verify(2, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }

    @Test
    void shouldReturn503WithRetryAfterAndNotRetryWhenUpstreamReturns429RateLimit() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("SBGR"))
                .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "30")));

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/SBGR", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("30");
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Upstream rate limit exceeded");
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }

    @Test
    void shouldReturn502WithoutRetryWhenUpstreamBodyIsMalformed() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("EDDF"))
                .willReturn(okJson("<html>not json</html>")));

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/EDDF", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Invalid upstream response");
        wireMock.verify(1, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }

    @Test
    void shouldReturn503WithoutCallingUpstreamWhenCircuitIsOpen() {
        circuitBreakerRegistry.circuitBreaker("aviationWeather").transitionToOpenState();

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/KLAX", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isNotNull();
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Upstream temporarily disabled");
        wireMock.verify(0, getRequestedFor(anyUrl()));
    }

    @Test
    void shouldReturn502WhenUpstreamReturns5xx() {
        wireMock.stubFor(get(urlPathEqualTo("/api/data/airport"))
                .withQueryParam("ids", equalTo("EGLL"))
                .willReturn(serverError().withStatus(500)));

        ResponseEntity<ProblemDetail> response = restTemplate.getForEntity("/api/v1/airports/EGLL", ProblemDetail.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Upstream service unavailable");
        wireMock.verify(2, getRequestedFor(urlPathEqualTo("/api/data/airport")));
    }
}
