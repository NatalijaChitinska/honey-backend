package com.honey.shop.service;

import com.honey.shop.domain.Category;
import com.honey.shop.domain.Order;
import com.honey.shop.domain.Product;
import com.honey.shop.dto.request.CreateOrderRequest;
import com.honey.shop.dto.request.OrderItemRequest;
import com.honey.shop.mapper.OrderMapper;
import com.honey.shop.repository.OrderRepository;
import com.honey.shop.repository.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailEscapingTest {

    @Mock OrderRepository orderRepository;
    @Mock ProductRepository productRepository;
    @Mock OrderMapper orderMapper;
    @Mock EmailService emailService;
    @Mock ApplicationEventPublisher publisher;

    @BeforeEach
    void startSync() { TransactionSynchronizationManager.initSynchronization(); }

    @AfterEach
    void clearSync() { TransactionSynchronizationManager.clearSynchronization(); }

    @Test
    void renderTemplateIsSinglePass() {
        // A value containing another placeholder must NOT be substituted again
        String out = EmailService.renderTemplate("A={{a}} B={{b}} C={{c}}",
                Map.of("a", "{{b}}", "b", "bee"));
        assertEquals("A={{b}} B=bee C={{c}}", out);
    }

    @Test
    void renderTemplateHandlesRegexSpecialCharsInValues() {
        assertEquals("x=$1\\n", EmailService.renderTemplate("x={{v}}", Map.of("v", "$1\\n")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void customerSuppliedFieldsAreHtmlEscapedInReceipt() {
        OrderService service = new OrderService(orderRepository, productRepository, orderMapper, emailService, publisher);

        Product product = Product.builder().id(1L).name("Honey <b>950g</b>").price(new BigDecimal("600"))
                .stock(10).active(true).category(new Category()).build();
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getId() == null) o.setId(7L);
            return o;
        });
        when(productRepository.findById(1L)).thenReturn(java.util.Optional.of(product));
        when(productRepository.decrementStockIfEnough(1L, 1)).thenReturn(1);

        CreateOrderRequest request = CreateOrderRequest.builder()
                .customerName("<script>alert(1)</script>")
                .customerEmail("a@b.com")
                .shippingAddress("Main \"St\" <img src=x>")
                .city("Skopje")
                .customerPhone("070123456")
                .notes("<a href=\"http://evil\">click</a>")
                .items(List.of(OrderItemRequest.builder().productId(1L).quantity(1).build()))
                .build();

        service.create(request);

        // Receipt is only dispatched after commit
        verifyNoInteractions(emailService);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        verify(emailService).sendHtmlEmail(captor.capture(), any(), eq("a@b.com"));
        Map<String, String> content = captor.getValue();

        content.forEach((k, v) -> {
            assertFalse(v.contains("<script"), k + " contains raw <script>");
            assertFalse(v.contains("<img"), k + " contains raw <img>");
            assertFalse(v.contains("<a href"), k + " contains raw <a>");
        });
        assertTrue(content.get("name").contains("&lt;script&gt;"));
        assertTrue(content.get("order").contains("Honey &lt;b&gt;950g&lt;/b&gt;"));
        assertTrue(content.get("order").contains("x 1")); // our own markup/format is intact
        assertTrue(content.get("notes").contains("&lt;a href=&quot;http://evil&quot;&gt;"));
    }
}
