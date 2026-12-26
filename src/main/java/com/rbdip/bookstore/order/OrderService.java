package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderValidator validator;
    private final PricingCalculator calculator;
    private final OrderWriter writer;
    private final OrderConfirmation confirmation;

    public OrderService(OrderValidator validator, PricingCalculator calculator,
                        OrderWriter writer, OrderConfirmation confirmation) {
        this.validator = validator;
        this.calculator = calculator;
        this.writer = writer;
        this.confirmation = confirmation;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        List<OrderLine> lines = validator.validate(request);
        BigDecimal total = calculator.calculateOrderTotal(
                lines.stream().map(OrderLine::forPricing).toList(), request.customerType(), request.couponCode());
        Order order = writer.save(request, lines);
        confirmation.send(order, total);
        return order;
    }
}
