package com.skybook.boardingpasses.application;

import com.skybook.shared.security.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

@Component
public class BoardingPassSigner {

    private static final String FORMAT_VERSION = "SKYBOOK-V2";
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final byte[] signingSecret;

    public BoardingPassSigner(SecurityProperties securityProperties) {
        this.signingSecret = ("boarding-pass:" + securityProperties.jwtSecret())
                .getBytes(StandardCharsets.UTF_8);
    }

    public String signPayload(
            String bookingCode,
            String flightNumber,
            String route,
            String seatNumber,
            String passCode
    ) {
        String unsigned = String.join("|",
                FORMAT_VERSION,
                bookingCode,
                flightNumber.replace(" ", ""),
                route,
                seatNumber,
                passCode
        );
        return unsigned + "|" + computeSignature(unsigned);
    }

    public VerificationResult verify(String qrPayload) {
        if (qrPayload == null || qrPayload.isBlank()) {
            return VerificationResult.invalid();
        }
        String[] parts = qrPayload.trim().split("\\|");
        if (parts.length != 7 || !FORMAT_VERSION.equals(parts[0])) {
            return VerificationResult.invalid();
        }
        String unsigned = String.join("|", parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]);
        String expected = computeSignature(unsigned);
        boolean valid = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                parts[6].getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            return VerificationResult.invalid();
        }
        return new VerificationResult(true, parts[1], parts[2], parts[3], parts[4], parts[5]);
    }

    private String computeSignature(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingSecret, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 24);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed computing boarding pass HMAC", ex);
        }
    }

    public record VerificationResult(
            boolean valid,
            String bookingCode,
            String flightNumber,
            String route,
            String seatNumber,
            String passCode
    ) {
        public static VerificationResult invalid() {
            return new VerificationResult(false, null, null, null, null, null);
        }
    }
}
