package com.sporty.aviation.infrastructure.aviationweather;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "aviation.upstream")
public record AviationWeatherProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout
) {
    public AviationWeatherProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://aviationweather.gov";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(2);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(3);
        }
    }
}
