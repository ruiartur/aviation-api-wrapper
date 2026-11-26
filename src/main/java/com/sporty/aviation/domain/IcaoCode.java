package com.sporty.aviation.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validated 4-letter ICAO airport identifier (ICAO Doc 7910).
 */
public record IcaoCode(String value) {

    private static final Pattern ICAO_PATTERN = Pattern.compile("^[A-Z]{4}$");

    public IcaoCode {
        if (value == null) {
            throw new InvalidIcaoCodeException("ICAO code must not be null");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!ICAO_PATTERN.matcher(normalized).matches()) {
            throw new InvalidIcaoCodeException(
                    "Invalid ICAO code '%s': expected exactly 4 ASCII letters (e.g. KJFK, SBGR)".formatted(value));
        }
        value = normalized;
    }

    public static IcaoCode of(String raw) {
        return new IcaoCode(raw);
    }

    @Override
    public String toString() {
        return value;
    }
}
