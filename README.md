# Aviation API Wrapper

A resilient, stateless **Java 21 + Spring Boot 3.4** microservice that wraps the public [AviationWeather.gov Data API](https://aviationweather.gov/data/api/) to look up airport details by 4-letter ICAO code.

---

## Setup & Run

### Prerequisites
- **Java 21** and **Maven 3.8+** (for local execution)
- **Docker** (optional, for containerized execution)

### Run with Maven
```bash
mvn spring-boot:run
```

### Run with Docker
```bash
docker build -t aviation-api-wrapper .
docker run --rm -p 8080:8080 aviation-api-wrapper
```

### Try it
Either way, the service listens on port `8080`. It is a JSON API with no web page, so the root
(`http://localhost:8080/`) answers `404 Not Found`. Call the airport endpoint instead:

```bash
curl -sS http://localhost:8080/api/v1/airports/KJFK
```

Or open http://localhost:8080/api/v1/airports/KJFK in a browser. More examples are in
[API Usage](#api-usage-curl-examples).

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/airports/{icao}` | Airport details by 4-letter ICAO code (e.g. `KJFK`, `SBGR`, `EGLL`) |
| `GET /actuator/health` | Liveness, including the upstream circuit-breaker state |
| `GET /actuator/metrics` | Micrometer metrics (HTTP, cache, retry, circuit breaker) |

---

## Running Tests

All unit, component, and end-to-end integration tests run offline using **WireMock**:
```bash
mvn test
```

---

## API Usage (`curl` examples)

### 1. Successful lookup (`200 OK`)
```bash
curl -sS http://localhost:8080/api/v1/airports/KJFK | jq
```
```json
{
  "icao": "KJFK",
  "iata": "JFK",
  "name": "NEW YORK/JOHN F KENNEDY INTL",
  "location": {
    "state": "NY",
    "country": "US",
    "latitude": 40.6399,
    "longitude": -73.7787,
    "elevationMeters": 4
  },
  "runways": [
    {
      "id": "04L/22R",
      "dimension": "12079x200",
      "surface": "C",
      "alignment": 31
    }
  ]
}
```

### 2. Unknown ICAO (`404 Not Found`)
```bash
curl -i -sS http://localhost:8080/api/v1/airports/ZZZZ
```

### 3. Invalid ICAO format (`400 Bad Request`)
```bash
curl -i -sS http://localhost:8080/api/v1/airports/JFK
```

### 4. Health & Metrics
```bash
curl -sS http://localhost:8080/actuator/health
curl -sS http://localhost:8080/actuator/metrics
```

---

## Architecture Summary

The service follows a clean, stateless layered architecture without overengineering:

- **`api`** (`AirportController`, `AirportResponse`, `GlobalExceptionHandler`): HTTP boundary, canonical `IcaoCode` parsing, and RFC 9457 `ProblemDetail` error mapping.
- **`domain`** (`Airport`, `Runway`, `IcaoCode`, `AirportProvider`, domain exceptions): Immutable domain model and single provider interface (`AirportProvider`) decoupling business logic from any specific upstream API.
- **`service`** (`AirportService`, `ResilientAirportGateway`, `TransientUpstreamFailure`): Coordinates in-memory Caffeine caching (`@Cacheable`) outside Resilience4j `@Retry` (exponential backoff + jitter, transient failures only) and `@CircuitBreaker` (fast-fail when open).
- **`infrastructure.aviationweather`** (`AviationWeatherClient`, `AviationWeatherMapper`, `AviationWeatherProperties`): `RestClient` integration with explicit connect/read timeouts (`2s`/`3s`) and anti-corruption mapping.

### Architecture Decision Records (ADRs)
- [ADR-0001: Domain Model and Provider Abstraction](docs/adr/0001-domain-model-and-provider-abstraction.md)
- [ADR-0002: Input Validation at the Boundary](docs/adr/0002-input-validation.md)
- [ADR-0003: HTTP Client and Timeout Configuration](docs/adr/0003-http-client-and-timeouts.md)
- [ADR-0004: Resilience Strategy (Retry, Circuit Breaker, Fallback)](docs/adr/0004-resilience-strategy.md)
- [ADR-0005: Caching Strategy and TTL](docs/adr/0005-caching-strategy.md)
- [ADR-0006: API Error Model (RFC 9457 ProblemDetail)](docs/adr/0006-api-error-model.md)
- [ADR-0007: Observability (Logs, Metrics, Health)](docs/adr/0007-observability.md)
- [ADR-0008: Testing Strategy](docs/adr/0008-testing-strategy.md)

---

## Error Handling

All error responses use **RFC 9457 `ProblemDetail`** (`application/problem+json`).

| Scenario | HTTP Status | `title` | Upstream Retried? |
|---|---|---|---|
| Invalid ICAO (not 4 ASCII letters) | `400 Bad Request` | `Invalid ICAO code` | No (upstream never called) |
| Unknown path (e.g. `/`) | `404 Not Found` | `Not Found` | No (upstream never called) |
| Unsupported HTTP method (e.g. `POST`) | `405 Method Not Allowed` | `Method Not Allowed` | No (upstream never called) |
| Unknown ICAO (upstream `204 No Content`) | `404 Not Found` | `Airport not found` | No |
| Upstream `5xx` / I/O error | `502 Bad Gateway` | `Upstream service unavailable` | Yes (exponential backoff + jitter) |
| Upstream read/connect timeout | `504 Gateway Timeout` | `Upstream timeout` | Yes (exponential backoff + jitter) |
| Upstream other `4xx` / unreadable body (schema change) | `502 Bad Gateway` | `Invalid upstream response` | No (same answer every time) |
| Upstream rate limit (`429`) | `503 Service Unavailable` + upstream `Retry-After` | `Upstream rate limit exceeded` | No (retrying would worsen throttling) |
| Circuit breaker open | `503 Service Unavailable` + `Retry-After` (open-state wait) | `Upstream temporarily disabled` | No (upstream not called) |
| Unexpected internal error | `500 Internal Server Error` | `Internal server error` | No |

---

## Assumptions
- Only 4-letter ICAO location indicators (`^[A-Z]{4}$`) are in scope (inputs are trimmed and uppercased).
- `aviationweather.gov` returns `HTTP 204 No Content` with an empty body for unknown ICAO codes (verified against the live API).
- Airport metadata changes infrequently (`Cache-Control: max-age=3600` upstream), so a 60-minute in-memory cache TTL is appropriate.
- No authentication, user management, or persistence is required.

---

## Known Limitations
- **No total request deadline:** the read timeout applies per socket read, so the worst case for an uncached lookup is roughly 3 × (2s + 3s) + backoff. A Resilience4j `TimeLimiter` or an overall time budget would cap it.
- **No stale-data fallback:** an uncached airport fails fast while the upstream is down instead of serving older data (see ADR-0004).
- **`Retry-After` from the upstream is honoured only in delta-seconds form**; an HTTP-date value is ignored.

## Next Steps (Production Readiness)
- **Distributed Cache:** Swap Caffeine for Redis via Spring `CacheManager` when scaling horizontally across multiple replicas.
- **HTTP Connection Pooling & Virtual Threads:** Replace `SimpleClientHttpRequestFactory` with Apache HttpClient 5 (`HttpComponentsClientHttpRequestFactory`) and enable `spring.threads.virtual.enabled=true`.
- **Secondary Provider Fallback:** Add a second `AirportProvider` implementation (e.g., OpenAIP or FlightAware) as a composite/fallback provider.
- **Full Observability Export:** Add `micrometer-registry-prometheus` and OpenTelemetry tracing (`micrometer-tracing-bridge-otel`).
- **API Documentation & Rate Limiting:** Expose OpenAPI/Swagger via `springdoc-openapi` and add inbound rate limiting at the API gateway or with Bucket4j.

---

## AI Usage
AI assistance was used during development to accelerate boilerplate generation, draft ADR/README documentation, and scaffold WireMock test cases. All generated code and assumptions were verified by:
- Querying the live `https://aviationweather.gov/api/data/airport` endpoint and OpenAPI schema (`/data/schema/openapi.yaml`) to confirm real payloads, `204` behavior, and `Cache-Control` headers.
- Reviewing every class, timeout, and Resilience4j aspect ordering manually.
- Running the full offline unit and WireMock E2E integration test suite (`mvn test`).
