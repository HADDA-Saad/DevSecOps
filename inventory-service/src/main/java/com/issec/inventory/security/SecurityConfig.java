package com.issec.inventory.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    private static final Logger audit = LoggerFactory.getLogger(SecurityConfig.class);
    private static final Set<String> AUDIT_ROUTES = Set.of(
            "/api/products",
            "/api/products/{id}",
            "/api/products/{id}/availability",
            "/api/products/{id}/reserve",
            "/api/products/{id}/release");

    @Bean
    JwtDecoder jwtDecoder(@Value("${security.jwt.jwk-set-uri}") String keys,
                          @Value("${security.jwt.issuer}") String issuer,
                          @Value("${security.jwt.audience}") String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(keys).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
                audienceValidator(audience),
                new JwtClaimValidator<String>("sub", subject -> subject != null && !subject.isBlank()),
                new JwtClaimValidator<java.time.Instant>("exp", java.util.Objects::nonNull)));
        return decoder;
    }

    static JwtClaimValidator<List<String>> audienceValidator(String expected) {
        return new JwtClaimValidator<>("aud", values -> values != null && values.contains(expected));
    }

    static Collection<GrantedAuthority> authorities(Jwt jwt, String audience) {
        Set<GrantedAuthority> result = new HashSet<>();
        addRoles(result, jwt.getClaims().get("realm_access"));
        if (jwt.getClaims().get("resource_access") instanceof Map<?, ?> resources) {
            addRoles(result, resources.get(audience));
        }
        return result;
    }

    private static void addRoles(Set<GrantedAuthority> result, Object access) {
        if (access instanceof Map<?, ?> map && map.get("roles") instanceof List<?> roles) {
            for (Object role : roles) {
                if (role instanceof String name) {
                    result.add(new SimpleGrantedAuthority("ROLE_" + name));
                }
            }
        }
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, @Value("${security.jwt.audience}") String audience) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> authorities(jwt, audience));
        return http.csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/products", "/api/products/{id}").hasAnyRole("admin", "customer", "stock-read")
                .requestMatchers(HttpMethod.GET, "/api/products/{id}/availability").hasAnyRole("stock-read", "admin")
                .requestMatchers(HttpMethod.POST, "/api/products/{id}/reserve", "/api/products/{id}/release").hasAnyRole("stock-write")
                .requestMatchers(HttpMethod.POST, "/api/products").hasAnyRole("admin")
                .anyRequest().denyAll())
            .oauth2ResourceServer(oauth -> oauth
                .jwt(j -> j.jwtAuthenticationConverter(converter))
                .authenticationEntryPoint((req, res, ex) -> error(req, res, 401))
                .accessDeniedHandler((req, res, ex) -> error(req, res, 403)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req, res, ex) -> error(req, res, 401))
                .accessDeniedHandler((req, res, ex) -> error(req, res, 403)))
            .build();
    }

    private static void error(HttpServletRequest req, HttpServletResponse res, int status) throws IOException {
        String requestId = UUID.randomUUID().toString();
        String route = req.getRequestURI().replaceAll("/-?[0-9]+(?=/|$)", "/{id}");
        String subject = "unknown";
        if (status == 403 && SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            subject = jwt.getToken().getSubject().replaceAll("[^A-Za-z0-9_-]", "_");
        }
        audit.info("access_denied requestId={} method={} route={} status={} reason={} subject={}",
                requestId, req.getMethod(), AUDIT_ROUTES.contains(route) ? route : "unmatched", status,
                status == 401 ? "authentication_required" : "authorization_denied", subject);
        res.setHeader("X-Request-ID", requestId);
        String title = status == 401 ? "Authentification requise" : "Accès refusé";
        if (status == 401) {
            res.setHeader("WWW-Authenticate", "Bearer");
        }
        res.setStatus(status);
        res.setCharacterEncoding("UTF-8");
        res.setContentType("application/problem+json");
        res.getWriter().printf("{\"type\":\"about:blank\",\"title\":\"%s\",\"status\":%d,\"detail\":\"%s\"}", title, status, title);
    }
}
