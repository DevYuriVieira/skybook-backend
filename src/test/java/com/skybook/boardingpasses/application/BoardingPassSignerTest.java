package com.skybook.boardingpasses.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.skybook.shared.security.SecurityProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class BoardingPassSignerTest {

    private final BoardingPassSigner signer = new BoardingPassSigner(new SecurityProperties(
            "skybook-test-secret-key-with-more-than-32-bytes-length-2026",
            3600,
            List.of("http://localhost:5173")
    ));

    @Test
    void shouldSignAndVerifyValidQrPayloadAndRejectTamperedOrMalformedPayloads() {
        String signed = signer.signPayload("SB429K", "SB 215", "DXB-LAX", "12A", "BP-SB429K-12A");

        var validResult = signer.verify(signed);
        assertThat(validResult.valid()).isTrue();
        assertThat(validResult.bookingCode()).isEqualTo("SB429K");
        assertThat(validResult.flightNumber()).isEqualTo("SB215");
        assertThat(validResult.route()).isEqualTo("DXB-LAX");
        assertThat(validResult.seatNumber()).isEqualTo("12A");
        assertThat(validResult.passCode()).isEqualTo("BP-SB429K-12A");

        String tampered = signed.replace("|12A|", "|1A|");
        assertThat(signer.verify(tampered).valid()).isFalse();
        assertThat(signer.verify("SKYBOOK-V2|FAKE|SB215|DXB-LAX|1A|BP-1|deadbeef").valid()).isFalse();
        assertThat(signer.verify(null).valid()).isFalse();
        assertThat(signer.verify("   ").valid()).isFalse();
        assertThat(signer.verify("SKYBOOK-V2|SHORT").valid()).isFalse();
        assertThat(signer.verify("SKYBOOK-V1|SB429K|SB215|DXB-LAX|12A|BP-1|0000").valid()).isFalse();
    }
}
