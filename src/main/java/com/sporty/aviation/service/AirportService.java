package com.sporty.aviation.service;

import com.sporty.aviation.config.CacheConfig;
import com.sporty.aviation.domain.Airport;
import com.sporty.aviation.domain.IcaoCode;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Stateless application service coordinating caching and resilient upstream lookups.
 */
@Service
public class AirportService {

    private final ResilientAirportGateway gateway;

    public AirportService(ResilientAirportGateway gateway) {
        this.gateway = gateway;
    }

    @Cacheable(cacheNames = CacheConfig.AIRPORTS_CACHE, key = "#icaoCode.value()")
    public Airport getByIcao(IcaoCode icaoCode) {
        return gateway.fetchByIcao(icaoCode);
    }
}
