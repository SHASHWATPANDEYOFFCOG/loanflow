package com.loanflow.config;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.loanflow.dto.DashboardStatsDto;
import com.loanflow.dto.LoanProductDto;
import com.loanflow.dto.RejectionReasonDto;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String PRODUCTS = "products";
    public static final String DASHBOARD_STATS = "dashboardStats";
    public static final String REJECTION_REASONS = "rejectionReasons";

    /**
     * Each Redis cache gets its own typed JSON serializer: values stay human-readable in redis-cli
     * and records deserialize back to the right type without polymorphic type metadata.
     */
    @Bean
    public RedisCacheManagerBuilderCustomizer redisCacheCustomizer(LoanFlowProperties properties) {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        Duration ttl = Duration.ofMinutes(properties.cache().ttlMinutes());
        JavaType productList = mapper.getTypeFactory().constructCollectionType(List.class, LoanProductDto.class);
        JavaType reasonList = mapper.getTypeFactory().constructCollectionType(List.class, RejectionReasonDto.class);
        return builder -> builder
                .withCacheConfiguration(PRODUCTS, config(ttl, new Jackson2JsonRedisSerializer<>(mapper, productList)))
                .withCacheConfiguration(REJECTION_REASONS, config(Duration.ofHours(1), new Jackson2JsonRedisSerializer<>(mapper, reasonList)))
                .withCacheConfiguration(DASHBOARD_STATS, config(ttl, new Jackson2JsonRedisSerializer<>(mapper, DashboardStatsDto.class)));
    }

    private static RedisCacheConfiguration config(Duration ttl, Jackson2JsonRedisSerializer<?> serializer) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("loanflow::")
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
    }
}
