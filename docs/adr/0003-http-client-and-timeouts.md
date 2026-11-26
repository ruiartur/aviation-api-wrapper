# ADR-0003: HTTP Client and Timeout Configuration

## Context
The service calls `https://aviationweather.gov/api/data/airport` over HTTPS. Without explicit timeouts, a slow or stalled upstream holds servlet threads indefinitely, causing thread-pool exhaustion under load.

## Decision
- Use Spring Framework's synchronous `RestClient` (introduced in Spring 6.1 / Spring Boot 3.2) backed by `SimpleClientHttpRequestFactory`.
- Configure explicit `connectTimeout` (`2s`) and `readTimeout` (`3s`) via `AviationWeatherProperties` (`aviation.upstream.*`).
- Send an explicit `User-Agent` header (`sporty-aviation-wrapper/0.1`), which is good citizenship for public government APIs like NOAA/AviationWeather.gov.
- Translate `204 No Content` (the upstream's response for unknown ICAO codes) into `Optional.empty()`, `429` into `UpstreamServiceException(RATE_LIMITED)`, `SocketTimeoutException` into `UpstreamServiceException(TIMEOUT)`, and other `5xx`/I/O failures into `UpstreamServiceException(UNAVAILABLE)`.

## Alternatives Considered
- **Spring `WebClient` (Reactor Netty):** Non-blocking, but introduces reactive complexity for a simple single-call synchronous REST endpoint. With Java 21 virtual threads (optional in production via `spring.threads.virtual.enabled=true`), synchronous `RestClient` scales cleanly without reactive overhead.
- **Feign / OpenFeign:** Adds extra dependency and annotation magic for a single GET endpoint.

## Consequences
- Every upstream call is bounded by a deterministic timeout (`2s` connect, `3s` read), preventing hung threads.
- Note on retry + timeout budget: with up to 3 attempts and exponential backoff, worst-case request latency is bounded and predictable (see ADR-0004).
