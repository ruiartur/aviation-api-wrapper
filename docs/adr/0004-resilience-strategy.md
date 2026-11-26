# ADR-0004: Resilience Strategy (Retry, Circuit Breaker, Fallback)

## Context
The upstream `aviationweather.gov` API can experience transient failures, latency spikes, or rate limiting (`429`). Retrying blindly can amplify outages (retry storms), while not retrying drops recoverable requests.

## Decision
- Use **Resilience4j** (`Retry` + `CircuitBreaker`) in `ResilientAirportGateway`:
  - **Retry (`aviationWeather`):** Max 3 attempts, initial wait `200ms`, exponential backoff (`multiplier: 2`) with randomized jitter (`randomized-wait-factor: 0.5`) to prevent thundering herds.
  - **What is retryable:** Only `UpstreamServiceException` (5xx, 429, timeouts, I/O errors) for idempotent `GET` requests.
  - **What is NOT retryable:** `AirportNotFoundException` (upstream `204` -> `404`) and `InvalidIcaoCodeException` (`400`) are explicitly ignored so they neither retry nor trip the circuit breaker.
  - **Circuit Breaker (`aviationWeather`):** Count-based sliding window of 10 calls, minimum 5 calls, `50%` failure-rate threshold, `15s` open state, `3` half-open probe calls.
  - **Fallback:** When the circuit is `OPEN`, `CallNotPermittedException` is caught by `fallbackLookup` and translated into `UpstreamServiceException(UNAVAILABLE)` so the API fails fast without waiting on the upstream.
- Separate `@Cacheable` (`AirportService`) from `@Retry`/`@CircuitBreaker` (`ResilientAirportGateway`) so cache hits succeed even if the circuit breaker is open.

## Alternatives Considered
- **Spring Retry:** Works for retries, but lacks a built-in circuit breaker and Micrometer/Actuator circuit-breaker health indicators.
- **Returning stale/mocked airport data on failure:** Misleading for aviation data; failing fast with a clear `503`/`504` when uncached data is unavailable is safer than fabricating results.

## Consequences
- Transient glitches recover automatically within ~0.5–1.0s.
- Sustained upstream outages trip the circuit breaker, protecting both our thread pool and the upstream API, while cached airports continue to be served.
