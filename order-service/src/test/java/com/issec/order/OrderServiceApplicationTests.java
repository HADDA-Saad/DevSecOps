package com.issec.order;

import com.issec.order.controller.OrderController;
import com.issec.order.service.OrderService;
import com.issec.order.security.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@Import(SecurityConfig.class)
class OrderServiceApplicationTests {
    @Autowired MockMvc mvc;
    @MockitoBean OrderService service;

    @Test
    void requeteAnonyme() throws Exception {
        mvc.perform(get("/api/inconnue")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "POST|/api/orders|customer|201|{\"productId\":1,\"quantity\":1}",
        "GET|/api/orders|customer|403|",
        "GET|/api/orders|admin|200|"
    })
    void autorisations(String method, String url, String role, int expected, String body) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), url)
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role)))
                .contentType("application/json").content(body == null ? "" : body))
                .andExpect(status().is(expected));
    }
}
