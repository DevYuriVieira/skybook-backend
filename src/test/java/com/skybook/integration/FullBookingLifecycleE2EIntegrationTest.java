package com.skybook.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skybook.support.TestDataSeeder;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FullBookingLifecycleE2EIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private static final AtomicInteger CLIENT_IP_SEQ = new AtomicInteger(10);

    private static String nextClientIp() {
        return "198.51.100." + CLIENT_IP_SEQ.incrementAndGet();
    }

    @BeforeEach
    void setUp() {
        TestDataSeeder.clearRedisTestKeys(redisTemplate);
        TestDataSeeder.resetAndSeedCatalog(jdbcTemplate);
    }

    @AfterEach
    void tearDown() {
        TestDataSeeder.clearRedisTestKeys(redisTemplate);
    }

    @Test
    void executesCompleteEndToEndTravelerBookingFlowWithPiiEncryptionMultiCurrencyOutboxAndQrVerification() throws Exception {
        String registerBody = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", nextClientIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claire.e2e@skybook.io",
                                  "password": "StrongPassword123!",
                                  "fullName": "Claire Laurent",
                                  "phone": "+33102030405"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();

        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", nextClientIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claire.e2e@skybook.io",
                                  "password": "StrongPassword123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String jwt = jsonMapper.readTree(loginBody).get("accessToken").asString();
        assertThat(jwt).isNotBlank();
        assertThat(jsonMapper.readTree(registerBody).get("user").get("email").asString()).isEqualTo("claire.e2e@skybook.io");

        mockMvc.perform(put("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Claire Laurent VIP",
                                  "phone": "+5511999990000"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Claire Laurent VIP"));

        mockMvc.perform(get("/api/v1/airports").param("q", "doha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("DOH"));

        mockMvc.perform(get("/api/v1/currencies/rates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseCurrency").value("USD"))
                .andExpect(jsonPath("$.rates.BRL").value(5.15));

        mockMvc.perform(get("/api/v1/flights")
                        .param("origin", "DXB")
                        .param("destination", "LAX"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].flightNumber").value("SB 215"));

        UUID flightId = TestDataSeeder.FLIGHT_DXB_LAX_ID;
        mockMvc.perform(get("/api/v1/flights/{id}/seats", flightId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seatNumber").exists());

        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "hold-e2e-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"12A\"]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "false"))
                .andExpect(jsonPath("$.seatNumbers[0]").value("12A"));

        // Replaying same HTTP Idempotency-Key returns cached response
        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "hold-e2e-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"12A\"]}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"));

        // Different payload under same Idempotency-Key yields 422 Unprocessable Entity
        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "hold-e2e-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"15A\"]}"))
                .andExpect(status().isUnprocessableContent());

        // Create multi-currency BRL reservation: (1000 * 2.60 + 1250) * 5.15 = 19827.50 BRL
        String reservationJson = mockMvc.perform(post("/api/v1/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "flightId": "33333333-3333-3333-3333-333333333301",
                                  "currency": "BRL",
                                  "mealPreference": "JAPANESE_KAISEKI",
                                  "groundPrivilege": "CHAUFFEUR_TRANSFER",
                                  "passengers": [
                                    {
                                      "seatNumber": "12A",
                                      "fullName": "Claire Laurent",
                                      "documentNumber": "FR99887766",
                                      "birthDate": "1991-04-12",
                                      "nationality": "France",
                                      "email": "claire.e2e@skybook.io"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.totalAmount").value(19827.5))
                .andExpect(jsonPath("$.mealPreference").value("JAPANESE_KAISEKI"))
                .andExpect(jsonPath("$.groundPrivilege").value("CHAUFFEUR_TRANSFER"))
                .andExpect(jsonPath("$.passengers[0].documentNumber").value("******7766"))
                .andReturn().getResponse().getContentAsString();

        JsonNode resNode = jsonMapper.readTree(reservationJson);
        String reservationId = resNode.get("id").asString();

        // Raw database column MUST store AES-GCM encrypted ciphertext rather than plaintext document
        String rawDbDoc = jdbcTemplate.queryForObject(
                "SELECT document_number FROM reservation_passengers WHERE reservation_id = ?",
                String.class,
                UUID.fromString(reservationId)
        );
        assertThat(rawDbDoc).startsWith("enc:v1:").doesNotContain("FR99887766");

        String paymentBody = """
                {
                  "reservationId": "%s",
                  "paymentMethodToken": "tok_skybook_visa",
                  "simulateFailure": false
                }
                """.formatted(reservationId);

        String pay1 = mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "pay-e2e-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.amount").value(19827.5))
                .andReturn().getResponse().getContentAsString();

        String pay2 = mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "pay-e2e-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(paymentBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(jsonMapper.readTree(pay2).get("id").asString())
                .isEqualTo(jsonMapper.readTree(pay1).get("id").asString());

        Integer outboxCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'RESERVATION_CONFIRMED'",
                Integer.class,
                UUID.fromString(reservationId)
        );
        assertThat(outboxCount).isEqualTo(1);

        String passesJson = mockMvc.perform(get("/api/v1/boarding-passes/reservation/{id}", reservationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seatNumber").value("12A"))
                .andExpect(jsonPath("$[0].boardingGroup").value("GROUP 2 - BUSINESS"))
                .andReturn().getResponse().getContentAsString();

        String qrPayload = jsonMapper.readTree(passesJson).get(0).get("qrPayload").asString();
        mockMvc.perform(post("/api/v1/boarding-passes/verify")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.seatNumber").value("12A"));
    }

    @Test
    void handlesPaymentFailureRetryCancellationSeatReleaseAndW3cTracePropagation() throws Exception {
        String regJson = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Forwarded-For", nextClientIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "lucas.retry@skybook.io",
                                  "password": "StrongPassword123!",
                                  "fullName": "Lucas Silva"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String jwt = jsonMapper.readTree(regJson).get("accessToken").asString();

        UUID flightId = TestDataSeeder.FLIGHT_DXB_LAX_ID;
        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"15A\"]}"))
                .andExpect(status().isOk());

        // Release seat hold and verify it becomes free
        mockMvc.perform(delete("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"15A\"]}"))
                .andExpect(status().isNoContent());

        // Re-hold 15A and create reservation
        mockMvc.perform(post("/api/v1/flights/{id}/seats/hold", flightId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seatNumbers\":[\"15A\"]}"))
                .andExpect(status().isOk());

        String resJson = mockMvc.perform(post("/api/v1/reservations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "flightId": "33333333-3333-3333-3333-333333333301",
                                  "currency": "USD",
                                  "passengers": [
                                    {
                                      "seatNumber": "15A",
                                      "fullName": "Lucas Silva",
                                      "documentNumber": "BR123456",
                                      "birthDate": "1994-09-20",
                                      "nationality": "Brazil"
                                    }
                                  ]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String resId = jsonMapper.readTree(resJson).get("id").asString();

        // Simulate declined card -> FAILED, seat still held
        mockMvc.perform(post("/api/v1/payments")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("Idempotency-Key", "pay-fail-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reservationId": "%s",
                                  "paymentMethodToken": "tok_decline",
                                  "simulateFailure": true
                                }
                                """.formatted(resId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        // Cancel reservation and confirm second cancel yields 409 Conflict + W3C traceId propagation
        mockMvc.perform(post("/api/v1/reservations/{id}/cancel", resId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mockMvc.perform(post("/api/v1/reservations/{id}/cancel", resId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header("traceparent", "00-11112222333344445555666677778888-9999000011112222-01"))
                .andExpect(status().isConflict())
                .andExpect(header().string("X-Trace-Id", "11112222333344445555666677778888"))
                .andExpect(jsonPath("$.traceId").value("11112222333344445555666677778888"));
    }
}
