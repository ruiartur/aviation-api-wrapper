# ADR-0001: Domain Model and Provider Abstraction

## Context
The service integrates with `aviationweather.gov` to retrieve airport information by ICAO code. A key evaluation criterion is extensibility: the service should not be tightly coupled to a single upstream provider or its JSON schema, while avoiding unnecessary architectural ceremony (no full multi-module hexagonal boilerplate).

## Decision
- Introduce a single provider interface `AirportProvider` in `com.sporty.aviation.domain` with `Optional<Airport> findByIcao(IcaoCode icaoCode)`.
- Model `Airport`, `Runway`, and `IcaoCode` as immutable Java `record`s in the domain package, completely independent of `AviationWeatherAirportDto`.
- Map upstream responses inside `infrastructure.aviationweather.AviationWeatherMapper` so upstream quirks (e.g., trailing whitespace in `name`, nullable `faaId`, upstream field names like `icaoId`/`elev`) never leak into the service or API layers.

## Alternatives Considered
- **Returning upstream DTOs directly:** Simpler initially, but couples the public API contract and business logic to `aviationweather.gov` field names and breaks consumers if a second provider is added.
- **Multi-module hexagonal architecture (ports/adapters/use-cases per class):** Excessive for a single-endpoint microservice and violates the 90-minute scope constraint.

## Consequences
- Adding a fallback or secondary provider (e.g., FlightAware, OpenAIP) only requires implementing `AirportProvider` and wiring it via Spring configuration.
- Domain and API contracts remain stable even if `aviationweather.gov` changes its JSON structure.
