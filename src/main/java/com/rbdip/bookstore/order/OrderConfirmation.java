package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class OrderConfirmation {

    private static final Logger LOG = LoggerFactory.getLogger(OrderConfirmation.class);

    void send(Order order, BigDecimal total) {
        LOG.info("[email] Dear {}, your order #{} for {} has been placed.",
                order.getCustomerFullName(), order.getId(), total);
    }
}
