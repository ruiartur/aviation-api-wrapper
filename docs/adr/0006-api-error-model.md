# ADR-0006: API Error Model (RFC 9457 ProblemDetail)

## Context
Clients and monitoring tools need consistent, machine-readable error responses without leaking internal stack traces or upstream implementation details.

## Decision
Use Spring Boot's native **RFC 9457 `ProblemDetail`** (`application/problem+json`) via `GlobalExceptionHandler` (`@RestControllerAdvice`):
- `400 Bad Request` (`Invalid ICAO code`): malformed ICAO input rejected at the boundary.
- `404 Not Found` (`Airport not found`): valid ICAO code that does not exist upstream (`204 No Content` from `aviationweather.gov`).
- `502 Bad Gateway` (`Upstream service unavailable`): upstream `5xx` or connection/I/O error.
- `502 Bad Gateway` (`Invalid upstream response`): upstream `4xx` other than `429`, or a body that cannot be parsed.
- `503 Service Unavailable` (`Upstream rate limit exceeded`): upstream `429` rate limit, with the upstream `Retry-After` passed on when present.
- `503 Service Unavailable` (`Upstream temporarily disabled`): circuit breaker open, with `Retry-After` set to the open-state wait.
- `504 Gateway Timeout` (`Upstream timeout`): upstream exceeded `readTimeout`.
- `500 Internal Server Error` (`Internal server error`): generic fallback without internal details.

## Alternatives Considered
- **Custom `{ "error": ..., "message": ... }` DTO:** Reinventing a standard that Spring Boot 3 already supports natively via `ProblemDetail`.

## Consequences
- Standardized, self-descriptive JSON error payloads with `status`, `title`, `detail`, `instance`, and `timestamp`.
- Clear separation between client errors (`4xx`) and upstream/infrastructure failures (`5xx`).
