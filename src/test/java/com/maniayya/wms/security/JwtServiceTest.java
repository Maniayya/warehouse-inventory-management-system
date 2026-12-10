package com.maniayya.wms.security;

import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Token content, expiry and the "no weak secret" rule. */
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghij";

    private JwtService serviceWithExpiry(long minutes) {
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        return new JwtService(encoder, new SecurityProperties(SECRET, minutes, "admin", null));
    }

    private JwtDecoder decoder(String secret) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private User user(String name, Role role) {
        User user = new User();
        user.setUsername(name);
        user.setRole(role);
        return user;
    }

    @Test
    void tokenCarriesUsernameRoleAndExpiry() {
        String token = serviceWithExpiry(60).issue(user("maya", Role.MANAGER));

        Jwt jwt = decoder(SECRET).decode(token);

        assertThat(jwt.getSubject()).isEqualTo("maya");
        assertThat(jwt.getClaimAsString(JwtService.ROLE_CLAIM)).isEqualTo("MANAGER");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(60));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = serviceWithExpiry(60).issue(user("maya", Role.ADMIN));

        assertThatThrownBy(() -> decoder("another-secret-0123456789-abcdefghijkl").decode(token))
                .isInstanceOf(BadJwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        JwtClaimsSet claims = JwtClaimsSet.builder().subject("maya")
                .issuedAt(twoHoursAgo).expiresAt(twoHoursAgo.plus(Duration.ofMinutes(60))).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();

        assertThatThrownBy(() -> decoder(SECRET).decode(token)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = serviceWithExpiry(60).issue(user("maya", Role.OPERATOR));
        String[] parts = token.split("\\.");
        // swap the payload for one that claims ADMIN, keep the old signature
        String forged = new String(java.util.Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("OPERATOR", "ADMIN");
        String forgedToken = parts[0] + "."
                + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(forged.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        assertThatThrownBy(() -> decoder(SECRET).decode(forgedToken)).isInstanceOf(BadJwtException.class);
    }

    @Test
    void missingOrShortSecretStopsTheApp() {
        assertThatThrownBy(() -> new SecurityProperties(null, 60, "admin", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new SecurityProperties("too-short", 60, "admin", null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
