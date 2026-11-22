package com.issec.payment;

import com.issec.payment.controller.PaymentController;
import com.issec.payment.service.PaymentService;
import com.issec.payment.security.SecurityConfig;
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

@WebMvcTest(PaymentController.class)
@Import(SecurityConfig.class)
class PaymentServiceApplicationTests {
    @Autowired MockMvc mvc;
    @MockitoBean PaymentService service;

    @Test
    void requeteAnonyme() throws Exception {
        mvc.perform(get("/api/inconnue")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "POST|/api/payments|payment-create|201|{\"orderId\":1,\"amount\":10}",
        "POST|/api/payments|customer|403|{}",
        "GET|/api/payments/1|payment-read|200|"
    })
    void autorisations(String method, String url, String role, int expected, String body) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), url)
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role)))
                .contentType("application/json").content(body == null ? "" : body))
                .andExpect(status().is(expected));
    }
}
