package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

class TraceCorrelationAndJwtFilterWhiteBoxTest {

    @AfterEach
    void cleanContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void traceFilterExtractsW3cTraceparentSetsHeaderAndCleansMdcInFinally() throws Exception {
        TraceCorrelationFilter filter = new TraceCorrelationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/flights");
        request.addHeader("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<String> observedMdc = new AtomicReference<>();
        FilterChain chain = mock(FilterChain.class);
        doAnswer(inv -> {
            observedMdc.set(MDC.get(TraceCorrelationFilter.MDC_TRACE_ID));
            return null;
        }).when(chain).doFilter(request, response);

        filter.doFilterInternal(request, response, chain);

        assertThat(observedMdc.get()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(response.getHeader("X-Trace-Id")).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(MDC.get(TraceCorrelationFilter.MDC_TRACE_ID)).isNull();
    }

    @Test
    void traceFilterGeneratesHexTraceIdOnMalformedHeaderAndCleansMdcOnException() throws Exception {
        TraceCorrelationFilter filter = new TraceCorrelationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/flights");
        request.addHeader("traceparent", "invalid-trace-header");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain chain = mock(FilterChain.class);
        doThrow(new ServletException("Downstream failure")).when(chain).doFilter(request, response);

        assertThatThrownBy(() -> filter.doFilterInternal(request, response, chain))
                .isInstanceOf(ServletException.class);

        assertThat(response.getHeader("X-Trace-Id")).matches("^[0-9a-f]{32}$");
        assertThat(MDC.get(TraceCorrelationFilter.MDC_TRACE_ID)).isNull();
    }

    @Test
    void jwtFilterPopulatesSecurityContextOnValidTokenAndSkipsInvalidToken() throws Exception {
        JwtTokenService jwtTokenService = new JwtTokenService(new SecurityProperties(
                "skybook-whitebox-test-secret-key-min-32-bytes-long-2026",
                3600,
                List.of("http://localhost:5173")
        ));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtTokenService);
        FilterChain chain = mock(FilterChain.class);

        UUID userId = UUID.randomUUID();
        String token = jwtTokenService.generateToken(new AuthenticatedUser(userId, "pilot@skybook.io", "ADMIN"));

        MockHttpServletRequest validReq = new MockHttpServletRequest();
        validReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        filter.doFilterInternal(validReq, new MockHttpServletResponse(), chain);

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getPrincipal()).isEqualTo(new AuthenticatedUser(userId, "pilot@skybook.io", "ADMIN"));
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");

        SecurityContextHolder.clearContext();

        MockHttpServletRequest invalidReq = new MockHttpServletRequest();
        invalidReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token");
        filter.doFilterInternal(invalidReq, new MockHttpServletResponse(), chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
