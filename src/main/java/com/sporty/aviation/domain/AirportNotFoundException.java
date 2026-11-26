package com.sporty.aviation.domain;

public class AirportNotFoundException extends RuntimeException {

    private final IcaoCode icaoCode;

    public AirportNotFoundException(IcaoCode icaoCode) {
        super("Airport not found for ICAO code: " + icaoCode.value());
        this.icaoCode = icaoCode;
    }

    public IcaoCode getIcaoCode() {
        return icaoCode;
    }
}
