package com.skybook.shared.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "skybook.security")
public record SecurityProperties(
        String jwtSecret,
        long jwtExpirationSeconds,
        List<String> corsAllowedOrigins
) {
}
