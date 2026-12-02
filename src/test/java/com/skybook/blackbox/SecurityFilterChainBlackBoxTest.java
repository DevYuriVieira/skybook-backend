package com.skybook.blackbox;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.currency.application.FxRateService;
import com.skybook.currency.presentation.CurrencyController;
import com.skybook.shared.exception.GlobalExceptionHandler;
import com.skybook.shared.presentation.HealthController;
import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.IdempotencyFilter;
import com.skybook.shared.security.JwtAuthenticationFilter;
import com.skybook.shared.security.JwtTokenService;
import com.skybook.shared.security.RateLimitFilter;
import com.skybook.shared.security.SecurityConfig;
import com.skybook.shared.security.SecurityProperties;
import com.skybook.shared.security.TraceCorrelationFilter;
import com.skybook.users.application.UserProfileService;
import com.skybook.users.domain.UserAccount;
import com.skybook.users.domain.UserRole;
import com.skybook.users.presentation.UserController;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {HealthController.class, CurrencyController.class, UserController.class})
@Import({
        SecurityConfig.class,
        TraceCorrelationFilter.class,
        RateLimitFilter.class,
        JwtAuthenticationFilter.class,
        IdempotencyFilter.class,
        JwtTokenService.class,
        GlobalExceptionHandler.class
})
@EnableConfigurationProperties(SecurityProperties.class)
@TestPropertySource(properties = {
        "skybook.security.jwt-secret=skybook-slice-test-secret-signing-key-2026-min-32-bytes",
        "skybook.security.jwt-expiration-seconds=3600",
        "skybook.security.cors-allowed-origins=http://localhost:5173"
})
class SecurityFilterChainBlackBoxTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockitoBean
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean
    private FxRateService fxRateService;

    @MockitoBean
    private UserProfileService userProfileService;

    @Test
    void permitsHealthAndCurrencyAnonymouslyWithSecurityHeadersAndTracePropagation() throws Exception {
        when(fxRateService.getRatesFromUsd()).thenReturn(Map.of("USD", BigDecimal.ONE, "BRL", new BigDecimal("5.15")));

        mockMvc.perform(get("/api/v1/health/live")
                        .header("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Trace-Id", "0af7651916cd43dd8448eb211c80319c"))
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/currencies/rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseCurrency").value("USD"));
    }

    @Test
    void rejectsAnonymousProfileAndAuthenticatesValidJwtThroughFilterChain() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isForbidden());

        UUID uid = UUID.fromString("12121212-1212-1212-1212-121212121212");
        String jwt = jwtTokenService.generateToken(new AuthenticatedUser(uid, "vip@skybook.io", "CUSTOMER"));
        when(userProfileService.getProfile(uid)).thenReturn(new UserAccount(
                uid, "vip@skybook.io", "hash", "Yuri Vieira", "+552199999999",
                UserRole.CUSTOMER, true, Instant.now(), Instant.now()
        ));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("vip@skybook.io"))
                .andExpect(jsonPath("$.fullName").value("Yuri Vieira"));
    }
}
