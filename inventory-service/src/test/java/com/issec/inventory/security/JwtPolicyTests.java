package com.issec.inventory.security;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import static org.assertj.core.api.Assertions.assertThat;

class JwtPolicyTests {
    private static final String SERVICE = "inventory-service";

    @Test
    void audienceObligatoire() {
        var validator = SecurityConfig.audienceValidator(SERVICE);
        var builder = Jwt.withTokenValue("test").header("alg", "RS256").subject("alice");
        assertThat(validator.validate(builder.build()).hasErrors()).isTrue();
        assertThat(validator.validate(builder.audience(List.of("other")).build()).hasErrors()).isTrue();
        assertThat(validator.validate(builder.audience(List.of(SERVICE)).build()).hasErrors()).isFalse();
    }

    @Test
    void seulesLesAutoritesDuServiceEtDuRealmSontLues() {
        var builder = Jwt.withTokenValue("test").header("alg", "RS256").subject("alice");
        assertThat(SecurityConfig.authorities(builder.build(), SERVICE)).isEmpty();
        var token = builder.claim("realm_access", Map.of("roles", List.of("customer")))
                .claim("resource_access", Map.of(SERVICE, Map.of("roles", List.of("lecture")),
                        "other", Map.of("roles", List.of("admin")))).build();
        assertThat(SecurityConfig.authorities(token, SERVICE)).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_customer", "ROLE_lecture");
    }
}
