package com.sporty.aviation.infrastructure.aviationweather;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.IcaoCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AviationWeatherMapperTest {

    private final AviationWeatherMapper mapper = new AviationWeatherMapper();

    @Test
    void shouldMapUpstreamDtoAndTrimWhitespace() {
        var dto = new AviationWeatherAirportDto(
                "KJFK",
                "JFK",
                "NEW YORK/JOHN F KENNEDY INTL ",
                "NY",
                "US",
                40.6399,
                -73.7787,
                4,
                List.of(new AviationWeatherAirportDto.RunwayDto("04L/22R", "12079x200", "C", 31))
        );

        Airport airport = mapper.toDomain(IcaoCode.of("KJFK"), dto);

        assertThat(airport.icaoCode()).isEqualTo(IcaoCode.of("KJFK"));
        assertThat(airport.iataCode()).isEqualTo("JFK");
        assertThat(airport.name()).isEqualTo("NEW YORK/JOHN F KENNEDY INTL");
        assertThat(airport.state()).isEqualTo("NY");
        assertThat(airport.country()).isEqualTo("US");
        assertThat(airport.latitude()).isEqualTo(40.6399);
        assertThat(airport.longitude()).isEqualTo(-73.7787);
        assertThat(airport.elevationMeters()).isEqualTo(4);
        assertThat(airport.runways()).hasSize(1);
        assertThat(airport.runways().getFirst().id()).isEqualTo("04L/22R");
    }

    @Test
    void shouldNormalizeBlankOrDashIataAndNullRunways() {
        var dto = new AviationWeatherAirportDto(
                "SBGR",
                "-",
                "  GUARULHOS  ",
                null,
                "BR",
                -23.4315,
                -46.4713,
                745,
                null
        );

        Airport airport = mapper.toDomain(IcaoCode.of("SBGR"), dto);

        assertThat(airport.iataCode()).isNull();
        assertThat(airport.name()).isEqualTo("GUARULHOS");
        assertThat(airport.runways()).isEmpty();
    }
}
