# ADR-0005: Caching Strategy and TTL

## Context
Airport metadata (name, coordinates, elevation, runways) changes rarely, and `aviationweather.gov` explicitly returns `Cache-Control: max-age=3600` on `/api/data/airport` responses. Calling the upstream on every request increases latency and risks hitting rate limits under load.

## Decision
- Add an in-memory **Caffeine** cache (`airports`) via Spring Cache (`@Cacheable`) in `AirportService`.
- Configure `expireAfterWrite` to **60 minutes** (matching the upstream's `max-age=3600` header), `maximumSize` of **2,000** entries (bounded memory), and `recordStats()` for Micrometer/Actuator visibility.
- Cache only successful `Airport` lookups; `AirportNotFoundException` and `UpstreamServiceException` are never cached.

## Alternatives Considered
- **Redis:** Adds external infrastructure, operational overhead, and network latency, violating the no-overengineering constraint for a single-instance/stateless take-home.
- **No cache:** Every request hits `aviationweather.gov`, increasing p99 latency and rate-limit exposure.

## Consequences
- Repeated lookups for popular airports (e.g., `KJFK`, `SBGR`) are served in sub-millisecond time and remain available even if the upstream is temporarily down or the circuit breaker is open.
- In a multi-instance deployment, each pod maintains its own local cache (acceptable for 60-minute airport metadata; Redis can be plugged in via `CacheManager` later without changing `AirportService`).
