package com.loanflow.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The same end-to-end flow against real PostgreSQL 16 and Redis 7 (Flyway migrations, native
 * aggregate SQL, Redis cache serialisation). Skipped automatically when Docker is not available;
 * always runs in GitHub Actions.
 */
@SpringBootTest(properties = {"spring.cache.type=redis", "management.health.redis.enabled=true"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
class PostgresRedisLoanFlowTest extends AbstractLoanFlowTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Container
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    @Autowired
    StringRedisTemplate redis;

    @Test
    void dashboardStatsAreCachedInRedis() throws Exception {
        call(get("/api/dashboard/stats"), managerToken, null).andExpect(status().isOk());
        assertThat(redis.keys("loanflow::dashboardStats*")).isNotEmpty();
        JsonNode second = body(call(get("/api/dashboard/stats"), managerToken, null).andExpect(status().isOk()));
        assertThat(second.get("countsByStatus")).isNotNull();
    }
}
