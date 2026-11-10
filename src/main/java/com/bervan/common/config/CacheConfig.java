package com.bervan.common.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class CacheConfig {


    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager manager = new SimpleCacheManager();

        manager.setCaches(List.of(
                new ConcurrentMapCache("taskNotifications"),
                createCache("5minCache", 5),
                createCache("30minCache", 30),
                createCache("60minCache", 60),
                createCache("120minCache", 120)
        ));

        return manager;
    }

    private CaffeineCache createCache(String name, long minutes) {
        return new CaffeineCache(
                name,
                Caffeine.newBuilder()
                        .maximumSize(10_000)
                        .expireAfterWrite(Duration.ofMinutes(minutes))
                        .build()
        );
    }

}
