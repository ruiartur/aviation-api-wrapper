package com.sporty.aviation.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String AIRPORTS_CACHE = "airports";

    @Bean
    CacheManager cacheManager() {
        var manager = new CaffeineCacheManager(AIRPORTS_CACHE);
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(2_000)
                .expireAfterWrite(60, TimeUnit.MINUTES)
                .recordStats());
        return manager;
    }
}
