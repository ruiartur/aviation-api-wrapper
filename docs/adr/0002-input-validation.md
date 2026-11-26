# ADR-0002: Input Validation at the Boundary

## Context
The API accepts an ICAO airport code as a path parameter. Invalid inputs (empty strings, 3-letter IATA codes like `JFK`, numeric strings, or injection payloads) should be rejected before hitting the cache, resilience layer, or upstream HTTP client.

## Decision
- Represent ICAO codes with a dedicated `IcaoCode` value object (`record`) whose compact constructor trims, uppercases, and validates against `^[A-Z]{4}$` (standard 4-letter ICAO Doc 7910 location indicator).
- Validate at the HTTP boundary when constructing `IcaoCode.of(raw)` in the controller, throwing `InvalidIcaoCodeException` mapped to HTTP `400 Bad Request`.
- Inside `AirportService` and `AirportProvider`, accept `IcaoCode` rather than raw `String` so invalid states are unrepresentable internally.

## Alternatives Considered
- **Bean Validation `@Pattern` on a `String` parameter:** Validates at the controller, but leaves internal methods accepting unvalidated `String`s and requires `@Validated` proxy overhead on the controller.
- **Allowing digits (`^[A-Z0-9]{4}$`):** Some local FAA identifiers use digits, but the assignment scopes strictly to ICAO codes (`^[A-Z]{4}$`), making validation clearer and stricter.

## Consequences
- Validation and normalization (e.g., `kjfk` -> `KJFK`) live in one place (`IcaoCode`).
- Cache keys are always canonical uppercase `IcaoCode`s, preventing duplicate cache entries for `kjfk` and `KJFK`.
