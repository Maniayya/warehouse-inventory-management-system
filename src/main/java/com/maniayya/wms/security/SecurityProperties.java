package com.maniayya.wms.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.charset.StandardCharsets;

/**
 * Settings under "wms.security". The JWT secret has no default here, so the app refuses to
 * start without one (a guessable secret would let anyone forge tokens).
 *
 * @param jwtSecret         signs the tokens; at least 32 characters
 * @param jwtExpiryMinutes  how long a token stays valid
 * @param adminUsername     the first admin, created at startup if no user exists yet
 * @param adminPassword     its password; if empty, no admin is created
 */
@ConfigurationProperties("wms.security")
public record SecurityProperties(
        String jwtSecret,
        @DefaultValue("60") long jwtExpiryMinutes,
        @DefaultValue("admin") String adminUsername,
        String adminPassword
) {
    public SecurityProperties {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "wms.security.jwt-secret (env JWT_SECRET) must be set and at least 32 characters long");
        }
    }
}
