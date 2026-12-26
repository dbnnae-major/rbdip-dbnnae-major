package com.rbdip.bookstore.order;

import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OrderWriter {

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CustomerRepository customers;

    OrderWriter(OrderRepository orders, OrderItemRepository items, CustomerRepository customers) {
        this.customers = customers;
        this.orders = orders;
        this.items = items;
    }

    Order save(CreateOrderRequest request, List<OrderLine> lines) {
        String name = request.customerFullName();
        String address = request.customerAddress();
        String phone = request.customerPhone();
        customers.insertIfAbsent(name, address, phone);
        Customer customer = customers.findByFullNameAndAddressAndPhone(name, address, phone);
        Order order = orders.save(new Order(customer, "new"));
        for (OrderLine line : lines) {
            items.save(new OrderItem(order.getId(), line.product(), line.quantity()));
        }
        return order;
    }
}
