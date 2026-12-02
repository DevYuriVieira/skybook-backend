package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterWhiteBoxTest {

    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        filterChain = mock(FilterChain.class);
        MDC.put(TraceCorrelationFilter.MDC_TRACE_ID, "trace-rate-001");
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void unmatchedGetRequestPassesThroughWithoutRateHeaders() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/flights");
        request.setRemoteAddr("198.51.100.10");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(HttpStatus.OK.value());
        assertThat(response.getHeader("X-RateLimit-Limit")).isNull();
        verify(filterChain, times(1)).doFilter(request, response);
    }

    @Test
    void enforcesAuthLoginLimitTenPerMinuteAndReturns429OnEleventhAttempt() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();
        String clientIp = "198.51.100.20";

        for (int i = 1; i <= 10; i += 1) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr(clientIp);
            MockHttpServletResponse res = new MockHttpServletResponse();

            filter.doFilterInternal(req, res, filterChain);

            assertThat(res.getStatus()).isEqualTo(HttpStatus.OK.value());
            assertThat(res.getHeader("X-RateLimit-Limit")).isEqualTo("10");
            assertThat(res.getHeader("X-RateLimit-Remaining")).isEqualTo(String.valueOf(10 - i));
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        blockedReq.setRemoteAddr(clientIp);
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();

        filter.doFilterInternal(blockedReq, blockedRes, filterChain);

        assertThat(blockedRes.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blockedRes.getHeader("X-RateLimit-Limit")).isEqualTo("10");
        assertThat(blockedRes.getHeader("X-RateLimit-Remaining")).isEqualTo("0");
        assertThat(blockedRes.getContentAsString())
                .contains("\"code\":\"RATE_LIMIT_EXCEEDED\"")
                .contains("\"traceId\":\"trace-rate-001\"");
    }

    @Test
    void enforcesRegisterLimitSixAndSeatHoldLimitTwentyPerMinute() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 6; i += 1) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/register");
            req.setRemoteAddr("198.51.100.30");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilterInternal(req, res, filterChain);
            assertThat(res.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest registerBlocked = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        registerBlocked.setRemoteAddr("198.51.100.30");
        MockHttpServletResponse registerBlockedRes = new MockHttpServletResponse();
        filter.doFilterInternal(registerBlocked, registerBlockedRes, filterChain);
        assertThat(registerBlockedRes.getStatus()).isEqualTo(429);
        assertThat(registerBlockedRes.getHeader("X-RateLimit-Limit")).isEqualTo("6");

        for (int i = 0; i < 20; i += 1) {
            MockHttpServletRequest holdReq = new MockHttpServletRequest("POST", "/api/v1/flights/3333/seats/hold");
            holdReq.setRemoteAddr("198.51.100.31");
            MockHttpServletResponse holdRes = new MockHttpServletResponse();
            filter.doFilterInternal(holdReq, holdRes, filterChain);
            assertThat(holdRes.getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest holdBlocked = new MockHttpServletRequest("POST", "/api/v1/flights/3333/seats/hold");
        holdBlocked.setRemoteAddr("198.51.100.31");
        MockHttpServletResponse holdBlockedRes = new MockHttpServletResponse();
        filter.doFilterInternal(holdBlocked, holdBlockedRes, filterChain);
        assertThat(holdBlockedRes.getStatus()).isEqualTo(429);
        assertThat(holdBlockedRes.getHeader("X-RateLimit-Limit")).isEqualTo("20");
    }

    @SuppressWarnings("unchecked")
    @Test
    void usesRedisLuaCounterWhenAvailableAndFallsBackLocallyWhenRedisThrows() throws Exception {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString()))
                .thenReturn(11L)
                .thenThrow(new RuntimeException("Redis timeout"));

        RateLimitFilter filter = new RateLimitFilter(redisTemplate);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req1.setRemoteAddr("203.0.113.40");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilterInternal(req1, res1, filterChain);
        assertThat(res1.getStatus()).isEqualTo(429);

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        req2.setRemoteAddr("203.0.113.40");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilterInternal(req2, res2, filterChain);
        assertThat(res2.getStatus()).isEqualTo(200);
        assertThat(res2.getHeader("X-RateLimit-Remaining")).isEqualTo("9");
    }

    @Test
    void ignoresSpoofedXForwardedForFromUntrustedPeerAndParsesRightmostUntrustedFromTrustedProxy() {
        RateLimitFilter filter = new RateLimitFilter();

        MockHttpServletRequest untrustedDirect = new MockHttpServletRequest();
        untrustedDirect.setRemoteAddr("203.0.113.50");
        untrustedDirect.addHeader("X-Forwarded-For", "198.51.100.99, 10.0.0.1");
        assertThat(filter.resolveClientIp(untrustedDirect)).isEqualTo("203.0.113.50");

        MockHttpServletRequest behindProxy = new MockHttpServletRequest();
        behindProxy.setRemoteAddr("10.0.0.1");
        behindProxy.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.77, 172.18.0.2");
        assertThat(filter.resolveClientIp(behindProxy)).isEqualTo("198.51.100.77");
        verifyNoInteractions(filterChain);
    }

    @ParameterizedTest
    @CsvSource({
            "127.0.0.1, true",
            "::1, true",
            "0:0:0:0:0:0:0:1, true",
            "10.244.0.15, true",
            "172.16.0.1, true",
            "172.31.255.254, true",
            "192.168.1.1, true",
            "172.15.0.1, false",
            "172.32.0.1, false",
            "8.8.8.8, false",
            "203.0.113.195, false",
            "'', false"
    })
    void verifiesTrustedProxyCidrBoundaries(String ip, boolean expected) {
        RateLimitFilter filter = new RateLimitFilter();
        assertThat(filter.isTrustedProxy(ip)).isEqualTo(expected);
        assertThat(filter.isTrustedProxy(null)).isFalse();
    }
}
