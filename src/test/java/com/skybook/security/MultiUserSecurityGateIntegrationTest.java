package com.skybook.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.shared.security.JwtTokenService;
import com.skybook.support.TestDataSeeder;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MultiUserSecurityGateIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private static final AtomicInteger CLIENT_IP_SEQ = new AtomicInteger(100);

    private String tokenOwnerA;
    private String tokenIntruderB;
    private String tokenAdmin;
    private String reservationAId;

    @BeforeEach
    void setUp() throws Exception {
        TestDataSeeder.clearRedisTestKeys(redisTemplate);
        TestDataSeeder.resetAndSeedCatalog(jdbcTemplate);

        String regA = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "198.51.100." + CLIENT_IP_SEQ.incrementAndGet())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"owner.a@skybook.io\",\"password\":\"Password123!\",\"fullName\":\"Owner Alpha\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tokenOwnerA = "Bearer " + jsonMapper.readTree(regA).get("accessToken").asString();

        String regB = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", "198.51.100." + CLIENT_IP_SEQ.incrementAndGet())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"intruder.b@skybook.io\",\"password\":\"Password123!\",\"fullName\":\"Intruder Beta\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tokenIntruderB = "Bearer " + jsonMapper.readTree(regB).get("accessToken").asString();

        UUID adminId = UUID.fromString("99999999-9999-9999-9999-999999999901");
        jdbcTemplate.update(
                "INSERT INTO users (id, email, password_hash, full_name, role, enabled, created_at, updated_at) VALUES (?, ?, ?, ?, 'ADMIN', true, ?, ?)",
                adminId, "admin.gate@skybook.io", "hash", "Skybook Admin", Timestamp.from(Instant.now()), Timestamp.from(Instant.now())
        );
        tokenAdmin = "Bearer " + jwtTokenService.generateToken(new AuthenticatedUser(adminId, "admin.gate@skybook.io", "ADMIN"));

        String resJson = mockMvc.perform(post("/api/v1/reservations")
                        .header(HttpHeaders.AUTHORIZATION, tokenOwnerA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "flightId": "33333333-3333-3333-3333-333333333301",
                                  "passengers": [
                                    {
                                      "seatNumber": "12A",
                                      "fullName": "Owner Alpha",
                                      "documentNumber": "US556677",
                                      "birthDate": "1990-01-15",
                                      "nationality": "USA"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        reservationAId = jsonMapper.readTree(resJson).get("id").asString();
    }

    @AfterEach
    void tearDown() {
        TestDataSeeder.clearRedisTestKeys(redisTemplate);
    }

    @Test
    void rejectsAnonymousRequestsToAllProtectedEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reservations")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/boarding-passes")).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/payments")
                        .header("Idempotency-Key", "anon-pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":\"" + reservationAId + "\",\"paymentMethodToken\":\"tok\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", TestDataSeeder.FLIGHT_DXB_LAX_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"1A\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void enforcesAntiIdorCloaking404ForOtherTravelersAndAllowsOwnerAndAdmin() throws Exception {
        // Intruder B gets 404 cloaking on GET, cancel, payment, and boarding passes of Owner A
        mockMvc.perform(get("/api/v1/reservations/{id}", reservationAId)
                        .header(HttpHeaders.AUTHORIZATION, tokenIntruderB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/reservations/{id}/cancel", reservationAId)
                        .header(HttpHeaders.AUTHORIZATION, tokenIntruderB))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/boarding-passes/reservation/{id}", reservationAId)
                        .header(HttpHeaders.AUTHORIZATION, tokenIntruderB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, tokenIntruderB)
                        .header("Idempotency-Key", "idor-pay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":\"" + reservationAId + "\",\"paymentMethodToken\":\"tok\",\"simulateFailure\":false}"))
                .andExpect(status().isNotFound());

        // Owner A and Admin can both access reservation A
        mockMvc.perform(get("/api/v1/reservations/{id}", reservationAId)
                        .header(HttpHeaders.AUTHORIZATION, tokenOwnerA))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(jsonPath("$.id").value(reservationAId));

        mockMvc.perform(get("/api/v1/reservations/{id}", reservationAId)
                        .header(HttpHeaders.AUTHORIZATION, tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationAId));
    }

    @Test
    void rejectsForgedOrMalformedJwtTokens() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer forged.jwt.payload"))
                .andExpect(status().isForbidden());
    }
}
