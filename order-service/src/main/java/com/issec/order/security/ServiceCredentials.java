package com.issec.order.security;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.*;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.server.ResponseStatusException;

@Configuration
public class ServiceCredentials {
    @Bean
    OAuth2AuthorizedClientManager clientManager(ClientRegistrationRepository registrations,
                                               OAuth2AuthorizedClientService clients) {
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
        return manager;
    }

    static RequestInterceptor bearer(OAuth2AuthorizedClientManager manager, String registration) {
        var request = OAuth2AuthorizeRequest.withClientRegistrationId(registration).principal("order-service").build();
        return template -> {
            try {
                var client = manager.authorize(request);
                if (client == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Identité du service indisponible");
                }
                template.header("Authorization", "Bearer " + client.getAccessToken().getTokenValue());
            } catch (OAuth2AuthorizationException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Échec de l’authentification interservices");
            }
        };
    }
}
