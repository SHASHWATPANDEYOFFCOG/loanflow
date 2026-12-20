package com.loanflow.service;

import com.loanflow.config.CacheConfig;
import com.loanflow.dto.DashboardStatsDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DashboardCacheTest {

    @Autowired
    DashboardService dashboardService;
    @Autowired
    ProductService productService;
    @Autowired
    CacheManager cacheManager;

    @BeforeEach
    void clear() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
    }

    @Test
    void secondDashboardCallIsServedFromCache() {
        Cache cache = cacheManager.getCache(CacheConfig.DASHBOARD_STATS);
        assertThat(cache.get("global")).isNull();

        DashboardStatsDto first = dashboardService.stats();
        assertThat(cache.get("global")).isNotNull();

        DashboardStatsDto second = dashboardService.stats();
        // Same instance back: the method body (and its SQL) did not run again.
        assertThat(second).isSameAs(first);
    }

    @Test
    void evictionForcesRecomputation() {
        DashboardStatsDto first = dashboardService.stats();
        cacheManager.getCache(CacheConfig.DASHBOARD_STATS).clear();
        assertThat(dashboardService.stats()).isNotSameAs(first);
    }

    @Test
    void productListIsCachedAndEvictedOnWrite() {
        var first = productService.activeProducts();
        assertThat(productService.activeProducts()).isSameAs(first);
        productService.deactivate(productService.allProducts().get(3).id());
        var afterWrite = productService.activeProducts();
        assertThat(afterWrite).isNotSameAs(first).hasSize(first.size() - 1);
        productService.update(productService.allProducts().get(3).id(), new com.loanflow.dto.LoanProductRequest(
                "Education Loan", "Restored", new java.math.BigDecimal("10.00"), new java.math.BigDecimal("50000"),
                new java.math.BigDecimal("4000000"), 12, 120, true));
        assertThat(productService.activeProducts()).hasSize(first.size());
    }
}
