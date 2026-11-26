# ADR-0008: Testing Strategy

## Context
The assignment requires at least one integration test, and we want high confidence in resilience, validation, and upstream edge cases without flaky tests that depend on live internet access.

## Decision
- **Unit tests** only where genuine logic lives:
  - `IcaoCodeTest`: normalization and boundary validation (`^[A-Z]{4}$`, nulls, blanks, invalid lengths/digits).
  - `AviationWeatherMapperTest`: whitespace trimming, nullable `iataId` (`"-"` -> `null`), and runway mapping.
- **Component tests with WireMock (`AviationWeatherClientTest`)**: verify HTTP `200`, `204`, `429`, `503`, and read timeouts against a local WireMock server.
- **Service resilience & cache tests (`AirportServiceTest`)**: verify Caffeine cache hit, non-retry on `404`, retry on transient failures, and circuit-breaker opening.
- **End-to-end integration test (`AirportControllerIntegrationTest`)**: full Spring Boot context (`RANDOM_PORT`) + `TestRestTemplate` + `WireMockServer` covering `200` (+ cache hit), `400`, `404`, `504`, `503`, and `502`.

## Alternatives Considered
- **Calling live `aviationweather.gov` in CI tests:** Flaky, slow, and cannot deterministically simulate `429`, `503`, or timeouts.

## Consequences
- All tests run fast (~5 seconds), deterministically, and offline in any CI environment.
