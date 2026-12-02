package com.skybook.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PiiCryptoConverterTest {

    private final PiiCryptoConverter converter = new PiiCryptoConverter();

    @Test
    void shouldEncryptWithRandomIvDecryptAndPreserveLegacyPlaintext() {
        PiiCryptoConverter.configureKeyMaterial("skybook-test-secret-key-with-more-than-32-bytes-length-2026");

        String encrypted1 = converter.convertToDatabaseColumn("BR9876543");
        String encrypted2 = converter.convertToDatabaseColumn("BR9876543");

        assertThat(encrypted1).startsWith("enc:v1:");
        assertThat(encrypted1).isNotEqualTo(encrypted2);
        assertThat(converter.convertToEntityAttribute(encrypted1)).isEqualTo("BR9876543");
        assertThat(converter.convertToEntityAttribute(encrypted2)).isEqualTo("BR9876543");
        assertThat(converter.convertToEntityAttribute("LEGACY123")).isEqualTo("LEGACY123");
        assertThat(PiiCryptoConverter.maskDocumentNumber("BR9876543")).isEqualTo("*****6543");
    }
}
