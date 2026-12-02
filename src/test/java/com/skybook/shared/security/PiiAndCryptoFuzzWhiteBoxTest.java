package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skybook.boardingpasses.application.BoardingPassSigner;
import com.skybook.boardingpasses.application.BoardingPassSigner.VerificationResult;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PiiAndCryptoFuzzWhiteBoxTest {

    private static final String KEY_A = "skybook-primary-crypto-test-key-minimum-32-bytes-2026";
    private static final String KEY_B = "skybook-rotated-alternate-test-key-minimum-32-bytes-2027";

    private PiiCryptoConverter converter;

    @BeforeEach
    void setUp() {
        PiiCryptoConverter.configureKeyMaterial(KEY_A);
        converter = new PiiCryptoConverter();
    }

    @Nested
    class PiiCryptoFuzzAndBoundaryTests {

        @Test
        void roundTrips50DeterministicUnicodeDocumentStringsWithUniqueRandomIvs() {
            Random rng = new Random(20261122L);
            String alphabet = "ABCDEFGHabcdefgh0123456789-çãéôü東京القاهرة";

            for (int i = 0; i < 50; i += 1) {
                int len = 1 + rng.nextInt(40);
                StringBuilder sb = new StringBuilder(len);
                for (int j = 0; j < len; j += 1) {
                    sb.append(alphabet.charAt(rng.nextInt(alphabet.length())));
                }
                String plaintext = sb.toString();

                String c1 = converter.convertToDatabaseColumn(plaintext);
                String c2 = converter.convertToDatabaseColumn(plaintext);

                assertThat(c1).startsWith("enc:v1:");
                assertThat(c2).startsWith("enc:v1:");
                assertThat(c1).isNotEqualTo(c2);
                assertThat(converter.convertToEntityAttribute(c1)).isEqualTo(plaintext);
                assertThat(converter.convertToEntityAttribute(c2)).isEqualTo(plaintext);
            }
        }

        @Test
        void handlesNullBlankAlreadyEncryptedLegacyTamperedAndWrongKeyCases() {
            assertThat(converter.convertToDatabaseColumn(null)).isNull();
            assertThat(converter.convertToDatabaseColumn("   ")).isEqualTo("   ");
            assertThat(converter.convertToDatabaseColumn("enc:v1:already-encrypted"))
                    .isEqualTo("enc:v1:already-encrypted");

            assertThat(converter.convertToEntityAttribute(null)).isNull();
            assertThat(converter.convertToEntityAttribute("")).isEmpty();
            assertThat(converter.convertToEntityAttribute("PLAINTEXT-PASSPORT")).isEqualTo("PLAINTEXT-PASSPORT");

            String encrypted = converter.convertToDatabaseColumn("PA-99887766");
            String tampered = encrypted.substring(0, encrypted.length() - 2) + "AA";
            assertThatThrownBy(() -> converter.convertToEntityAttribute(tampered))
                    .isInstanceOf(IllegalStateException.class);

            PiiCryptoConverter.configureKeyMaterial(KEY_B);
            assertThatThrownBy(() -> converter.convertToEntityAttribute(encrypted))
                    .isInstanceOf(IllegalStateException.class);
        }

        @ParameterizedTest
        @CsvSource(nullValues = "NULL", value = {
                "NULL, ''",
                "'', ''",
                "'   ', ''",
                "A, ****",
                "AB, ****",
                "ABCD, ****",
                "ABCDE, *BCDE",
                "BR9876543, *****6543"
        })
        void masksDocumentNumbersAcrossAllLengthBoundaries(String input, String expectedMask) {
            assertThat(PiiCryptoConverter.maskDocumentNumber(input)).isEqualTo(expectedMask);
        }
    }

    @Nested
    class JwtAndBoardingPassCryptoMatrixTests {

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {"   ", "not-a-jwt", "header.payload", "header.payload.sig.extra"})
        void jwtServiceRejectsMalformedTokensGracefully(String token) {
            JwtTokenService service = new JwtTokenService(new SecurityProperties(KEY_A, 3600, List.of("*")));
            assertThat(service.parseToken(token)).isEmpty();
        }

        @Test
        void jwtServiceRejectsTokensSignedWithDifferentKeyAndExpiredTokens() {
            JwtTokenService issuerA = new JwtTokenService(new SecurityProperties(KEY_A, 3600, List.of("*")));
            JwtTokenService verifierB = new JwtTokenService(new SecurityProperties(KEY_B, 3600, List.of("*")));
            JwtTokenService expiredIssuer = new JwtTokenService(new SecurityProperties(KEY_A, -60, List.of("*")));

            AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "pilot@skybook.io", "ADMIN");
            String tokenFromA = issuerA.generateToken(user);
            String expiredToken = expiredIssuer.generateToken(user);

            assertThat(issuerA.parseToken(tokenFromA)).contains(user);
            assertThat(verifierB.parseToken(tokenFromA)).isEmpty();
            assertThat(issuerA.parseToken(expiredToken)).isEmpty();
        }

        @ParameterizedTest
        @CsvSource({
                "1, SKYBOOK-V3",
                "1, INVALID",
                "2, WRONGC",
                "3, SB999",
                "4, JFK-LHR",
                "5, 99F",
                "6, BP-FORGED-99F"
        })
        void boardingPassSignerRejectsTamperingInEverySignedSegment(int segmentIndex, String replacement) {
            BoardingPassSigner signer = new BoardingPassSigner(new SecurityProperties(KEY_A, 3600, List.of("*")));
            String signed = signer.signPayload("SB429K", "SB 215", "DXB-LAX", "12A", "BP-SB429K-12A");

            VerificationResult valid = signer.verify(signed);
            assertThat(valid.valid()).isTrue();
            assertThat(valid.flightNumber()).isEqualTo("SB215");

            String[] parts = signed.split("\\|");
            assertThat(parts).hasSize(7);
            if (segmentIndex == 1) {
                parts[0] = replacement;
            } else {
                parts[segmentIndex - 1] = replacement;
            }
            String tampered = String.join("|", parts);

            assertThat(signer.verify(tampered).valid()).isFalse();
        }

        @Test
        void productionSecurityValidatorRejectsMissingShortOrPlaceholderSecretsAndAcceptsStrongSecret() {
            assertThatThrownBy(() -> new ProductionSecurityValidator(new SecurityProperties(null, 3600, List.of("*"))).validate())
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> new ProductionSecurityValidator(new SecurityProperties("   ", 3600, List.of("*"))).validate())
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> new ProductionSecurityValidator(new SecurityProperties("too-short-secret", 3600, List.of("*"))).validate())
                    .isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> new ProductionSecurityValidator(
                    new SecurityProperties("skybook-dev-super-secret-signing-key-change-me-in-production-2026", 3600, List.of("*"))
            ).validate()).isInstanceOf(IllegalStateException.class);

            new ProductionSecurityValidator(new SecurityProperties(KEY_A, 3600, List.of("https://skybook.io"))).validate();
        }
    }
}
