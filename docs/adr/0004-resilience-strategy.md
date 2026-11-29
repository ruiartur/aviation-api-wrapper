# ADR-0004: Resilience Strategy (Retry, Circuit Breaker, Fallback)

## Context
The upstream `aviationweather.gov` API can experience transient failures, latency spikes, or rate limiting (`429`). Retrying blindly can amplify outages (retry storms), while not retrying drops recoverable requests.

## Decision
- Use **Resilience4j** (`Retry` + `CircuitBreaker`) in `ResilientAirportGateway`:
  - **Retry (`aviationWeather`):** Max 3 attempts, initial wait `200ms`, exponential backoff (`multiplier: 2`) with randomized jitter (`randomized-wait-factor: 0.5`) to prevent thundering herds.
  - **What is retryable:** Only *transient* failures, decided by `TransientUpstreamFailure` (`retry-exception-predicate`) from `UpstreamServiceException.Reason`: `TIMEOUT` and `UNAVAILABLE` (5xx, I/O errors), for idempotent `GET` requests.
  - **What is NOT retryable:**
    - `AirportNotFoundException` (upstream `204` -> `404`) and `InvalidIcaoCodeException` (`400`), which also do not count as circuit-breaker failures.
    - `RATE_LIMITED` (upstream `429`): retrying within milliseconds only deepens the throttling. The upstream `Retry-After` is passed on to the client instead.
    - `INVALID_RESPONSE` (other upstream `4xx`, or a body that cannot be parsed): the same request gets the same answer.
    - `CIRCUIT_OPEN`: Retry is the outer aspect, so without this rule an open circuit would be "retried" 3 times with backoff, adding about 600ms to every fast-fail.
  - **Circuit Breaker (`aviationWeather`):** Count-based sliding window of 10 calls, minimum 5 calls, `50%` failure-rate threshold, `15s` open state, `3` half-open probe calls.
  - **Aspect order:** Resilience4j defaults, with Retry outside CircuitBreaker. Every attempt counts toward the failure rate, so a dead upstream trips the circuit quickly.
  - **Fallback:** When the circuit is `OPEN`, `CallNotPermittedException` is caught by `fallbackLookup` and translated into `UpstreamServiceException(CIRCUIT_OPEN)` with `Retry-After` set to the open-state wait, so the API fails fast (`503`) without calling the upstream. Every other exception propagates unchanged.
- Separate `@Cacheable` (`AirportService`) from `@Retry`/`@CircuitBreaker` (`ResilientAirportGateway`) so cache hits succeed even if the circuit breaker is open.

## Alternatives Considered
- **Spring Retry:** Works for retries, but lacks a built-in circuit breaker and Micrometer/Actuator circuit-breaker health indicators.
- **Returning stale/mocked airport data on failure:** Misleading for aviation data; failing fast with a clear `503`/`504` when uncached data is unavailable is safer than fabricating results.

## Consequences
- Transient glitches recover automatically within ~0.5–1.0s.
- Sustained upstream outages trip the circuit breaker, protecting both our thread pool and the upstream API, while cached airports continue to be served.
