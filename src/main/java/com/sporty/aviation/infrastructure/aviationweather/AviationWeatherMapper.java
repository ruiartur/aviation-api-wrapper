package com.sporty.aviation.infrastructure.aviationweather;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.domain.Runway;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Pure mapper converting AviationWeather.gov DTOs into domain Airport objects.
 */
@Component
public class AviationWeatherMapper {

    public Airport toDomain(IcaoCode requestedIcao, AviationWeatherAirportDto dto) {
        List<Runway> runways = dto.runways() == null
                ? List.of()
                : dto.runways().stream()
                .map(r -> new Runway(r.id(), r.dimension(), r.surface(), r.alignment()))
                .toList();

        return new Airport(
                requestedIcao,
                normalizeOptional(dto.iataId()),
                normalizeOptional(dto.name()),
                normalizeOptional(dto.state()),
                normalizeOptional(dto.country()),
                dto.lat(),
                dto.lon(),
                dto.elev(),
                runways
        );
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return (trimmed.isEmpty() || "-".equals(trimmed)) ? null : trimmed;
    }
}
