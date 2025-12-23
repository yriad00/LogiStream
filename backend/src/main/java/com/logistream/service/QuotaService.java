package com.logistream.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaService {

    private final ReactiveRedisTemplate<String, String> redisTemplate;

    @Value("${external-apis.opensky.daily-quota}")
    private int openSkyQuota;

    @Value("${external-apis.open-meteo.daily-quota}")
    private int openMeteoQuota;

    private static final String QUOTA_PREFIX = "logistream:quota:";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * Check if we can make a request to the specified API based on daily quota
     */
    public Mono<Boolean> canMakeRequest(String apiName) {
        String key = getQuotaKey(apiName);
        int limit = getQuotaLimit(apiName);

        return redisTemplate.opsForValue().get(key)
                .map(Integer::parseInt)
                .defaultIfEmpty(0)
                .map(count -> {
                    boolean allowed = count < limit;
                    if (!allowed) {
                        log.warn("API quota exceeded for {}: {}/{}", apiName, count, limit);
                    }
                    return allowed;
                });
    }

    /**
     * Increment the quota counter for the specified API
     */
    public Mono<Long> incrementQuota(String apiName) {
        String key = getQuotaKey(apiName);

        return redisTemplate.opsForValue().increment(key)
                .flatMap(count -> {
                    if (count == 1) {
                        // First request of the day, set expiry at midnight
                        return redisTemplate.expire(key, Duration.ofDays(1))
                                .thenReturn(count);
                    }
                    return Mono.just(count);
                })
                .doOnNext(count -> log.debug("API quota for {}: {}/{}",
                        apiName, count, getQuotaLimit(apiName)));
    }

    /**
     * Get remaining quota for the specified API
     */
    public Mono<Integer> getRemainingQuota(String apiName) {
        String key = getQuotaKey(apiName);
        int limit = getQuotaLimit(apiName);

        return redisTemplate.opsForValue().get(key)
                .map(Integer::parseInt)
                .defaultIfEmpty(0)
                .map(count -> Math.max(0, limit - count));
    }

    /**
     * Get current quota usage for the specified API
     */
    public Mono<Integer> getCurrentUsage(String apiName) {
        String key = getQuotaKey(apiName);

        return redisTemplate.opsForValue().get(key)
                .map(Integer::parseInt)
                .defaultIfEmpty(0);
    }

    private String getQuotaKey(String apiName) {
        String today = LocalDate.now().format(DATE_FORMATTER);
        return QUOTA_PREFIX + apiName + ":" + today;
    }

    private int getQuotaLimit(String apiName) {
        return switch (apiName.toLowerCase()) {
            case "opensky" -> openSkyQuota;
            case "openmeteo" -> openMeteoQuota;
            default -> 1000; // Default limit
        };
    }
}
