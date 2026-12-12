package com.honey.shop.config;

import com.honey.shop.controller.OrderController;
import com.honey.shop.exception.GlobalExceptionHandler;
import com.honey.shop.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.security.admin.username=admin",
        "app.security.admin.password=test-secret",
        "app.cors.allowed-origins=https://shop.example.com"
})
class OrderSecurityTest {

    @Autowired MockMvc mvc;
    @MockitoBean OrderService orderService;

    @Test
    void anonymousCannotListOrders() throws Exception {
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotReadSingleOrder() throws Exception {
        mvc.perform(get("/api/orders/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordRejected() throws Exception {
        mvc.perform(get("/api/orders").with(httpBasic("admin", "nope"))).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanListOrders() throws Exception {
        when(orderService.findAll()).thenReturn(List.of());
        mvc.perform(get("/api/orders").with(httpBasic("admin", "test-secret"))).andExpect(status().isOk());
    }

    @Test
    void anonymousCanReachCreateOrderEndpoint() throws Exception {
        // Empty body fails validation (400), which proves security let the request through (not 401/403)
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void preflightFromAllowedOriginSucceedsWithoutAuth() throws Exception {
        mvc.perform(options("/api/orders")
                        .header("Origin", "https://shop.example.com")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Content-Type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "https://shop.example.com"));
    }
}
