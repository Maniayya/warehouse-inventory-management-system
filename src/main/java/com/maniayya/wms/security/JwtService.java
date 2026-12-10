package com.maniayya.wms.security;

import com.maniayya.wms.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/** Creates signed tokens. Checking them on each request is done by Spring Security (SecurityConfig). */
@Service
@RequiredArgsConstructor
public class JwtService {

    /** Name of the claim that carries the role. */
    public static final String ROLE_CLAIM = "role";

    private final JwtEncoder encoder;
    private final SecurityProperties properties;

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getUsername())
                .claim(ROLE_CLAIM, user.getRole().name())
                .issuedAt(now)
                .expiresAt(now.plus(lifetime()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Duration lifetime() {
        return Duration.ofMinutes(properties.jwtExpiryMinutes());
    }
}
