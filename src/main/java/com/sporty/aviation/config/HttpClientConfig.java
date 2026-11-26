package com.sporty.aviation.config;

import com.sporty.aviation.infrastructure.aviationweather.AviationWeatherProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(AviationWeatherProperties.class)
public class HttpClientConfig {

    @Bean
    RestClient aviationWeatherRestClient(AviationWeatherProperties properties) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());

        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, "sporty-aviation-wrapper/0.1")
                .requestFactory(requestFactory)
                .build();
    }
}
