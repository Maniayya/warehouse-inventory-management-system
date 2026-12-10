package com.maniayya.wms.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Who may call what, in one place.
 *
 *   public     login, Swagger, health
 *   ADMIN      /users, CSV uploads, and creating / changing / deleting warehouses, locations and products
 *   MANAGER    approve and reject adjustments, reports and low-stock alerts
 *   OPERATOR   every other change: receive, putaway, transfer, allocate, pick, ship, request adjustments
 *   any role   all other GET requests
 *
 * ADMIN includes MANAGER and MANAGER includes OPERATOR (role hierarchy below).
 */
@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String API = "/api/v1";
    private static final HttpMethod[] WRITES = {HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE};

    private final SecurityProperties properties;

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, RestSecurityErrors errors) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)            // no cookies, so nothing for CSRF to abuse
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(errors).accessDeniedHandler(errors))
                .oauth2ResourceServer(o -> o
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(errors)
                        .accessDeniedHandler(errors))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.POST, API + "/auth/login").permitAll();
                    auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll();
                    auth.requestMatchers("/actuator/health/**").permitAll();

                    auth.requestMatchers(API + "/users/**").hasRole("ADMIN");
                    auth.requestMatchers(API + "/reports/**").hasRole("MANAGER");
                    // a CSV upload creates products, so it needs the same role as creating one
                    auth.requestMatchers(HttpMethod.POST, API + "/uploads/**").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.POST, API + "/adjustments/*/approve", API + "/adjustments/*/reject")
                            .hasRole("MANAGER");
                    for (HttpMethod method : WRITES) {
                        auth.requestMatchers(method, API + "/warehouses/**", API + "/products/**").hasRole("ADMIN");
                    }
                    for (HttpMethod method : WRITES) {
                        auth.requestMatchers(method, API + "/**").hasRole("OPERATOR");
                    }
                    auth.anyRequest().authenticated();
                });
        return http.build();
    }

    /** The role claim "MANAGER" becomes the authority ROLE_MANAGER. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(JwtService.ROLE_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    @Bean
    RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_MANAGER\nROLE_MANAGER > ROLE_OPERATOR");
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey()));
    }

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(secretKey()).macAlgorithm(MacAlgorithm.HS256).build();
    }

    private SecretKey secretKey() {
        return new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }
}
