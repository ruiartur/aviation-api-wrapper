package com.sporty.aviation.api;

import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.IcaoCode;
import com.sporty.aviation.service.AirportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/airports")
public class AirportController {

    private final AirportService airportService;

    public AirportController(AirportService airportService) {
        this.airportService = airportService;
    }

    @GetMapping("/{icao}")
    public AirportResponse getAirportByIcao(@PathVariable String icao) {
        IcaoCode validatedIcao = IcaoCode.of(icao);
        Airport airport = airportService.getByIcao(validatedIcao);
        return AirportResponse.from(airport);
    }
}
