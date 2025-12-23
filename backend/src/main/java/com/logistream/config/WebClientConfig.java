package com.logistream.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.netty.channel.ChannelOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class WebClientConfig {

    @Value("${external-apis.opensky.base-url}")
    private String openSkyBaseUrl;

    @Value("${external-apis.open-meteo.base-url}")
    private String openMeteoBaseUrl;

    @Value("${ai-service.url}")
    private String aiServiceUrl;

    @Bean
    public HttpClient httpClient() {
        return HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .responseTimeout(Duration.ofSeconds(10));
    }

    @Bean(name = "openSkyWebClient")
    public WebClient openSkyWebClient(HttpClient httpClient) {
        return WebClient.builder()
                .baseUrl(openSkyBaseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean(name = "openMeteoWebClient")
    public WebClient openMeteoWebClient(HttpClient httpClient) {
        return WebClient.builder()
                .baseUrl(openMeteoBaseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    @Bean(name = "aiServiceWebClient")
    public WebClient aiServiceWebClient(HttpClient httpClient) {
        return WebClient.builder()
                .baseUrl(aiServiceUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}
