package com.issec.inventory;

import com.issec.inventory.controller.ProductController;
import com.issec.inventory.service.ProductService;
import com.issec.inventory.security.SecurityConfig;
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

@WebMvcTest(ProductController.class)
@Import(SecurityConfig.class)
class InventoryServiceApplicationTests {
    @Autowired MockMvc mvc;
    @MockitoBean ProductService service;

    @Test
    void requeteAnonyme() throws Exception {
        mvc.perform(get("/api/inconnue")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GET|/api/products/1/availability?quantity=1|stock-read|200|",
        "POST|/api/products/1/reserve|stock-read|403|{\"quantity\":1}",
        "POST|/api/products/1/reserve|stock-write|200|{\"quantity\":1}",
        "POST|/api/products|customer|403|{}",
        "POST|/api/products|admin|201|{\"name\":\"Test\",\"price\":1,\"quantity\":1}"
    })
    void autorisations(String method, String url, String role, int expected, String body) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), url)
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role)))
                .contentType("application/json").content(body == null ? "" : body))
                .andExpect(status().is(expected));
    }
}
