package com.issec.order.security;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;

public class InventoryCredentials {
    @Bean
    RequestInterceptor accessToken(OAuth2AuthorizedClientManager manager) {
        return ServiceCredentials.bearer(manager, "order-to-inventory");
    }
}
