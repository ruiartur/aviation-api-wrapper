# ADR-0007: Observability (Logs, Metrics, Health)

## Context
The assignment evaluates observability readiness: basic logging, error transparency, and metrics readiness without introducing heavy APM/monitoring stacks.

## Decision
- **Health & Metrics:** Enable Spring Boot Actuator endpoints `/actuator/health` and `/actuator/metrics` with `management.health.circuitbreakers.enabled=true` and `show-details: always` (there is no Spring Security, so `when_authorized` would hide the details from everyone) so Resilience4j circuit-breaker state (`CLOSED`, `OPEN`, `HALF_OPEN`), retry counts, HTTP server timings, and Caffeine cache hit/miss stats are automatically exposed via Micrometer.
- **Logging:** Use SLF4J structured warning/error logs at failure boundaries (`AviationWeatherClient`, `ResilientAirportGateway`, `GlobalExceptionHandler`), logging only non-sensitive identifiers (`ICAO=KJFK`, HTTP status) and never leaking stack traces in HTTP responses.

## Alternatives Considered
- **Adding Prometheus + Grafana + OpenTelemetry collector in Docker Compose:** Overengineering for a 90-minute take-home; Micrometer already makes the service metrics-ready for any Prometheus/OTel scraper in production.

## Consequences
- Zero extra infrastructure required to inspect service health, cache efficiency, and circuit-breaker state.
- Adding `micrometer-registry-prometheus` in production requires a single dependency with no code changes.
