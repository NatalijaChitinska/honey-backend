package com.honey.shop.exception;

import com.honey.shop.config.CorsConfig;
import com.honey.shop.config.SecurityConfig;
import com.honey.shop.controller.OrderController;
import com.honey.shop.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, CorsConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = {"app.security.admin.username=admin", "app.security.admin.password=test-secret"})
class ApiErrorHandlingTest {

    @Autowired MockMvc mvc;
    @MockitoBean OrderService orderService;

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed or unreadable request body"));
    }

    @Test
    void tooLongOrderNotesIs400() throws Exception {
        String body = "{\"customerName\":\"A\",\"customerEmail\":\"a@b.com\",\"shippingAddress\":\"x\","
                + "\"city\":\"y\",\"customerPhone\":\"070123456\",\"notes\":\"" + "n".repeat(1001) + "\","
                + "\"items\":[{\"productId\":1,\"quantity\":1}]}";
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[?(@ =~ /notes: .*/)]").exists());
    }

    @Test
    void orderNotesAtLimitPassNotesValidation() throws Exception {
        String body = "{\"customerName\":\"A\",\"customerEmail\":\"a@b.com\",\"shippingAddress\":\"x\","
                + "\"city\":\"y\",\"customerPhone\":\"070123456\",\"notes\":\"" + "n".repeat(1000) + "\","
                + "\"items\":[{\"productId\":1,\"quantity\":1}]}";
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(content().string(not(containsString("notes:"))));
    }

    @Test
    void wrongMethodIs405WithAllowHeader() throws Exception {
        mvc.perform(delete("/api/orders/1").with(httpBasic("admin", "test-secret")))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"));
    }

    @Test
    void unsupportedMediaTypeIs415() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void nonPositivePathVariableIs400() throws Exception {
        mvc.perform(get("/api/orders/0").with(httpBasic("admin", "test-secret")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Order ID must be positive"));
    }

    @Test
    void nonNumericPathVariableIs400() throws Exception {
        mvc.perform(get("/api/orders/abc").with(httpBasic("admin", "test-secret")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownRouteIs404() throws Exception {
        mvc.perform(get("/api/nope").with(httpBasic("admin", "test-secret")))
                .andExpect(status().isNotFound());
    }

    @Test
    void unexpectedErrorIs500WithoutLeakingDetails() throws Exception {
        when(orderService.findAll()).thenThrow(new IllegalStateException("secret internal detail"));
        mvc.perform(get("/api/orders").with(httpBasic("admin", "test-secret")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }
}
