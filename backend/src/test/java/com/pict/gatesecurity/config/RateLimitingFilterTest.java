package com.pict.gatesecurity.config;

import com.github.benmanes.caffeine.cache.Cache;
import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

class RateLimitingFilterTest {

    @Test
    void loginRequests_enforceExisting20PerMinuteLimitPerIp() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();

        for (int i = 0; i < 20; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.addHeader("X-Forwarded-For", "198.51.100.10, 10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertEquals(200, res.getStatus());
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.addHeader("X-Forwarded-For", "198.51.100.10, 10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertEquals(429, blockedRes.getStatus());
        assertTrue(blockedRes.getContentAsString().contains("Too many requests"));

        // Different IP or non-login route remains unthrottled
        MockHttpServletRequest otherIpReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        otherIpReq.setRemoteAddr("198.51.100.11");
        MockHttpServletResponse otherIpRes = new MockHttpServletResponse();
        filter.doFilter(otherIpReq, otherIpRes, new MockFilterChain());
        assertEquals(200, otherIpRes.getStatus());

        MockHttpServletRequest nonLoginReq = new MockHttpServletRequest("GET", "/api/v1/health");
        nonLoginReq.addHeader("X-Forwarded-For", "198.51.100.10");
        MockHttpServletResponse nonLoginRes = new MockHttpServletResponse();
        filter.doFilter(nonLoginReq, nonLoginRes, new MockFilterChain());
        assertEquals(200, nonLoginRes.getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void cache_remainsBoundedUnderManyDistinctIps() throws Exception {
        RateLimitingFilter filter = new RateLimitingFilter();

        for (int i = 0; i < 12_500; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("10." + ((i >> 16) & 0xFF) + "." + ((i >> 8) & 0xFF) + "." + (i & 0xFF));
            filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
        }

        Field cacheField = RateLimitingFilter.class.getDeclaredField("cache");
        cacheField.setAccessible(true);
        Cache<String, Bucket> cache = (Cache<String, Bucket>) cacheField.get(filter);
        cache.cleanUp();

        assertTrue(cache.estimatedSize() <= 10_000,
                "Expected bounded cache <= 10000, but found " + cache.estimatedSize());
    }
}
