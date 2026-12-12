package com.honey.shop.service;

import com.honey.shop.domain.Order;
import com.honey.shop.domain.OrderCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the admin "new order" email only after the order transaction has committed.
 * The body is built here (synchronously, on already-loaded data); the SMTP call itself is async.
 */
@Component
@RequiredArgsConstructor
public class OrderNotificationListener {

    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderCreated(OrderCreatedEvent event) {
        Order order = event.getOrder();

        String products = order.getOrderItems().stream()
                .map(item -> item.getProduct().getName() + " x " + item.getQuantity())
                .reduce((a, b) -> a + ", " + b)
                .orElse("No items");

        String body = String.format(
                "Здраво Админ,\n\nНаправена е нова нарачка\n\n" +
                        "Order ID: %d\n" +
                        "Име: %s\n" +
                        "Тел: %s\n" +
                        "Производи: %s\n\n" +
                        "Ве молиме проверете го админ панелот за да ја обработите оваа нарачка.",
                order.getId(), order.getCustomerName(), order.getCustomerPhone(), products);

        emailService.sendAdminNotification("Нова нарачка! #" + order.getId(), body);
    }
}
